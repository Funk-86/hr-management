package org.example.hrmanagement.module.workflow.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.annotation.OperationLog;
import org.example.hrmanagement.common.dto.PageQuery;
import org.example.hrmanagement.common.result.PageResult;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.workflow.dto.WfActionDTO;
import org.example.hrmanagement.module.workflow.service.WorkflowService;
import org.example.hrmanagement.module.workflow.vo.WfTodoVO;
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

    @Operation(summary = "审批当前节点")
    @OperationLog(module = "审批工作流", value = "审批节点")
    @PreAuthorize("isAuthenticated()")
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
