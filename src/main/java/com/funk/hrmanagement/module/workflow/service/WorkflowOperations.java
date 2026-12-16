package com.funk.hrmanagement.module.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 合同续签、退休办理的业务操作权限。流程参与人用实际发起账号判定，不能把代办对象当作发起人。 */
@Component
@RequiredArgsConstructor
public class WorkflowOperations {
    private final WfTaskMapper tasks;

    public record Access(boolean cancellableByMe, boolean effectiveByMe, String effectNote) {}

    public Map<Long, List<WfTask>> load(String type, Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return tasks.selectList(new LambdaQueryWrapper<WfTask>().eq(WfTask::getBizType, type)
                        .in(WfTask::getBizId, ids).orderByAsc(WfTask::getNodeSeq))
                .stream().collect(Collectors.groupingBy(WfTask::getBizId));
    }

    public static Access access(String role, Integer status, Long employeeId, List<WfTask> flow) {
        if (!ApprovalPolicy.administers(role)) return new Access(false, false, null);
        WfTask first = flow == null || flow.isEmpty() ? null : flow.get(0);
        WfTask last = first == null ? null : flow.get(flow.size() - 1);
        boolean initiator = first != null && (first.getApplicantUserId() != null
                ? first.getApplicantUserId().equals(SecurityUtil.getUserId())
                : first.getApplicantEmpId() != null && first.getApplicantEmpId().equals(SecurityUtil.getEmployeeId()));
        boolean withdraw = Integer.valueOf(0).equals(status) && (initiator || SecurityUtil.isSuperAdmin());
        boolean apply = Integer.valueOf(1).equals(status)
                && !Objects.equals(employeeId, SecurityUtil.getEmployeeId())
                && (last == null || "WAITING".equals(last.getEffectState()) || "FAILED".equals(last.getEffectState()));
        return new Access(withdraw || apply, apply, last == null ? null : last.getEffectNote());
    }
}
