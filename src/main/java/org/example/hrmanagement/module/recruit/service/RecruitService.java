package org.example.hrmanagement.module.recruit.service;

import org.example.hrmanagement.module.recruit.dto.*;
import org.example.hrmanagement.module.recruit.vo.InviteVO;
import org.example.hrmanagement.module.recruit.vo.JobApplicationVO;
import org.example.hrmanagement.module.recruit.vo.JobPostVO;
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

    void decide(Long id, ApplicationDecisionDTO dto);

    /** 面试结束后，面试官允许候选人再次投递/再次面试 */
    void reopen(Long id);

    InviteVO createInvite(InviteCreateDTO dto);

    InviteVO getInvitePublic(String token);

    Map<String, Object> registerCandidate(CandidateRegisterDTO dto);
}
