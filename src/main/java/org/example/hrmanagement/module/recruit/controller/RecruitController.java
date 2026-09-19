package org.example.hrmanagement.module.recruit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.recruit.dto.ApplicationDecisionDTO;
import org.example.hrmanagement.module.recruit.dto.InviteCreateDTO;
import org.example.hrmanagement.module.recruit.dto.JobPostCreateDTO;
import org.example.hrmanagement.module.recruit.dto.JobPostUpdateDTO;
import org.example.hrmanagement.module.recruit.service.RecruitService;
import org.example.hrmanagement.module.recruit.vo.InviteVO;
import org.example.hrmanagement.module.recruit.vo.JobApplicationVO;
import org.example.hrmanagement.module.recruit.vo.JobPostVO;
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
    public Result<JobPostVO> updateJob(@PathVariable Long id, @RequestBody JobPostUpdateDTO dto) {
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
    public Result<Void> decide(@PathVariable Long id, @Valid @RequestBody ApplicationDecisionDTO dto) {
        recruitService.decide(id, dto);
        return Result.success();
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
}
