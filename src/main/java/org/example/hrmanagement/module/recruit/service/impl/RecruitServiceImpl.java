package org.example.hrmanagement.module.recruit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.common.util.SecurityUtil;
import org.example.hrmanagement.module.auth.entity.Role;
import org.example.hrmanagement.module.auth.entity.User;
import org.example.hrmanagement.module.auth.entity.UserRole;
import org.example.hrmanagement.module.auth.mapper.RoleMapper;
import org.example.hrmanagement.module.auth.mapper.UserMapper;
import org.example.hrmanagement.module.auth.mapper.UserRoleMapper;
import org.example.hrmanagement.module.interview.entity.InterviewReport;
import org.example.hrmanagement.module.interview.entity.InterviewSession;
import org.example.hrmanagement.module.interview.livekit.InterviewMediaStorage;
import org.example.hrmanagement.module.interview.mapper.InterviewReportMapper;
import org.example.hrmanagement.module.interview.mapper.InterviewSessionMapper;
import org.example.hrmanagement.module.recruit.dto.*;
import org.example.hrmanagement.module.recruit.entity.JobApplication;
import org.example.hrmanagement.module.recruit.entity.JobPost;
import org.example.hrmanagement.module.recruit.entity.RecruitInvite;
import org.example.hrmanagement.module.recruit.mapper.JobApplicationMapper;
import org.example.hrmanagement.module.recruit.mapper.JobPostMapper;
import org.example.hrmanagement.module.recruit.mapper.RecruitInviteMapper;
import org.example.hrmanagement.module.recruit.service.RecruitService;
import org.example.hrmanagement.module.recruit.service.ResumeTextExtractor;
import org.example.hrmanagement.module.recruit.vo.InviteVO;
import org.example.hrmanagement.module.recruit.vo.JobApplicationVO;
import org.example.hrmanagement.module.recruit.vo.JobPostVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecruitServiceImpl implements RecruitService {

    private final JobPostMapper jobPostMapper;
    private final JobApplicationMapper jobApplicationMapper;
    private final RecruitInviteMapper recruitInviteMapper;
    private final InterviewSessionMapper interviewSessionMapper;
    private final InterviewReportMapper interviewReportMapper;
    private final InterviewMediaStorage mediaStorage;
    private final ResumeTextExtractor resumeTextExtractor;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public List<JobPostVO> listJobs() {
        LambdaQueryWrapper<JobPost> q = new LambdaQueryWrapper<JobPost>().orderByDesc(JobPost::getId);
        if (!SecurityUtil.isRecruitManager()) {
            q.eq(JobPost::getStatus, "OPEN");
        }
        return jobPostMapper.selectList(q).stream().map(this::toJobVO).toList();
    }

    @Override
    public List<JobPostVO> listPublicJobs() {
        return jobPostMapper.selectList(new LambdaQueryWrapper<JobPost>()
                        .eq(JobPost::getStatus, "OPEN")
                        .orderByDesc(JobPost::getId))
                .stream().map(this::toJobVO).toList();
    }

    @Override
    public JobPostVO getJob(Long id) {
        JobPost post = requireJob(id);
        if (!SecurityUtil.isRecruitManager() && !"OPEN".equals(post.getStatus())) {
            throw new BusinessException("职位不存在或未开放");
        }
        return toJobVO(post);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JobPostVO createJob(JobPostCreateDTO dto) {
        assertManager();
        JobPost post = new JobPost();
        post.setTitle(dto.getTitle().trim());
        post.setJdText(dto.getJdText());
        post.setStatus(StringUtils.hasText(dto.getStatus()) ? dto.getStatus() : "OPEN");
        jobPostMapper.insert(post);
        return toJobVO(post);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JobPostVO updateJob(Long id, JobPostUpdateDTO dto) {
        assertManager();
        JobPost post = requireJob(id);
        if (StringUtils.hasText(dto.getTitle())) {
            post.setTitle(dto.getTitle().trim());
        }
        if (dto.getJdText() != null) {
            post.setJdText(dto.getJdText());
        }
        if (StringUtils.hasText(dto.getStatus())) {
            post.setStatus(dto.getStatus());
        }
        jobPostMapper.updateById(post);
        return toJobVO(post);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JobApplicationVO apply(Long jobPostId, MultipartFile file, String resumeText, String inviteToken) {
        if (!SecurityUtil.isCandidate() && !SecurityUtil.isRecruitManager()) {
            throw new BusinessException("仅候选人可投递");
        }
        Long userId = SecurityUtil.getUserId();
        JobPost post = requireJob(jobPostId);
        if (!"OPEN".equals(post.getStatus())) {
            throw new BusinessException("职位未开放投递");
        }
        Long inviteId = null;
        RecruitInvite inviteToConsume = null;
        if (StringUtils.hasText(inviteToken)) {
            RecruitInvite invite = recruitInviteMapper.selectOne(new LambdaQueryWrapper<RecruitInvite>()
                    .eq(RecruitInvite::getToken, inviteToken.trim()));
            if (invite == null) {
                throw new BusinessException("邀请无效");
            }
            if (invite.getExpireAt() != null && invite.getExpireAt().isBefore(LocalDateTime.now())) {
                throw new BusinessException("邀请已过期");
            }
            if (!Objects.equals(invite.getJobPostId(), jobPostId)) {
                throw new BusinessException("邀请与职位不匹配");
            }
            // 再次投递（REOPEN）时忽略已使用邀请，避免 URL 残留 invite 导致失败
            JobApplication peek = jobApplicationMapper.selectOne(new LambdaQueryWrapper<JobApplication>()
                    .eq(JobApplication::getJobPostId, jobPostId)
                    .eq(JobApplication::getCandidateUserId, userId)
                    .last("LIMIT 1"));
            boolean reopenFlow = peek != null && "REOPEN".equals(peek.getStatus());
            if (invite.getUsedAt() != null && !reopenFlow) {
                throw new BusinessException("邀请已被使用");
            }
            if (invite.getUsedAt() == null) {
                inviteId = invite.getId();
                inviteToConsume = invite;
            }
        }

        JobApplication existing = jobApplicationMapper.selectOne(new LambdaQueryWrapper<JobApplication>()
                .eq(JobApplication::getJobPostId, jobPostId)
                .eq(JobApplication::getCandidateUserId, userId)
                .last("LIMIT 1"));
        if (existing != null && !"REOPEN".equals(existing.getStatus())) {
            throw new BusinessException("已投递该职位，请等待面试官安排；面试结束后可由面试官允许再次面试");
        }

        String text = "";
        if (file != null && !file.isEmpty()) {
            text = resumeTextExtractor.extract(file);
        }
        if (!StringUtils.hasText(text) && StringUtils.hasText(resumeText)) {
            text = resumeText.replaceAll("\\s+", " ").trim();
        }
        if (!StringUtils.hasText(text)) {
            throw new BusinessException("请上传简历文件或粘贴简历文本");
        }
        resumeTextExtractor.validateResumeContent(text);

        // 简历校验通过后再核销邀请（CAS，防并发双开）
        if (inviteToConsume != null) {
            int updated = recruitInviteMapper.update(null, new LambdaUpdateWrapper<RecruitInvite>()
                    .eq(RecruitInvite::getId, inviteToConsume.getId())
                    .isNull(RecruitInvite::getUsedAt)
                    .set(RecruitInvite::getUsedAt, LocalDateTime.now())
                    .set(RecruitInvite::getUsedByUserId, userId));
            if (updated == 0) {
                throw new BusinessException("邀请已被使用");
            }
            inviteId = inviteToConsume.getId();
        }
        if (existing != null) {
            // 面试官已置为 REOPEN，允许更新简历并重新进入流程
            existing.setResumeText(text);
            existing.setStatus("APPLIED");
            if (inviteId != null) {
                existing.setInviteId(inviteId);
            }
            if (file != null && !file.isEmpty()) {
                existing.setResumeFilePath(mediaStorage.saveResume(userId, file));
                existing.setResumeFileName(file.getOriginalFilename());
            }
            jobApplicationMapper.updateById(existing);
            return toAppVO(existing, post, null, null);
        }

        JobApplication app = new JobApplication();
        app.setJobPostId(jobPostId);
        app.setCandidateUserId(userId);
        app.setResumeText(text);
        app.setStatus("APPLIED");
        app.setInviteId(inviteId);
        if (file != null && !file.isEmpty()) {
            app.setResumeFilePath(mediaStorage.saveResume(userId, file));
            app.setResumeFileName(file.getOriginalFilename());
        }
        jobApplicationMapper.insert(app);
        return toAppVO(app, post, null, null);
    }

    @Override
    public List<JobApplicationVO> listApplications(Long jobPostId, String status, Integer minScore) {
        LambdaQueryWrapper<JobApplication> q = new LambdaQueryWrapper<JobApplication>()
                .orderByDesc(JobApplication::getId);
        if (SecurityUtil.isRecruitManager()) {
            if (jobPostId != null) {
                q.eq(JobApplication::getJobPostId, jobPostId);
            }
            if (StringUtils.hasText(status)) {
                q.eq(JobApplication::getStatus, status);
            }
        } else {
            q.eq(JobApplication::getCandidateUserId, SecurityUtil.getUserId());
            if (StringUtils.hasText(status)) {
                q.eq(JobApplication::getStatus, status);
            }
        }
        List<JobApplication> apps = jobApplicationMapper.selectList(q);
        if (apps.isEmpty()) {
            return List.of();
        }
        Set<Long> jobIds = apps.stream().map(JobApplication::getJobPostId).collect(Collectors.toSet());
        Map<Long, JobPost> jobs = jobPostMapper.selectBatchIds(jobIds).stream()
                .collect(Collectors.toMap(JobPost::getId, j -> j, (a, b) -> a));
        Set<Long> userIds = apps.stream().map(JobApplication::getCandidateUserId).collect(Collectors.toSet());
        Map<Long, String> usernames = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername, (a, b) -> a));

        Map<Long, Integer> scoreByApp = new HashMap<>();
        Map<Long, Long> sessionIdByApp = new HashMap<>();
        List<InterviewSession> sessions = interviewSessionMapper.selectList(
                new LambdaQueryWrapper<InterviewSession>()
                        .in(InterviewSession::getApplicationId,
                                apps.stream().map(JobApplication::getId).toList())
                        .orderByDesc(InterviewSession::getId));
        if (!sessions.isEmpty()) {
            Map<Long, Long> sessionToApp = sessions.stream()
                    .collect(Collectors.toMap(InterviewSession::getId, InterviewSession::getApplicationId, (a, b) -> a));
            List<InterviewReport> reports = interviewReportMapper.selectList(
                    new LambdaQueryWrapper<InterviewReport>()
                            .in(InterviewReport::getSessionId, sessionToApp.keySet()));
            for (InterviewReport r : reports) {
                Long appId = sessionToApp.get(r.getSessionId());
                if (appId != null && r.getTotalScore() != null) {
                    scoreByApp.merge(appId, r.getTotalScore(), Math::max);
                }
            }
            for (InterviewSession s : sessions) {
                // 同一申请多会话时保留最新（已按 id 降序）
                sessionIdByApp.putIfAbsent(s.getApplicationId(), s.getId());
                if (s.getTotalScore() != null) {
                    scoreByApp.merge(s.getApplicationId(), s.getTotalScore(), Math::max);
                }
            }
        }

        List<JobApplicationVO> result = new ArrayList<>();
        for (JobApplication app : apps) {
            Integer score = scoreByApp.get(app.getId());
            if (minScore != null && (score == null || score < minScore)) {
                continue;
            }
            JobApplicationVO vo = toAppVO(app, jobs.get(app.getJobPostId()), usernames.get(app.getCandidateUserId()), score);
            vo.setInterviewSessionId(sessionIdByApp.get(app.getId()));
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void decide(Long id, ApplicationDecisionDTO dto) {
        assertManager();
        JobApplication app = jobApplicationMapper.selectById(id);
        if (app == null) {
            throw new BusinessException("投递不存在");
        }
        String decision = dto.getDecision().trim().toUpperCase(Locale.ROOT);
        if (!"PASSED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new BusinessException("decision 仅支持 PASSED 或 REJECTED");
        }
        app.setStatus(decision);
        jobApplicationMapper.updateById(app);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reopen(Long id) {
        assertManager();
        JobApplication app = jobApplicationMapper.selectById(id);
        if (app == null) {
            throw new BusinessException("投递不存在");
        }
        String status = app.getStatus();
        // 仅面试结束后（已评分 / 已通过 / 已淘汰）可由面试官允许再次面试
        if (!"SCORED".equals(status) && !"PASSED".equals(status) && !"REJECTED".equals(status)) {
            throw new BusinessException("仅面试结束后（已评分/已通过/已淘汰）可允许候选人再次面试");
        }
        app.setStatus("REOPEN");
        jobApplicationMapper.updateById(app);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InviteVO createInvite(InviteCreateDTO dto) {
        assertManager();
        JobPost post = requireJob(dto.getJobPostId());
        RecruitInvite invite = new RecruitInvite();
        invite.setJobPostId(post.getId());
        invite.setToken(UUID.randomUUID().toString().replace("-", ""));
        int hours = dto.getExpireHours() == null ? 168 : dto.getExpireHours();
        invite.setExpireAt(LocalDateTime.now().plusHours(hours));
        recruitInviteMapper.insert(invite);
        return toInviteVO(invite, post);
    }

    @Override
    public InviteVO getInvitePublic(String token) {
        RecruitInvite invite = recruitInviteMapper.selectOne(new LambdaQueryWrapper<RecruitInvite>()
                .eq(RecruitInvite::getToken, token));
        if (invite == null) {
            throw new BusinessException("邀请不存在");
        }
        if (invite.getExpireAt() != null && invite.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException("邀请已过期");
        }
        JobPost post = requireJob(invite.getJobPostId());
        return toInviteVO(invite, post);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> registerCandidate(CandidateRegisterDTO dto) {
        String username = dto.getUsername().trim();
        if (username.length() < 3) {
            throw new BusinessException("用户名至少 3 位");
        }
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BusinessException("用户名已存在");
        }
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "CANDIDATE"));
        if (role == null) {
            throw new BusinessException("候选人角色未初始化");
        }
        if (StringUtils.hasText(dto.getInviteToken())) {
            RecruitInvite invite = recruitInviteMapper.selectOne(new LambdaQueryWrapper<RecruitInvite>()
                    .eq(RecruitInvite::getToken, dto.getInviteToken().trim()));
            if (invite == null) {
                throw new BusinessException("邀请无效");
            }
            if (invite.getExpireAt() != null && invite.getExpireAt().isBefore(LocalDateTime.now())) {
                throw new BusinessException("邀请已过期");
            }
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setStatus(1);
        userMapper.insert(user);
        UserRole ur = new UserRole();
        ur.setUserId(user.getId());
        ur.setRoleId(role.getId());
        userRoleMapper.insert(ur);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        result.put("roleCode", "CANDIDATE");
        if (StringUtils.hasText(dto.getInviteToken())) {
            result.put("inviteToken", dto.getInviteToken().trim());
        }
        return result;
    }

    private void assertManager() {
        if (!SecurityUtil.isRecruitManager()) {
            throw new BusinessException("无权操作");
        }
    }

    private JobPost requireJob(Long id) {
        JobPost post = jobPostMapper.selectById(id);
        if (post == null) {
            throw new BusinessException("职位不存在");
        }
        return post;
    }

    private JobPostVO toJobVO(JobPost post) {
        JobPostVO vo = new JobPostVO();
        vo.setId(post.getId());
        vo.setTitle(post.getTitle());
        vo.setJdText(post.getJdText());
        vo.setStatus(post.getStatus());
        vo.setCreatedAt(post.getCreatedAt());
        return vo;
    }

    private JobApplicationVO toAppVO(JobApplication app, JobPost post, String username, Integer score) {
        JobApplicationVO vo = new JobApplicationVO();
        vo.setId(app.getId());
        vo.setJobPostId(app.getJobPostId());
        vo.setJobTitle(post == null ? null : post.getTitle());
        vo.setCandidateUserId(app.getCandidateUserId());
        vo.setCandidateUsername(username);
        vo.setResumeFileName(app.getResumeFileName());
        vo.setResumeText(app.getResumeText());
        vo.setStatus(app.getStatus());
        vo.setInterviewScore(score);
        vo.setTotalScore(score);
        vo.setInviteId(app.getInviteId());
        vo.setCreatedAt(app.getCreatedAt());
        return vo;
    }

    private InviteVO toInviteVO(RecruitInvite invite, JobPost post) {
        InviteVO vo = new InviteVO();
        vo.setId(invite.getId());
        vo.setToken(invite.getToken());
        vo.setJobPostId(invite.getJobPostId());
        vo.setJobTitle(post.getTitle());
        String p = "/recruit/invites/" + invite.getToken() + "/public";
        vo.setPath(p);
        vo.setInvitePath(p);
        vo.setExpireAt(invite.getExpireAt());
        return vo;
    }
}
