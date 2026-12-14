package com.funk.hrmanagement.module.recruit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.funk.hrmanagement.module.recruit.dto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.auth.entity.Role;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.entity.UserRole;
import com.funk.hrmanagement.module.auth.mapper.RoleMapper;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.auth.mapper.UserRoleMapper;
import com.funk.hrmanagement.module.checklist.service.ChecklistService;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.interview.entity.InterviewReport;
import com.funk.hrmanagement.module.interview.entity.InterviewSession;
import com.funk.hrmanagement.module.interview.livekit.InterviewMediaStorage;
import com.funk.hrmanagement.module.interview.mapper.InterviewReportMapper;
import com.funk.hrmanagement.module.interview.mapper.InterviewSessionMapper;
import com.funk.hrmanagement.module.leave.dto.LeaveBalanceInitDTO;
import com.funk.hrmanagement.module.leave.service.LeaveService;
import com.funk.hrmanagement.module.position.entity.Position;
import com.funk.hrmanagement.module.position.mapper.PositionMapper;
import com.funk.hrmanagement.module.position.roledict.service.PositionRoleDictService;
import com.funk.hrmanagement.module.recruit.dto.*;
import com.funk.hrmanagement.module.recruit.entity.JobApplication;
import com.funk.hrmanagement.module.recruit.entity.JobPost;
import com.funk.hrmanagement.module.recruit.entity.RecruitInvite;
import com.funk.hrmanagement.module.recruit.mapper.JobApplicationMapper;
import com.funk.hrmanagement.module.recruit.mapper.JobPostMapper;
import com.funk.hrmanagement.module.recruit.mapper.RecruitInviteMapper;
import com.funk.hrmanagement.module.recruit.service.RecruitService;
import com.funk.hrmanagement.module.recruit.service.ResumeTextExtractor;
import com.funk.hrmanagement.module.recruit.vo.ApplicationDecisionResultVO;
import com.funk.hrmanagement.module.recruit.vo.CandidateAccountVO;
import com.funk.hrmanagement.module.recruit.vo.InviteVO;
import com.funk.hrmanagement.module.recruit.vo.JobApplicationVO;
import com.funk.hrmanagement.module.recruit.vo.JobPostVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecruitServiceImpl implements RecruitService {

    private static final int DEFAULT_PROBATION_MONTHS = 3;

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
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionRoleDictService positionRoleDictService;

    @Autowired
    @Lazy
    private ChecklistService checklistService;
    @Autowired
    @Lazy
    private LeaveService leaveService;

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
        Position position = requireOrgPosition(dto.getPositionId());
        JobPost post = new JobPost();
        post.setTitle(dto.getTitle().trim());
        post.setJdText(dto.getJdText());
        post.setPositionId(position.getId());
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
        if (dto.getPositionId() != null) {
            Position position = requireOrgPosition(dto.getPositionId());
            post.setPositionId(position.getId());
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
            // 同一申请多会话：会话与评分都取「最新一场」（id 最大），不再取历史最高分
            for (InterviewSession s : sessions) {
                sessionIdByApp.putIfAbsent(s.getApplicationId(), s.getId());
            }
            Map<Long, Long> latestSessionByApp = new HashMap<>(sessionIdByApp);
            Set<Long> latestSessionIds = new HashSet<>(latestSessionByApp.values());
            if (!latestSessionIds.isEmpty()) {
                List<InterviewReport> reports = interviewReportMapper.selectList(
                        new LambdaQueryWrapper<InterviewReport>()
                                .in(InterviewReport::getSessionId, latestSessionIds));
                Map<Long, Integer> scoreBySession = new HashMap<>();
                for (InterviewReport r : reports) {
                    if (r.getSessionId() != null && r.getTotalScore() != null) {
                        scoreBySession.put(r.getSessionId(), r.getTotalScore());
                    }
                }
                for (Map.Entry<Long, Long> e : latestSessionByApp.entrySet()) {
                    Integer fromReport = scoreBySession.get(e.getValue());
                    if (fromReport != null) {
                        scoreByApp.put(e.getKey(), fromReport);
                        continue;
                    }
                    // 报告未落库时回退会话上的 totalScore
                    for (InterviewSession s : sessions) {
                        if (Objects.equals(s.getId(), e.getValue()) && s.getTotalScore() != null) {
                            scoreByApp.put(e.getKey(), s.getTotalScore());
                            break;
                        }
                    }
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
    public ApplicationDecisionResultVO decide(Long id, ApplicationDecisionDTO dto) {
        assertManager();
        JobApplication app = jobApplicationMapper.selectById(id);
        if (app == null) {
            throw new BusinessException("投递不存在");
        }
        String decision = dto.getDecision().trim().toUpperCase(Locale.ROOT);
        if (!"PASSED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new BusinessException("决策仅支持「通过」或「淘汰」");
        }
        ApplicationDecisionResultVO result = new ApplicationDecisionResultVO();
        result.setDecision(decision);
        if ("PASSED".equals(decision)) {
            if (app.getHiredEmployeeId() != null) {
                Employee existed = employeeMapper.selectById(app.getHiredEmployeeId());
                if (existed != null) {
                    app.setStatus(decision);
                    jobApplicationMapper.updateById(app);
                    return fillHireResult(result, existed, app.getCandidateUserId());
                }
            }
            ApplicationDecisionResultVO hired = hirePassedCandidate(app);
            app.setStatus(decision);
            app.setHiredEmployeeId(hired.getEmployeeId());
            jobApplicationMapper.updateById(app);
            return hired;
        }
        app.setStatus(decision);
        jobApplicationMapper.updateById(app);
        return result;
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

    @Override
    public List<CandidateAccountVO> listCandidateAccounts(String keyword) {
        assertManager();
        Role role = requireCandidateRole();
        List<UserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<UserRole>()
                .eq(UserRole::getRoleId, role.getId()));
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = links.stream()
                .map(UserRole::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<User> q = new LambdaQueryWrapper<User>()
                .in(User::getId, userIds)
                .orderByDesc(User::getId);
        if (StringUtils.hasText(keyword)) {
            q.like(User::getUsername, keyword.trim());
        }
        return userMapper.selectList(q).stream().map(this::toCandidateAccountVO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CandidateAccountVO createCandidateAccount(CandidateAccountCreateDTO dto) {
        assertManager();
        String username = dto.getUsername().trim();
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BusinessException("用户名已存在");
        }
        Role role = requireCandidateRole();
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setStatus(1);
        userMapper.insert(user);
        UserRole ur = new UserRole();
        ur.setUserId(user.getId());
        ur.setRoleId(role.getId());
        userRoleMapper.insert(ur);
        return toCandidateAccountVO(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCandidateStatus(Long userId, Integer status) {
        assertManager();
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException("状态仅支持 0(禁用) 或 1(启用)");
        }
        User user = requireCandidateUser(userId);
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getStatus, status));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetCandidatePassword(Long userId, String password) {
        assertManager();
        if (!StringUtils.hasText(password) || password.trim().length() < 6) {
            throw new BusinessException("密码长度至少 6 位");
        }
        User user = requireCandidateUser(userId);
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getPassword, passwordEncoder.encode(password.trim())));
    }

    private Role requireCandidateRole() {
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "CANDIDATE"));
        if (role == null) {
            throw new BusinessException("候选人角色未初始化");
        }
        return role;
    }

    private User requireCandidateUser(Long userId) {
        if (userId == null) {
            throw new BusinessException("用户不存在");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        Role role = requireCandidateRole();
        Long cnt = userRoleMapper.selectCount(new LambdaQueryWrapper<UserRole>()
                .eq(UserRole::getUserId, userId)
                .eq(UserRole::getRoleId, role.getId()));
        if (cnt == null || cnt <= 0) {
            throw new BusinessException("该账号不是求职者");
        }
        return user;
    }

    private CandidateAccountVO toCandidateAccountVO(User user) {
        CandidateAccountVO vo = new CandidateAccountVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setStatus(user.getStatus());
        vo.setCreatedAt(user.getCreatedAt());
        vo.setLastLogin(user.getLastLogin());
        return vo;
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
        vo.setPositionId(post.getPositionId());
        vo.setStatus(post.getStatus());
        vo.setCreatedAt(post.getCreatedAt());
        if (post.getPositionId() != null) {
            Position position = positionMapper.selectById(post.getPositionId());
            if (position != null) {
                vo.setPositionName(position.getPositionName());
                vo.setDeptId(position.getDeptId());
                Department dept = departmentMapper.selectById(position.getDeptId());
                if (dept != null) {
                    vo.setDeptName(dept.getDeptName());
                }
            }
        }
        return vo;
    }

    private Position requireOrgPosition(Long positionId) {
        if (positionId == null) {
            throw new BusinessException("请选择关联组织岗位");
        }
        Position position = positionMapper.selectById(positionId);
        if (position == null || (position.getStatus() != null && position.getStatus() == 0)) {
            throw new BusinessException("组织岗位不存在或已禁用");
        }
        Department dept = departmentMapper.selectById(position.getDeptId());
        if (dept == null) {
            throw new BusinessException("岗位所属部门不存在");
        }
        return position;
    }

    private ApplicationDecisionResultVO hirePassedCandidate(JobApplication app) {
        JobPost post = requireJob(app.getJobPostId());
        if (post.getPositionId() == null) {
            throw new BusinessException("招聘岗位未关联组织岗位，请先编辑岗位并选择组织岗位后再录用");
        }
        Position position = requireOrgPosition(post.getPositionId());
        User user = userMapper.selectById(app.getCandidateUserId());
        if (user == null) {
            throw new BusinessException("候选人账号不存在");
        }
        if (user.getEmployeeId() != null) {
            Employee linked = employeeMapper.selectById(user.getEmployeeId());
            if (linked != null && (linked.getStatus() == null || linked.getStatus() != 3)) {
                throw new BusinessException("该候选人已关联在职员工，无法重复入职");
            }
        }

        LocalDate hireDate = LocalDate.now();
        LocalDate probationEnd = hireDate.plusMonths(DEFAULT_PROBATION_MONTHS);
        String empNo = nextEmpNo(user.getId());
        String displayName = StringUtils.hasText(user.getUsername()) ? user.getUsername() : ("员工" + user.getId());

        Employee employee = new Employee();
        employee.setEmpNo(empNo);
        employee.setName(displayName);
        employee.setDeptId(position.getDeptId());
        employee.setPositionId(position.getId());
        employee.setHireDate(hireDate);
        employee.setProbationEnd(probationEnd);
        employee.setEmploymentType(1);
        employee.setGender(1);
        employee.setStatus(2);
        employee.setRemark("招聘录用自动入职，申请ID=" + app.getId());
        employeeMapper.insert(employee);

        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getEmployeeId, employee.getId()));

        switchCandidateToEmployeeRole(user.getId(), position.getId());

        try {
            checklistService.startForEmployee(employee.getId(), "ONBOARD", "EMPLOYEE", employee.getId());
        } catch (Exception e) {
            log.warn("入职清单启动失败 empId={}: {}", employee.getId(), e.getMessage());
        }
        try {
            LeaveBalanceInitDTO bal = new LeaveBalanceInitDTO();
            bal.setYear(hireDate.getYear());
            bal.setOverwriteQuota(Boolean.FALSE);
            leaveService.initBalances(bal);
        } catch (Exception e) {
            log.warn("假期额度初始化失败 empId={}: {}", employee.getId(), e.getMessage());
        }

        log.info("招聘录用入职成功 appId={} empNo={} userId={} positionId={}",
                app.getId(), empNo, user.getId(), position.getId());
        return fillHireResult(new ApplicationDecisionResultVO(), employee, user.getId());
    }

    private ApplicationDecisionResultVO fillHireResult(ApplicationDecisionResultVO result, Employee employee, Long userId) {
        result.setDecision("PASSED");
        result.setEmployeeId(employee.getId());
        result.setEmpNo(employee.getEmpNo());
        result.setHireDate(employee.getHireDate());
        result.setProbationEnd(employee.getProbationEnd());
        result.setEmployeeStatus(employee.getStatus());
        result.setDeptId(employee.getDeptId());
        result.setPositionId(employee.getPositionId());
        if (userId != null) {
            User u = userMapper.selectById(userId);
            if (u != null) {
                result.setUsername(u.getUsername());
            }
        }
        Department dept = departmentMapper.selectById(employee.getDeptId());
        if (dept != null) {
            result.setDeptName(dept.getDeptName());
        }
        Position position = positionMapper.selectById(employee.getPositionId());
        if (position != null) {
            result.setPositionName(position.getPositionName());
        }
        return result;
    }

    private void switchCandidateToEmployeeRole(Long userId, Long positionId) {
        Role candidateRole = roleMapper.selectOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "CANDIDATE"));
        if (candidateRole != null) {
            userRoleMapper.delete(new LambdaQueryWrapper<UserRole>()
                    .eq(UserRole::getUserId, userId)
                    .eq(UserRole::getRoleId, candidateRole.getId()));
        }
        String roleCode = positionRoleDictService.resolveRoleCode(positionId);
        if (!StringUtils.hasText(roleCode)) {
            roleCode = "EMPLOYEE";
        }
        if ("SUPER_ADMIN".equals(roleCode) || "CANDIDATE".equals(roleCode)) {
            roleCode = "EMPLOYEE";
        }
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>()
                .eq(Role::getRoleCode, roleCode)
                .eq(Role::getStatus, 1));
        if (role == null) {
            role = roleMapper.selectOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "EMPLOYEE"));
        }
        if (role == null) {
            throw new BusinessException("员工角色未初始化");
        }
        Long exists = userRoleMapper.selectCount(new LambdaQueryWrapper<UserRole>()
                .eq(UserRole::getUserId, userId)
                .eq(UserRole::getRoleId, role.getId()));
        if (exists == null || exists <= 0) {
            UserRole ur = new UserRole();
            ur.setUserId(userId);
            ur.setRoleId(role.getId());
            userRoleMapper.insert(ur);
        }
    }

    private String nextEmpNo(Long userId) {
        String base = "H" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", userId == null ? 0 : (userId % 10000));
        String empNo = base;
        int i = 0;
        while (employeeMapper.selectCount(new LambdaQueryWrapper<Employee>().eq(Employee::getEmpNo, empNo)) > 0) {
            i++;
            empNo = base + "-" + i;
            if (i > 50) {
                empNo = "H" + System.currentTimeMillis();
                break;
            }
        }
        return empNo;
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
