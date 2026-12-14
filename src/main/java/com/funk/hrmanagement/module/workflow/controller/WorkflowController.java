package com.funk.hrmanagement.module.workflow.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.annotation.OperationLog;
import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.workflow.dto.WfActionDTO;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import com.funk.hrmanagement.module.workflow.vo.WfFlowDetailVO;
import com.funk.hrmanagement.module.workflow.vo.WfTodoVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "审批工作流")
@RestController
@RequestMapping("/workflow")
@RequiredArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;

    @Operation(summary = "统一待办列表")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/todos")
    public Result<PageResult<WfTodoVO>> todos(
            @RequestParam(defaultValue = "pending") String scope,
            @RequestParam(required = false) String bizType,
            @Valid PageQuery page) {
        return Result.success(workflowService.pageTodos(scope, bizType, page));
    }

    @Operation(summary = "审批流详情（节点进度）")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{bizType}/{bizId}/flow")
    public Result<WfFlowDetailVO> flowDetail(@PathVariable String bizType, @PathVariable Long bizId) {
        return Result.success(workflowService.getFlowDetail(bizType, bizId));
    }

    @Operation(summary = "审批当前节点")
    @OperationLog(module = "审批工作流", value = "审批节点")
    @PreAuthorize("hasAuthority('feat.workflow.approve') or hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_COMP','HR_ER','DEPT_MANAGER')")
    @PostMapping("/{bizType}/{bizId}/action")
    public Result<Void> action(
            @PathVariable String bizType,
            @PathVariable Long bizId,
            @RequestBody WfActionDTO dto) {
        boolean approved = dto.getApproved() == null || Boolean.TRUE.equals(dto.getApproved());
        workflowService.approveCurrent(bizType, bizId, approved, dto.getRemark());
        return Result.success();
    }
}
