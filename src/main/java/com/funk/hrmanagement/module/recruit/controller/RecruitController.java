package com.funk.hrmanagement.module.recruit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.recruit.dto.ApplicationDecisionDTO;
import com.funk.hrmanagement.module.recruit.dto.CandidateAccountCreateDTO;
import com.funk.hrmanagement.module.recruit.dto.CandidateResetPasswordDTO;
import com.funk.hrmanagement.module.recruit.dto.CandidateStatusDTO;
import com.funk.hrmanagement.module.recruit.dto.InviteCreateDTO;
import com.funk.hrmanagement.module.recruit.dto.JobPostCreateDTO;
import com.funk.hrmanagement.module.recruit.dto.JobPostUpdateDTO;
import com.funk.hrmanagement.module.recruit.service.RecruitService;
import com.funk.hrmanagement.module.recruit.vo.ApplicationDecisionResultVO;
import com.funk.hrmanagement.module.recruit.vo.CandidateAccountVO;
import com.funk.hrmanagement.module.recruit.vo.InviteVO;
import com.funk.hrmanagement.module.recruit.vo.JobApplicationVO;
import com.funk.hrmanagement.module.recruit.vo.JobPostVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "招聘管理")
@RestController
@RequestMapping("/recruit")
@RequiredArgsConstructor
public class RecruitController {

    private final RecruitService recruitService;

    @Operation(summary = "公开职位列表")
    @GetMapping("/jobs/public")
    public Result<List<JobPostVO>> listPublicJobs() {
        return Result.success(recruitService.listPublicJobs());
    }

    @Operation(summary = "公开邀请信息")
    @GetMapping("/invites/{token}/public")
    public Result<InviteVO> invitePublic(@PathVariable String token) {
        return Result.success(recruitService.getInvitePublic(token));
    }

    @Operation(summary = "职位列表")
    @GetMapping("/jobs")
    @PreAuthorize("isAuthenticated()")
    public Result<List<JobPostVO>> listJobs() {
        return Result.success(recruitService.listJobs());
    }

    @Operation(summary = "职位详情")
    @GetMapping("/jobs/{id}")
    @PreAuthorize("isAuthenticated()")
    public Result<JobPostVO> getJob(@PathVariable Long id) {
        return Result.success(recruitService.getJob(id));
    }

    @Operation(summary = "创建职位")
    @PostMapping("/jobs")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<JobPostVO> createJob(@Valid @RequestBody JobPostCreateDTO dto) {
        return Result.success(recruitService.createJob(dto));
    }

    @Operation(summary = "更新职位")
    @PutMapping("/jobs/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<JobPostVO> updateJob(@PathVariable Long id, @Valid @RequestBody JobPostUpdateDTO dto) {
        return Result.success(recruitService.updateJob(id, dto));
    }

    @Operation(summary = "投递简历")
    @PostMapping("/applications")
    @PreAuthorize("hasAnyRole('CANDIDATE','SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<JobApplicationVO> apply(
            @RequestParam Long jobPostId,
            @RequestParam(required = false) MultipartFile file,
            @RequestParam(required = false) String resumeText,
            @RequestParam(required = false) String inviteToken) {
        return Result.success(recruitService.apply(jobPostId, file, resumeText, inviteToken));
    }

    @Operation(summary = "投递列表")
    @GetMapping("/applications")
    @PreAuthorize("isAuthenticated()")
    public Result<List<JobApplicationVO>> listApplications(
            @RequestParam(required = false) Long jobPostId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer minScore) {
        return Result.success(recruitService.listApplications(jobPostId, status, minScore));
    }

    @Operation(summary = "录用决策")
    @PutMapping("/applications/{id}/decision")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<ApplicationDecisionResultVO> decide(
            @PathVariable Long id, @Valid @RequestBody ApplicationDecisionDTO dto) {
        return Result.success(recruitService.decide(id, dto));
    }

    @Operation(summary = "允许再次面试（置为可再次投递）")
    @PutMapping("/applications/{id}/reopen")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<Void> reopen(@PathVariable Long id) {
        recruitService.reopen(id);
        return Result.success();
    }

    @Operation(summary = "创建邀请")
    @PostMapping("/invites")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<InviteVO> createInvite(@Valid @RequestBody InviteCreateDTO dto) {
        return Result.success(recruitService.createInvite(dto));
    }

    @Operation(summary = "求职者账户列表")
    @GetMapping("/candidates")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<List<CandidateAccountVO>> listCandidates(
            @RequestParam(required = false) String keyword) {
        return Result.success(recruitService.listCandidateAccounts(keyword));
    }

    @Operation(summary = "创建求职者账户")
    @PostMapping("/candidates")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<CandidateAccountVO> createCandidate(@Valid @RequestBody CandidateAccountCreateDTO dto) {
        return Result.success(recruitService.createCandidateAccount(dto));
    }

    @Operation(summary = "启用/禁用求职者账户")
    @PutMapping("/candidates/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<Void> updateCandidateStatus(
            @PathVariable Long id, @Valid @RequestBody CandidateStatusDTO dto) {
        recruitService.updateCandidateStatus(id, dto.getStatus());
        return Result.success();
    }

    @Operation(summary = "重置求职者密码")
    @PutMapping("/candidates/{id}/password")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    public Result<Void> resetCandidatePassword(
            @PathVariable Long id, @Valid @RequestBody CandidateResetPasswordDTO dto) {
        recruitService.resetCandidatePassword(id, dto.getPassword());
        return Result.success();
    }
}
