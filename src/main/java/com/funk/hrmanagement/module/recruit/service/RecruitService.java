package com.funk.hrmanagement.module.recruit.service;

import com.funk.hrmanagement.module.recruit.dto.*;
import com.funk.hrmanagement.module.recruit.dto.*;
import com.funk.hrmanagement.module.recruit.vo.ApplicationDecisionResultVO;
import com.funk.hrmanagement.module.recruit.vo.CandidateAccountVO;
import com.funk.hrmanagement.module.recruit.vo.InviteVO;
import com.funk.hrmanagement.module.recruit.vo.JobApplicationVO;
import com.funk.hrmanagement.module.recruit.vo.JobPostVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

public interface RecruitService {
    List<JobPostVO> listJobs();

    List<JobPostVO> listPublicJobs();

    JobPostVO getJob(Long id);

    JobPostVO createJob(JobPostCreateDTO dto);

    JobPostVO updateJob(Long id, JobPostUpdateDTO dto);

    JobApplicationVO apply(Long jobPostId, MultipartFile file, String resumeText, String inviteToken);

    List<JobApplicationVO> listApplications(Long jobPostId, String status, Integer minScore);

    ApplicationDecisionResultVO decide(Long id, ApplicationDecisionDTO dto);

    /** 面试结束后，面试官允许候选人再次投递/再次面试 */
    void reopen(Long id);

    InviteVO createInvite(InviteCreateDTO dto);

    InviteVO getInvitePublic(String token);

    Map<String, Object> registerCandidate(CandidateRegisterDTO dto);

    List<CandidateAccountVO> listCandidateAccounts(String keyword);

    CandidateAccountVO createCandidateAccount(CandidateAccountCreateDTO dto);

    void updateCandidateStatus(Long userId, Integer status);

    void resetCandidatePassword(Long userId, String password);
}
