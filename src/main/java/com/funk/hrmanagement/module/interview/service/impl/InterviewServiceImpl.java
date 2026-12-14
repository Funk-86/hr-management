package com.funk.hrmanagement.module.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.funk.hrmanagement.module.interview.entity.*;
import com.funk.hrmanagement.module.interview.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.interview.deepseek.ChatMessage;
import com.funk.hrmanagement.module.interview.deepseek.DeepSeekClient;
import com.funk.hrmanagement.module.interview.dto.CreateInterviewDTO;
import com.funk.hrmanagement.module.interview.dto.ProctorEventsDTO;
import com.funk.hrmanagement.module.interview.entity.*;
import com.funk.hrmanagement.module.interview.livekit.InterviewMediaStorage;
import com.funk.hrmanagement.module.interview.livekit.RecordingParts;
import com.funk.hrmanagement.module.interview.livekit.LiveKitTokenService;
import com.funk.hrmanagement.module.interview.mapper.*;
import com.funk.hrmanagement.module.interview.prompt.InterviewAiPrompt;
import com.funk.hrmanagement.module.interview.service.InterviewService;
import com.funk.hrmanagement.module.interview.vo.InterviewReportVO;
import com.funk.hrmanagement.module.interview.vo.InterviewSessionVO;
import com.funk.hrmanagement.module.interview.vo.LiveKitTokenVO;
import com.funk.hrmanagement.module.recruit.entity.JobApplication;
import com.funk.hrmanagement.module.recruit.entity.JobPost;
import com.funk.hrmanagement.module.recruit.mapper.JobApplicationMapper;
import com.funk.hrmanagement.module.recruit.mapper.JobPostMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewServiceImpl implements InterviewService {

    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    /** 有界线程池，避免 CachedThreadPool 在并发 SSE 时无限涨线程占满内存 */
    private static final ExecutorService SSE_POOL = new ThreadPoolExecutor(
            2,
            8,
            60L,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(64),
            r -> {
                Thread t = new Thread(r, "interview-sse");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    private final InterviewSessionMapper sessionMapper;
    private final InterviewMessageMapper messageMapper;
    private final InterviewReportMapper reportMapper;
    private final InterviewRecordingMapper recordingMapper;
    private final InterviewProctorEventMapper proctorEventMapper;
    private final InterviewAlertMapper alertMapper;
    private final JobApplicationMapper applicationMapper;
    private final JobPostMapper jobPostMapper;
    private final DeepSeekClient deepSeekClient;
    private final InterviewAiPrompt interviewAiPrompt;
    private final LiveKitTokenService liveKitTokenService;
    private final InterviewMediaStorage mediaStorage;
    private final RecordingParts recordingParts;
    private final ObjectMapper objectMapper;
    private final PlatformTransactionManager transactionManager;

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
                .set(InterviewSession::getStartedAt, LocalDateTime.now(BEIJING)));

        if (claimed == 0) {
            // 未抢到开场权：重放已有开场，或短暂等待并发开场落库
            SSE_POOL.execute(() -> {
                try {
                    replayOpeningOrWait(id, emitter);
                } catch (Exception e) {
                    log.error("开场白回放/等待失败", e);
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
                log.error("开场白失败", e);
                // 失败回滚会话状态，允许重试
                try {
                    sessionMapper.update(null, new LambdaUpdateWrapper<InterviewSession>()
                            .eq(InterviewSession::getId, id)
                            .eq(InterviewSession::getStatus, "OPENING")
                            .set(InterviewSession::getStatus, "CREATED"));
                } catch (Exception ignore) {
                }
                try {
                    emitter.send(SseEmitter.event().name("error").data(e.getMessage() == null ? "AI调用失败" : e.getMessage()));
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
                log.error("回答处理失败", e);
                try {
                    emitter.send(SseEmitter.event().name("error").data(e.getMessage() == null ? "AI调用失败" : e.getMessage()));
                } catch (Exception ignore) {
                }
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    @Override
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
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return tx.execute(status -> persistCompletedReport(id, session, app, json));
    }

    private InterviewReportVO persistCompletedReport(Long id, InterviewSession session, JobApplication app, String json) {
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
        session.setEndedAt(LocalDateTime.now(BEIJING));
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
        for (ProctorEventsDTO.ProctorEventItem item : dto.getEvents()) {
            if (item == null || !StringUtils.hasText(item.getEventType())) {
                continue;
            }
            InterviewProctorEvent ev = new InterviewProctorEvent();
            ev.setSessionId(id);
            ev.setEventType(item.getEventType().trim());
            ev.setDetail(item.getDetail());
            ev.setOccurredAt(parseOccurredAtBeijing(item.getOccurredAt()));
            proctorEventMapper.insert(ev);
        }
    }

    /**
     * 将前端上报的时间统一转为北京时间 LocalDateTime 入库。
     * 前端常用 toISOString()（UTC + Z）；不可再 strip Z 当本地时间解析，否则会少 8 小时。
     */
    private LocalDateTime parseOccurredAtBeijing(String raw) {
        if (!StringUtils.hasText(raw)) {
            return LocalDateTime.now(BEIJING);
        }
        String text = raw.trim();
        try {
            return LocalDateTime.ofInstant(Instant.parse(text), BEIJING);
        } catch (Exception ignore) {
            // 继续落到下一分支
        }
        try {
            return OffsetDateTime.parse(text).atZoneSameInstant(BEIJING).toLocalDateTime();
        } catch (Exception ignore) {
            // 继续落到下一分支
        }
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_DATE_TIME);
        } catch (Exception ignore) {
            return LocalDateTime.now(BEIJING);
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
    public InterviewAlert sendAlert(Long id, String content) {
        if (!SecurityUtil.isRecruitManager()) {
            throw new BusinessException("仅面试官可发送监考提醒");
        }
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        if ("COMPLETED".equals(session.getStatus()) || "CANCELLED".equals(session.getStatus())) {
            throw new BusinessException("面试已结束，不能再发送提醒");
        }
        String text = content == null ? "" : content.trim();
        if (!StringUtils.hasText(text)) {
            throw new BusinessException("提醒内容不能为空");
        }
        if (text.length() > 500) {
            throw new BusinessException("提醒内容不能超过500字");
        }
        InterviewAlert alert = new InterviewAlert();
        alert.setSessionId(id);
        alert.setContent(text);
        alertMapper.insert(alert);
        return alert;
    }

    @Override
    public List<InterviewAlert> listAlerts(Long id, Long afterId) {
        InterviewSession session = requireSession(id);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        LambdaQueryWrapper<InterviewAlert> q = new LambdaQueryWrapper<InterviewAlert>()
                .eq(InterviewAlert::getSessionId, id)
                .orderByAsc(InterviewAlert::getId);
        if (afterId != null && afterId > 0) {
            q.gt(InterviewAlert::getId, afterId);
        }
        return alertMapper.selectList(q);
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
        // 与 spring.servlet.multipart.max-file-size 对齐
        long maxBytes = 50L * 1024 * 1024;
        if (file.getSize() > maxBytes) {
            throw new BusinessException("录像文件不能超过 50MB");
        }
        String path = mediaStorage.saveRecording(id, file);
        return addRecording(id, path, file.getContentType(), durationSec, null);
    }

    @Override
    @Transactional
    public long uploadPart(Long id, UUID upload, long offset, MultipartFile file) {
        InterviewSession session = lockCandidateSession(id);
        if (findUpload(id, upload) != null) {
            throw new BusinessException("这段录像已保存");
        }
        requireUploadWindow(session, upload);
        return recordingParts.append(id, upload, offset, file);
    }

    @Override
    @Transactional
    public InterviewRecording finishUpload(Long id, UUID upload, long totalBytes, int durationSec) {
        InterviewSession session = lockCandidateSession(id);
        InterviewRecording existing = findUpload(id, upload);
        if (existing != null) {
            return existing;
        }
        requireUploadWindow(session, upload);
        if (durationSec < 1) {
            throw new BusinessException("录像时长无效");
        }
        String path = recordingParts.publish(id, upload, totalBytes);
        return addRecording(id, path, path.endsWith(".mp4") ? "video/mp4" : "video/webm",
                durationSec, "client:" + upload);
    }

    private InterviewSession lockCandidateSession(Long id) {
        InterviewSession session = sessionMapper.selectOne(new LambdaQueryWrapper<InterviewSession>()
                .eq(InterviewSession::getId, id).last("FOR UPDATE"));
        if (session == null || "CANCELLED".equals(session.getStatus())) {
            throw new BusinessException("面试不存在或已取消");
        }
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        if (app == null || !Objects.equals(app.getCandidateUserId(), SecurityUtil.getUserId())) {
            throw new BusinessException("仅本场候选人可上传录像");
        }
        return session;
    }

    private void requireUploadWindow(InterviewSession session, UUID upload) {
        // An interviewer may finish while the candidate still has buffered parts.
        if (("COMPLETED".equals(session.getStatus()) || "DONE".equals(session.getStatus()))
                && (!recordingParts.started(session.getId(), upload) || session.getEndedAt() == null
                    || session.getEndedAt().plusHours(24).isBefore(LocalDateTime.now(BEIJING)))) {
            throw new BusinessException("面试结束后仅可在 24 小时内续传已开始的录像");
        }
    }

    private InterviewRecording findUpload(Long id, UUID upload) {
        return recordingMapper.selectOne(new LambdaQueryWrapper<InterviewRecording>()
                .eq(InterviewRecording::getSessionId, id).eq(InterviewRecording::getEgressId, "client:" + upload)
                .last("LIMIT 1"));
    }

    private InterviewRecording addRecording(Long id, String path, String ct, Integer durationSec, String uploadKey) {
        InterviewRecording rec = new InterviewRecording();
        rec.setSessionId(id);
        rec.setEgressId(uploadKey);
        rec.setFilePath(path);
        if (!StringUtils.hasText(ct) || "application/octet-stream".equalsIgnoreCase(ct)) {
            ct = path.endsWith(".webm") ? "video/webm" : "video/mp4";
        }
        rec.setContentType(ct);
        rec.setDurationSec(durationSec);
        rec.setSource("CLIENT");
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
    public InterviewRecording getRecordingMeta(Long sessionId, Long recordingId) {
        InterviewSession session = requireSession(sessionId);
        JobApplication app = applicationMapper.selectById(session.getApplicationId());
        assertCanAccess(app);
        InterviewRecording rec = recordingMapper.selectById(recordingId);
        if (rec == null || !Objects.equals(rec.getSessionId(), sessionId) || !StringUtils.hasText(rec.getFilePath())) {
            throw new BusinessException("录像不存在");
        }
        return rec;
    }

    @Override
    public Resource loadRecordingFile(Long sessionId, Long recordingId) {
        InterviewRecording rec = getRecordingMeta(sessionId, recordingId);
        FileSystemResource resource = new FileSystemResource(mediaStorage.resolveRecording(rec.getFilePath()));
        if (!resource.exists() || !resource.isReadable()) {
            throw new BusinessException("录像文件缺失");
        }
        return resource;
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
