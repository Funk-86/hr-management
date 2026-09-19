package org.example.hrmanagement.module.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.common.util.SecurityUtil;
import org.example.hrmanagement.module.interview.deepseek.ChatMessage;
import org.example.hrmanagement.module.interview.deepseek.DeepSeekClient;
import org.example.hrmanagement.module.interview.dto.CreateInterviewDTO;
import org.example.hrmanagement.module.interview.dto.ProctorEventsDTO;
import org.example.hrmanagement.module.interview.entity.*;
import org.example.hrmanagement.module.interview.livekit.InterviewMediaStorage;
import org.example.hrmanagement.module.interview.livekit.LiveKitTokenService;
import org.example.hrmanagement.module.interview.mapper.*;
import org.example.hrmanagement.module.interview.prompt.InterviewAiPrompt;
import org.example.hrmanagement.module.interview.service.InterviewService;
import org.example.hrmanagement.module.interview.vo.InterviewReportVO;
import org.example.hrmanagement.module.interview.vo.InterviewSessionVO;
import org.example.hrmanagement.module.interview.vo.LiveKitTokenVO;
import org.example.hrmanagement.module.recruit.entity.JobApplication;
import org.example.hrmanagement.module.recruit.entity.JobPost;
import org.example.hrmanagement.module.recruit.mapper.JobApplicationMapper;
import org.example.hrmanagement.module.recruit.mapper.JobPostMapper;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewServiceImpl implements InterviewService {

    private static final ExecutorService SSE_POOL = Executors.newCachedThreadPool();

    private final InterviewSessionMapper sessionMapper;
    private final InterviewMessageMapper messageMapper;
    private final InterviewReportMapper reportMapper;
    private final InterviewRecordingMapper recordingMapper;
    private final InterviewProctorEventMapper proctorEventMapper;
    private final JobApplicationMapper applicationMapper;
    private final JobPostMapper jobPostMapper;
    private final DeepSeekClient deepSeekClient;
    private final InterviewAiPrompt interviewAiPrompt;
    private final LiveKitTokenService liveKitTokenService;
    private final InterviewMediaStorage mediaStorage;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public InterviewSessionVO create(CreateInterviewDTO dto) {
        if (!SecurityUtil.isRecruitManager()) {
            throw new BusinessException("仅面试官可开启模拟面试");
        }
        JobApplication app = applicationMapper.selectById(dto.getApplicationId());
        if (app == null) {
            throw new BusinessException("申请不存在");
        }
        String st = app.getStatus();
        // 仅「已投递」可开启；已评分/录用结论须先「允许再次面试」再投递后才能新开
        if (!"APPLIED".equals(st)) {
            throw new BusinessException("仅状态为「已投递」的申请可开启模拟面试；已结束流程请先允许再次面试并由候选人重新投递");
        }
        InterviewSession session = new InterviewSession();
        session.setApplicationId(app.getId());
        session.setDifficulty(StringUtils.hasText(dto.getDifficulty()) ? dto.getDifficulty() : "mid");
        session.setMaxRounds(dto.getMaxRounds() == null || dto.getMaxRounds() < 1 ? 5 : dto.getMaxRounds());
        session.setCurrentRound(0);
        session.setStatus("CREATED");
        sessionMapper.insert(session);
        session.setRoomName("iv-" + session.getId());
        sessionMapper.updateById(session);
        app.setStatus("PENDING_INTERVIEW");
        applicationMapper.updateById(app);
        return toVo(session, app, jobPostMapper.selectById(app.getJobPostId()));
    }

    @Override
    public InterviewSessionVO get(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        return toVo(session, app, jobPostMapper.selectById(app.getJobPostId()));
    }

    @Override
    public LiveKitTokenVO token(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        LiveKitTokenVO vo = new LiveKitTokenVO();
        vo.setConfigured(liveKitTokenService.isConfigured());
        vo.setRoomName(session.getRoomName());
        Long userId = SecurityUtil.getUserId();
        String identity = "u-" + userId;
        vo.setIdentity(identity);
        boolean candidate = Objects.equals(app.getCandidateUserId(), userId);
        vo.setAmICandidate(candidate);
        if (!liveKitTokenService.isConfigured()) {
            vo.setUrl("");
            vo.setToken("");
            return vo;
        }
        vo.setUrl(liveKitTokenService.getUrl());
        vo.setToken(liveKitTokenService.createAccessToken(identity, identity, session.getRoomName(), candidate));
        return vo;
    }

    @Override
    public List<InterviewMessage> listMessages(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        return messageMapper.selectList(new LambdaQueryWrapper<InterviewMessage>()
                .eq(InterviewMessage::getSessionId, id)
                .orderByAsc(InterviewMessage::getId));
    }

    @Override
    public SseEmitter opening(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        if ("COMPLETED".equals(session.getStatus()) || "CANCELLED".equals(session.getStatus())) {
            throw new BusinessException("面试已结束，无法再次开场");
        }
        if (!Objects.equals(app.getCandidateUserId(), SecurityUtil.getUserId())) {
            throw new BusinessException("仅候选人可发起开场");
        }
        JobPost post = jobPostMapper.selectById(app.getJobPostId());
        SseEmitter emitter = new SseEmitter(300_000L);

        // CAS：CREATED → OPENING，防止并发双开场
        int claimed = sessionMapper.update(null, new LambdaUpdateWrapper<InterviewSession>()
                .eq(InterviewSession::getId, id)
                .eq(InterviewSession::getStatus, "CREATED")
                .set(InterviewSession::getStatus, "OPENING")
                .set(InterviewSession::getStartedAt, LocalDateTime.now()));

        if (claimed == 0) {
            // 未抢到开场权：重放已有开场，或短暂等待并发开场落库
            SSE_POOL.execute(() -> {
                try {
                    replayOpeningOrWait(id, emitter);
                } catch (Exception e) {
                    log.error("opening replay/wait failed", e);
                    emitter.completeWithError(e);
                }
            });
            return emitter;
        }

        SSE_POOL.execute(() -> {
            StringBuilder full = new StringBuilder();
            try {
                // 二次确认无消息（防 CREATED 但已有脏数据）
                Long existingCount = messageMapper.selectCount(new LambdaQueryWrapper<InterviewMessage>()
                        .eq(InterviewMessage::getSessionId, id));
                if (existingCount != null && existingCount > 0) {
                    replayOpeningOrWait(id, emitter);
                    return;
                }
                List<ChatMessage> msgs = interviewAiPrompt.getOpeningMessages(
                        session.getDifficulty(),
                        post == null ? "未知岗位" : post.getTitle(),
                        app.getResumeText(),
                        post == null ? null : post.getJdText());
                deepSeekClient.streamChat(msgs, chunk -> {
                    full.append(chunk);
                    try {
                        emitter.send(SseEmitter.event().data(chunk));
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                });
                InterviewMessage msg = new InterviewMessage();
                msg.setSessionId(id);
                msg.setRole("assistant");
                msg.setContent(full.toString());
                msg.setRoundNo(0);
                messageMapper.insert(msg);
                sessionMapper.update(null, new LambdaUpdateWrapper<InterviewSession>()
                        .eq(InterviewSession::getId, id)
                        .set(InterviewSession::getStatus, "IN_PROGRESS"));
                app.setStatus("IN_INTERVIEW");
                applicationMapper.updateById(app);
                emitter.complete();
            } catch (Exception e) {
                log.error("opening failed", e);
                // 失败回滚会话状态，允许重试
                try {
                    sessionMapper.update(null, new LambdaUpdateWrapper<InterviewSession>()
                            .eq(InterviewSession::getId, id)
                            .eq(InterviewSession::getStatus, "OPENING")
                            .set(InterviewSession::getStatus, "CREATED"));
                } catch (Exception ignore) {
                }
                try {
                    emitter.send(SseEmitter.event().name("error").data(e.getMessage() == null ? "AI error" : e.getMessage()));
                } catch (Exception ignore) {
                }
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    private void replayOpeningOrWait(Long id, SseEmitter emitter) throws Exception {
        for (int i = 0; i < 40; i++) {
            List<InterviewMessage> history = messageMapper.selectList(new LambdaQueryWrapper<InterviewMessage>()
                    .eq(InterviewMessage::getSessionId, id)
                    .eq(InterviewMessage::getRole, "assistant")
                    .orderByAsc(InterviewMessage::getId)
                    .last("LIMIT 1"));
            if (!history.isEmpty() && StringUtils.hasText(history.get(0).getContent())) {
                emitter.send(SseEmitter.event().data(history.get(0).getContent()));
                emitter.complete();
                return;
            }
            InterviewSession cur = sessionMapper.selectById(id);
            if (cur != null && "CREATED".equals(cur.getStatus())) {
                // 抢占方失败回滚了，提示客户端重试
                emitter.send(SseEmitter.event().name("error").data("开场未成功，请重试"));
                emitter.complete();
                return;
            }
            if (cur != null && "COMPLETED".equals(cur.getStatus())) {
                emitter.send(SseEmitter.event().name("info").data("面试已结束"));
                emitter.complete();
                return;
            }
            Thread.sleep(500);
        }
        emitter.send(SseEmitter.event().name("info").data("开场进行中，请稍后刷新对话"));
        emitter.complete();
    }

    @Override
    public SseEmitter answer(Long id, String content) {
        if (!StringUtils.hasText(content)) {
            throw new BusinessException("回答不能为空");
        }
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        if ("COMPLETED".equals(session.getStatus()) || "CANCELLED".equals(session.getStatus())) {
            throw new BusinessException("面试已结束，不能继续作答");
        }
        if (!Objects.equals(app.getCandidateUserId(), SecurityUtil.getUserId())) {
            throw new BusinessException("仅候选人可作答");
        }
        JobPost post = jobPostMapper.selectById(app.getJobPostId());
        int nextRound = (session.getCurrentRound() == null ? 0 : session.getCurrentRound()) + 1;
        InterviewMessage userMsg = new InterviewMessage();
        userMsg.setSessionId(id);
        userMsg.setRole("user");
        userMsg.setContent(content.trim());
        userMsg.setRoundNo(nextRound);
        messageMapper.insert(userMsg);
        session.setCurrentRound(nextRound);
        sessionMapper.updateById(session);

        boolean lastRound = nextRound >= (session.getMaxRounds() == null ? 5 : session.getMaxRounds());
        List<InterviewMessage> history = messageMapper.selectList(new LambdaQueryWrapper<InterviewMessage>()
                .eq(InterviewMessage::getSessionId, id)
                .orderByAsc(InterviewMessage::getId));

        SseEmitter emitter = new SseEmitter(300_000L);
        SSE_POOL.execute(() -> {
            StringBuilder full = new StringBuilder();
            try {
                List<ChatMessage> msgs = interviewAiPrompt.buildFollowUpMessages(
                        session.getDifficulty(),
                        post == null ? "未知岗位" : post.getTitle(),
                        app.getResumeText(),
                        post == null ? null : post.getJdText(),
                        history,
                        lastRound);
                deepSeekClient.streamChat(msgs, chunk -> {
                    full.append(chunk);
                    try {
                        emitter.send(SseEmitter.event().data(chunk));
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                });
                InterviewMessage asst = new InterviewMessage();
                asst.setSessionId(id);
                asst.setRole("assistant");
                asst.setContent(full.toString());
                asst.setRoundNo(nextRound);
                messageMapper.insert(asst);
                emitter.complete();
            } catch (Exception e) {
                log.error("answer failed", e);
                try {
                    emitter.send(SseEmitter.event().name("error").data(e.getMessage() == null ? "AI error" : e.getMessage()));
                } catch (Exception ignore) {
                }
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    @Override
    @Transactional
    public InterviewReportVO complete(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        if ("COMPLETED".equals(session.getStatus()) || "CANCELLED".equals(session.getStatus())) {
            InterviewReport existingDone = reportMapper.selectOne(new LambdaQueryWrapper<InterviewReport>()
                    .eq(InterviewReport::getSessionId, id).last("LIMIT 1"));
            if (existingDone != null) {
                return toReportVo(existingDone);
            }
            throw new BusinessException("面试已结束");
        }
        String appStatus = app.getStatus();
        if ("PASSED".equals(appStatus) || "REJECTED".equals(appStatus) || "REOPEN".equals(appStatus)) {
            throw new BusinessException("申请已进入录用结论或再次面试流程，不能再生成报告覆盖状态");
        }
        JobPost post = jobPostMapper.selectById(app.getJobPostId());
        List<InterviewMessage> history = messageMapper.selectList(new LambdaQueryWrapper<InterviewMessage>()
                .eq(InterviewMessage::getSessionId, id)
                .orderByAsc(InterviewMessage::getId));
        StringBuilder dialogue = new StringBuilder();
        for (InterviewMessage m : history) {
            if ("user".equals(m.getRole()) || "assistant".equals(m.getRole())) {
                dialogue.append(m.getRole()).append(": ").append(m.getContent()).append("\n");
            }
        }
        List<ChatMessage> msgs = interviewAiPrompt.getReportMessages(
                session.getDifficulty(),
                post == null ? "未知岗位" : post.getTitle(),
                app.getResumeText(),
                post == null ? null : post.getJdText(),
                dialogue.toString());
        String raw = deepSeekClient.chat(msgs);
        String json = stripFence(raw);
        InterviewReport existing = reportMapper.selectOne(new LambdaQueryWrapper<InterviewReport>()
                .eq(InterviewReport::getSessionId, id).last("LIMIT 1"));
        InterviewReport report = existing == null ? new InterviewReport() : existing;
        report.setSessionId(id);
        report.setRawJson(json);
        try {
            JsonNode root = objectMapper.readTree(json);
            report.setTotalScore(root.path("totalScore").asInt(0));
            report.setDimensionsJson(root.path("dimensions").toString());
            report.setStrengthsJson(root.path("strengths").toString());
            report.setWeaknessesJson(root.path("weaknesses").toString());
            report.setSuggestionsJson(root.path("suggestions").toString());
            report.setHighlightsJson(root.path("highlights").toString());
        } catch (Exception e) {
            report.setTotalScore(0);
            report.setDimensionsJson("{}");
            report.setStrengthsJson("[]");
            report.setWeaknessesJson("[]");
            report.setSuggestionsJson("[]");
            report.setHighlightsJson("[]");
        }
        if (existing == null) {
            reportMapper.insert(report);
        } else {
            reportMapper.updateById(report);
        }
        session.setStatus("COMPLETED");
        session.setTotalScore(report.getTotalScore());
        session.setEndedAt(LocalDateTime.now());
        sessionMapper.updateById(session);
        // 仅面试流程中的申请回写为已评分，避免覆盖 PASSED/REJECTED/REOPEN
        if ("APPLIED".equals(app.getStatus())
                || "PENDING_INTERVIEW".equals(app.getStatus())
                || "IN_INTERVIEW".equals(app.getStatus())
                || "SCORED".equals(app.getStatus())) {
            app.setStatus("SCORED");
            applicationMapper.updateById(app);
        }
        return toReportVo(report);
    }

    @Override
    public InterviewReportVO report(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        InterviewReport report = reportMapper.selectOne(new LambdaQueryWrapper<InterviewReport>()
                .eq(InterviewReport::getSessionId, id).last("LIMIT 1"));
        if (report == null) {
            throw new BusinessException("报告尚未生成");
        }
        return toReportVo(report);
    }

    @Override
    @Transactional
    public void reportProctor(Long id, ProctorEventsDTO dto) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        if (dto == null || dto.getEvents() == null) {
            return;
        }
        DateTimeFormatter fmt = DateTimeFormatter.ISO_DATE_TIME;
        for (ProctorEventsDTO.ProctorEventItem item : dto.getEvents()) {
            if (item == null || !StringUtils.hasText(item.getEventType())) {
                continue;
            }
            InterviewProctorEvent ev = new InterviewProctorEvent();
            ev.setSessionId(id);
            ev.setEventType(item.getEventType().trim());
            ev.setDetail(item.getDetail());
            LocalDateTime at = LocalDateTime.now();
            if (StringUtils.hasText(item.getOccurredAt())) {
                try {
                    at = LocalDateTime.parse(item.getOccurredAt().replace("Z", ""), fmt);
                } catch (Exception ignore) {
                    at = LocalDateTime.now();
                }
            }
            ev.setOccurredAt(at);
            proctorEventMapper.insert(ev);
        }
    }

    @Override
    public List<InterviewProctorEvent> listProctor(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        if (!SecurityUtil.isRecruitManager() && !Objects.equals(app.getCandidateUserId(), SecurityUtil.getUserId())) {
            throw new BusinessException("无权查看");
        }
        return proctorEventMapper.selectList(new LambdaQueryWrapper<InterviewProctorEvent>()
                .eq(InterviewProctorEvent::getSessionId, id)
                .orderByAsc(InterviewProctorEvent::getOccurredAt));
    }

    @Override
    @Transactional
    public InterviewRecording uploadRecording(Long id, MultipartFile file, Integer durationSec) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        if ("COMPLETED".equals(session.getStatus()) || "CANCELLED".equals(session.getStatus())) {
            throw new BusinessException("面试已结束，不能再上传录像");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException("录像文件为空");
        }
        String path = mediaStorage.saveRecording(id, file);
        InterviewRecording rec = new InterviewRecording();
        rec.setSessionId(id);
        rec.setFilePath(path);
        rec.setContentType(file.getContentType());
        rec.setDurationSec(durationSec);
        rec.setSource("CLIENT");
        rec.setFileUrl("/interviews/" + id + "/recording/" + "ID" + "/file");
        recordingMapper.insert(rec);
        rec.setFileUrl("/interviews/" + id + "/recording/" + rec.getId() + "/file");
        recordingMapper.updateById(rec);
        return rec;
    }

    @Override
    public List<InterviewRecording> listRecordings(Long id) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        return recordingMapper.selectList(new LambdaQueryWrapper<InterviewRecording>()
                .eq(InterviewRecording::getSessionId, id)
                .orderByDesc(InterviewRecording::getId));
    }

    @Override
    public Resource loadRecordingFile(Long sessionId, Long recordingId) {
        InterviewSession session = requireSession(sessionId);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        InterviewRecording rec = recordingMapper.selectById(recordingId);
        if (rec == null || !Objects.equals(rec.getSessionId(), sessionId) || !StringUtils.hasText(rec.getFilePath())) {
            throw new BusinessException("录像不存在");
        }
        return new FileSystemResource(mediaStorage.resolveRecording(rec.getFilePath()));
    }

    private InterviewSession requireSession(Long id) {
        InterviewSession session = sessionMapper.selectById(id);
        if (session == null) {
            throw new BusinessException("面试会话不存在");
        }
        return session;
    }

    private void assertCanAccess(JobApplication app) {
        if (app == null) {
            throw new BusinessException("申请不存在");
        }
        if (SecurityUtil.isRecruitManager()) {
            return;
        }
        if (!Objects.equals(app.getCandidateUserId(), SecurityUtil.getUserId())) {
            throw new BusinessException("无权访问该面试");
        }
    }

    private InterviewSessionVO toVo(InterviewSession session, JobApplication app, JobPost post) {
        InterviewSessionVO vo = new InterviewSessionVO();
        vo.setId(session.getId());
        vo.setApplicationId(session.getApplicationId());
        vo.setRoomName(session.getRoomName());
        vo.setDifficulty(session.getDifficulty());
        vo.setMaxRounds(session.getMaxRounds());
        vo.setCurrentRound(session.getCurrentRound());
        vo.setStatus(session.getStatus());
        vo.setTotalScore(session.getTotalScore());
        vo.setJobTitle(post == null ? null : post.getTitle());
        vo.setCandidateUserId(app == null ? null : app.getCandidateUserId());
        vo.setAmICandidate(app != null && Objects.equals(app.getCandidateUserId(), SecurityUtil.getUserId()));
        vo.setStartedAt(session.getStartedAt());
        vo.setEndedAt(session.getEndedAt());
        return vo;
    }

    private InterviewReportVO toReportVo(InterviewReport report) {
        InterviewReportVO vo = new InterviewReportVO();
        vo.setSessionId(report.getSessionId());
        vo.setTotalScore(report.getTotalScore());
        vo.setRawJson(report.getRawJson());
        vo.setDimensions(readJson(report.getDimensionsJson()));
        vo.setStrengths(readJson(report.getStrengthsJson()));
        vo.setWeaknesses(readJson(report.getWeaknessesJson()));
        vo.setSuggestions(readJson(report.getSuggestionsJson()));
        vo.setHighlights(readJson(report.getHighlightsJson()));
        return vo;
    }

    private Object readJson(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            return raw;
        }
    }

    private String stripFence(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "{}";
        }
        String s = raw.trim();
        if (s.startsWith("```")) {
            int firstNl = s.indexOf('\n');
            if (firstNl > 0) {
                s = s.substring(firstNl + 1);
            }
            int end = s.lastIndexOf("```");
            if (end >= 0) {
                s = s.substring(0, end);
            }
        }
        return s.trim();
    }
}
