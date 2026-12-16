package com.funk.hrmanagement.module.workflow.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.common.security.EmployeeDataScope;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.position.mapper.PositionMapper;
import com.funk.hrmanagement.module.workflow.service.ApprovalPolicy;
import com.funk.hrmanagement.module.workflow.service.WorkflowRouting;
import com.funk.hrmanagement.module.workflow.service.WorkflowNotifications;
import com.funk.hrmanagement.module.workflow.service.WorkflowNotifications.Event;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.workflow.constant.WfTaskStatus;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import com.funk.hrmanagement.module.workflow.service.ManagerResolver;
import com.funk.hrmanagement.module.workflow.service.WorkflowCallback;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import com.funk.hrmanagement.module.workflow.vo.WfFlowDetailVO;
import com.funk.hrmanagement.module.workflow.vo.WfFlowNodeVO;
import com.funk.hrmanagement.module.workflow.vo.WfProgressVO;
import com.funk.hrmanagement.module.workflow.vo.WfTodoVO;
import com.funk.hrmanagement.module.attendance.entity.AttendanceAppeal;
import com.funk.hrmanagement.module.attendance.entity.FieldWorkRequest;
import com.funk.hrmanagement.module.attendance.entity.OvertimeRequest;
import com.funk.hrmanagement.module.attendance.mapper.AttendanceAppealMapper;
import com.funk.hrmanagement.module.attendance.mapper.FieldWorkRequestMapper;
import com.funk.hrmanagement.module.attendance.mapper.OvertimeRequestMapper;
import com.funk.hrmanagement.module.contract.entity.ContractRenew;
import com.funk.hrmanagement.module.contract.mapper.ContractRenewMapper;
import com.funk.hrmanagement.module.contract.service.ContractService;
import com.funk.hrmanagement.module.leave.entity.LeaveRequest;
import com.funk.hrmanagement.module.leave.entity.LeaveType;
import com.funk.hrmanagement.module.leave.mapper.LeaveRequestMapper;
import com.funk.hrmanagement.module.leave.mapper.LeaveTypeMapper;
import com.funk.hrmanagement.module.personnel.entity.PersonnelChange;
import com.funk.hrmanagement.module.personnel.mapper.PersonnelChangeMapper;
import com.funk.hrmanagement.module.personnel.service.PersonnelWorkflowSupport;
import com.funk.hrmanagement.module.retire.entity.RetireRecord;
import com.funk.hrmanagement.module.retire.mapper.RetireRecordMapper;
import com.funk.hrmanagement.module.retire.service.RetireService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowServiceImpl implements WorkflowService {

    private final WfTaskMapper wfTaskMapper;
    private final ManagerResolver managerResolver;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final ApprovalPolicy policy;
    private final EmployeeDataScope dataScope;
    private final WorkflowRouting routing;
    private final WorkflowNotifications notifications;
    private final List<WorkflowCallback> callbacks;
    private final LeaveRequestMapper leaveRequestMapper;
    private final LeaveTypeMapper leaveTypeMapper;
    private final OvertimeRequestMapper overtimeRequestMapper;
    private final AttendanceAppealMapper attendanceAppealMapper;
    private final FieldWorkRequestMapper fieldWorkRequestMapper;
    private final PersonnelChangeMapper personnelChangeMapper;
    private final ContractRenewMapper contractRenewMapper;
    private final RetireRecordMapper retireRecordMapper;

    private static final DateTimeFormatter FLOW_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Autowired
    @Lazy
    private PersonnelWorkflowSupport personnelWorkflowSupport;
    @Autowired
    @Lazy
    private ContractService contractService;
    @Autowired
    @Lazy
    private RetireService retireService;

    private WorkflowCallback callback(String bizType) {
        return callbacks.stream()
                .filter(c -> Objects.equals(c.bizType(), bizType))
                .findFirst()
                .orElseThrow(() -> new BusinessException("未注册业务回调: " + bizType));
    }


    @Override
    @Transactional
    public void startTwoLevel(String bizType, Long bizId, Long subjectEmpId, String hrRole) {
        LoginUser user = SecurityUtil.getLoginUser();
        Long managerId = managerResolver.resolveFor(subjectEmpId, user.getEmployeeId());
        WfTask first = newTask(bizType, bizId, user, subjectEmpId, 1);
        first.setAssigneeEmpId(managerId);
        if (managerId == null) {
            first.setStatus(WfTaskStatus.SKIPPED);
            first.setRemark("逐级查找后无可用上级或需回避本人，直接转人事终审");
            first.setActedAt(LocalDateTime.now());
        } else {
            first.setActivatedAt(LocalDateTime.now());
        }
        WfTask second = newTask(bizType, bizId, user, subjectEmpId, 2);
        second.setAssigneeRole(hrRole);
        if (managerId == null) second.setActivatedAt(LocalDateTime.now());
        wfTaskMapper.insert(first);
        wfTaskMapper.insert(second);
        notifications.alert(managerId == null ? second : first, Event.PENDING);
        notifications.copySubject(first);
    }

    private WfTask newTask(String type, Long id, LoginUser user, Long subject, int seq) {
        WfTask t = new WfTask();
        t.setBizType(type);
        t.setBizId(id);
        t.setNodeSeq(seq);
        t.setNodeCode(seq == 1 ? "MANAGER" : "HR");
        t.setApplicantEmpId(user.getEmployeeId());
        t.setApplicantUserId(user.getUserId());
        t.setSubjectEmpId(subject);
        t.setRouteVersion(1);
        t.setStatus(WfTaskStatus.PENDING);
        t.setCreatedAt(LocalDateTime.now());
        return t;
    }

    @Override
    @Transactional
    public void approveCurrent(String bizType, Long bizId, boolean approved, String remark) {
        approveTask(bizType, bizId, null, approved, remark);
    }

    private static WfTask current(List<WfTask> flow) {
        return flow.stream().filter(t -> t.getStatus() == WfTaskStatus.PENDING && t.getActivatedAt() != null)
                .findFirst().orElse(null);
    }

    @Override
    @Transactional
    public void approveTask(String bizType, Long bizId, Long taskId, boolean approved, String remark) {
        LoginUser user = SecurityUtil.getLoginUser();
        List<WfTask> flow = wfTaskMapper.lockFlow(bizType, bizId);
        WfTask task = current(flow);
        if (task == null || (taskId != null && !taskId.equals(task.getId()))) {
            throw new BusinessException("审批进度已变化，请刷新后重试");
        }
        if (!policy.canAct(task, user)) throw new BusinessException("当前审批节点不属于您或需回避本人");
        if (!approved && !StringUtils.hasText(remark)) throw new BusinessException("请填写驳回原因");
        // 假勤等业务表的审批意见列为 VARCHAR(255)，统一入口和旧业务入口采用相同上限。
        if (remark != null && remark.length() > 255) throw new BusinessException("审批意见不能超过255字");
        if (task.getNodeSeq() == 1 && !Objects.equals(task.getAssigneeEmpId(),
                managerResolver.resolveFor(task.getSubjectEmpId(), task.getApplicantEmpId()))) {
            throw new BusinessException("部门负责人已变化，请同步待办后重试");
        }
        if (flow.size() != 2) throw new BusinessException("审批节点缺失，请联系管理员");
        WorkflowCallback cb = callback(bizType);
        boolean waitsForEffect = approved && task.getNodeSeq() == 2 && cb.needsEffectStep();
        int claimed = wfTaskMapper.update(null, new LambdaUpdateWrapper<WfTask>()
                .eq(WfTask::getId, task.getId()).eq(WfTask::getStatus, WfTaskStatus.PENDING)
                .set(WfTask::getStatus, approved ? WfTaskStatus.APPROVED : WfTaskStatus.REJECTED)
                .set(WfTask::getActionEmpId, user.getEmployeeId())
                .set(WfTask::getActionUserId, user.getUserId())
                .set(WfTask::getRemark, remark)
                .set(waitsForEffect, WfTask::getEffectState, "WAITING")
                .set(WfTask::getActedAt, LocalDateTime.now()));
        if (claimed != 1) throw new BusinessException("该审批节点已处理");
        notifications.close(task);
        if (!approved) {
            cancelRemaining(bizType, bizId);
            cb.onRejected(bizId, remark);
            notifications.result(task, Event.REJECTED);
        } else if (task.getNodeSeq() == 1) {
            WfTask next = flow.get(1);
            next.setPreviousUserId(user.getUserId());
            next.setPreviousEmpId(user.getEmployeeId());
            routing.activate(next);
        } else {
            notifications.result(task, Event.APPROVED);
            cb.onFinalApproved(bizId, remark);
        }
    }

    private void cancelRemaining(String bizType, Long bizId) {
        wfTaskMapper.update(null, new LambdaUpdateWrapper<WfTask>().eq(WfTask::getBizType, bizType)
                .eq(WfTask::getBizId, bizId).eq(WfTask::getStatus, WfTaskStatus.PENDING)
                .set(WfTask::getStatus, WfTaskStatus.CANCELLED).set(WfTask::getActedAt, LocalDateTime.now()));
    }

    @Override
    @Transactional
    public void cancelFlow(String bizType, Long bizId) {
        List<WfTask> flow = wfTaskMapper.lockFlow(bizType, bizId);
        if (flow.isEmpty()) return; // 历史单据可能早于工作流
        WfTask task = current(flow);
        if (task != null) {
            cancelRemaining(bizType, bizId);
            notifications.close(task);
            notifications.alert(task, Event.CANCELLED);
        } else {
            task = flow.get(flow.size() - 1);
            if (!("WAITING".equals(task.getEffectState()) || "FAILED".equals(task.getEffectState()))) {
                throw new BusinessException("审批状态已变化，无法撤销");
            }
            wfTaskMapper.update(null, new LambdaUpdateWrapper<WfTask>().eq(WfTask::getId, task.getId())
                    .set(WfTask::getEffectState, "CANCELLED").set(WfTask::getEffectAt, LocalDateTime.now())
                    .set(WfTask::getEffectNote, null));
        }
        notifications.result(task, Event.CANCELLED);
    }

    @Override
    @Transactional
    public void effectApplied(String bizType, Long bizId) {
        List<WfTask> flow = wfTaskMapper.lockFlow(bizType, bizId);
        if (flow.isEmpty()) return;
        WfTask terminal = flow.get(flow.size() - 1);
        int changed = wfTaskMapper.update(null, new LambdaUpdateWrapper<WfTask>()
                .eq(WfTask::getId, terminal.getId()).eq(WfTask::getStatus, WfTaskStatus.APPROVED)
                .in(WfTask::getEffectState, "WAITING", "FAILED")
                .set(WfTask::getEffectState, "APPLIED").set(WfTask::getEffectAt, LocalDateTime.now())
                .set(WfTask::getEffectNote, null));
        if (changed != 1) throw new BusinessException("审批状态已变化，不能重复生效");
        notifications.result(terminal, Event.APPLIED);
    }

    @Override
    public long pendingCount() {
        return wfTaskMapper.selectCount(policy.pending(SecurityUtil.getLoginUser()));
    }

    @Override
    public PageResult<WfTodoVO> pageTodos(String scope, String bizType, PageQuery page) {
        LoginUser user = SecurityUtil.getLoginUser();
        LambdaQueryWrapper<WfTask> qw = policy.list(scope == null ? "pending" : scope, user);
        if (StringUtils.hasText(bizType)) qw.eq(WfTask::getBizType, bizType);
        qw.orderByDesc(WfTask::getCreatedAt, WfTask::getId);
        IPage<WfTask> result = wfTaskMapper.selectPage(new Page<>(page.getPageNum(), page.getPageSize()), qw);
        List<WfTask> rows = result.getRecords();
        Set<Long> ids = new java.util.HashSet<>();
        Set<Long> changes = new java.util.HashSet<>();
        for (WfTask task : rows) {
            ids.add(task.getApplicantEmpId());
            ids.add(task.getSubjectEmpId());
            ids.add(task.getAssigneeEmpId());
            if ("PERSONNEL".equals(task.getBizType())) changes.add(task.getBizId());
        }
        ids.remove(null);
        Map<Long, String> names = new HashMap<>();
        if (!ids.isEmpty()) employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                .select(Employee::getId, Employee::getName).in(Employee::getId, ids))
                .forEach(emp -> names.put(emp.getId(), emp.getName()));
        Map<Long, Integer> types = new HashMap<>();
        if (!changes.isEmpty()) personnelChangeMapper.selectList(new LambdaQueryWrapper<PersonnelChange>()
                .select(PersonnelChange::getId, PersonnelChange::getChangeType).in(PersonnelChange::getId, changes))
                .forEach(change -> types.put(change.getId(), change.getChangeType()));
        return PageResult.of(result, rows.stream().map(t -> {
            WfTodoVO vo = new WfTodoVO();
            vo.setTaskId(t.getId());
            vo.setBizType(t.getBizType());
            vo.setBizId(t.getBizId());
            vo.setNodeSeq(t.getNodeSeq());
            vo.setNodeCode(t.getNodeCode());
            vo.setStatus(t.getStatus());
            vo.setActionableByMe(policy.canAct(t, user));
            vo.setAssigneeHint(assigneeHint(t, names));
            vo.setApplicantName(names.getOrDefault(t.getApplicantEmpId(), "管理员"));
            vo.setSubjectName(names.get(t.getSubjectEmpId()));
            vo.setTitle(WorkflowNotifications.businessName(t.getBizType(), types.get(t.getBizId())) + "申请 #" + t.getBizId());
            vo.setLink(WorkflowNotifications.link(t));
            vo.setCreatedAt(t.getCreatedAt());
            vo.setActivatedAt(t.getActivatedAt());
            vo.setActedAt(t.getActedAt());
            boolean salaryMasked = "PERSONNEL".equals(t.getBizType()) && Integer.valueOf(2).equals(types.get(t.getBizId()))
                    && !ApprovalPolicy.canSeeSalary(t.getSubjectEmpId()) && !policy.participates(List.of(t), user);
            if (!salaryMasked) {
                vo.setRemark(t.getRemark());
                vo.setEffectNote(t.getEffectNote());
            }
            vo.setEffectState(t.getEffectState());
            return vo;
        }).toList());
    }

    @Override
    public Map<Long, WfProgressVO> describeCurrentBatch(String bizType, Collection<Long> bizIds) {
        Map<Long, WfProgressVO> result = new HashMap<>();
        if (bizIds == null || bizIds.isEmpty() || !StringUtils.hasText(bizType)) {
            return result;
        }
        List<WfTask> tasks = wfTaskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getBizType, bizType)
                .in(WfTask::getBizId, bizIds)
                .eq(WfTask::getStatus, WfTaskStatus.PENDING)
                .isNotNull(WfTask::getActivatedAt)
                .orderByAsc(WfTask::getBizId)
                .orderByAsc(WfTask::getNodeSeq));
        Map<Long, WfTask> currentByBiz = new HashMap<>();
        for (WfTask task : tasks) {
            currentByBiz.putIfAbsent(task.getBizId(), task);
        }
        Set<Long> empIds = currentByBiz.values().stream()
                .map(WfTask::getAssigneeEmpId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> names = empIds.isEmpty()
                ? new HashMap<>()
                : employeeMapper.selectBatchIds(empIds).stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));
        LoginUser user = SecurityUtil.getLoginUser();
        for (Map.Entry<Long, WfTask> e : currentByBiz.entrySet()) {
            result.put(e.getKey(), toProgress(e.getValue(), names, user));
        }
        return result;
    }

    @Override
    public WfFlowDetailVO getFlowDetail(String bizType, Long bizId) {
        if (!StringUtils.hasText(bizType) || bizId == null) {
            throw new BusinessException("参数不完整");
        }
        List<WfTask> tasks = wfTaskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getBizType, bizType)
                .eq(WfTask::getBizId, bizId)
                .orderByAsc(WfTask::getNodeSeq));
        if (tasks.isEmpty()) {
            throw new BusinessException("未找到审批流程");
        }
        if (SecurityUtil.hasRole("DEPT_MANAGER") && tasks.get(0).getSubjectEmpId() != null
                && !policy.participates(tasks, SecurityUtil.getLoginUser())) {
            dataScope.assertCanView(tasks.get(0).getSubjectEmpId());
        } else {
            policy.checkView(tasks, SecurityUtil.getLoginUser());
        }
        Set<Long> empIds = new java.util.HashSet<>();
        for (WfTask task : tasks) {
            if (task.getAssigneeEmpId() != null) empIds.add(task.getAssigneeEmpId());
            if (task.getActionEmpId() != null) empIds.add(task.getActionEmpId());
            if (task.getApplicantEmpId() != null) empIds.add(task.getApplicantEmpId());
        }
        Map<Long, String> names = empIds.isEmpty()
                ? new HashMap<>()
                : employeeMapper.selectBatchIds(empIds).stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));

        Integer currentSeq = null;
        WfTask actionable = null;
        for (WfTask task : tasks) {
            if (Objects.equals(task.getStatus(), WfTaskStatus.PENDING) && task.getActivatedAt() != null) {
                currentSeq = task.getNodeSeq();
                actionable = task;
                break;
            }
        }

        LoginUser user = SecurityUtil.getLoginUser();
        WfFlowDetailVO detail = new WfFlowDetailVO();
        detail.setBizType(bizType);
        detail.setBizId(bizId);
        detail.setTitle(WorkflowNotifications.businessName(bizType, null) + "申请 #" + bizId);
        detail.setApplicantEmpId(tasks.get(0).getApplicantEmpId());
        WfTask first = tasks.get(0);
        WfTask last = tasks.get(tasks.size() - 1);
        detail.setApplicantName(names.getOrDefault(first.getApplicantEmpId(), "管理员"));
        detail.setEffectState(last.getEffectState());
        detail.setEffectAt(last.getEffectAt());
        detail.setEffectNote(last.getEffectNote());
        detail.setHandovers(wfTaskMapper.handovers(first.getId()));
        Employee subject = first.getSubjectEmpId() == null ? null : employeeMapper.selectById(first.getSubjectEmpId());
        if (subject != null) {
            detail.setSubjectName(subject.getName());
            var dept = subject.getDeptId() == null ? null : departmentMapper.selectById(subject.getDeptId());
            var position = subject.getPositionId() == null ? null : positionMapper.selectById(subject.getPositionId());
            detail.setDepartmentName(dept == null ? null : dept.getDeptName());
            detail.setPositionName(position == null ? null : position.getPositionName());
        }
        detail.setCreatedAt(tasks.get(0).getCreatedAt());
        boolean salaryMasked = fillBizContent(detail, policy.participates(tasks, user));
        if (salaryMasked) detail.setEffectNote(null);
        detail.setCurrentNodeSeq(currentSeq);
        detail.setActionableByMe(actionable != null && policy.canAct(actionable, user));

        List<WfFlowNodeVO> nodes = new ArrayList<>();
        for (WfTask task : tasks) {
            WfFlowNodeVO node = new WfFlowNodeVO();
            node.setTaskId(task.getId());
            node.setNodeSeq(task.getNodeSeq());
            node.setNodeCode(task.getNodeCode());
            node.setNodeLabel(nodeLabel(task.getNodeCode()));
            node.setStatus(task.getStatus());
            node.setStatusLabel(statusLabel(task.getStatus()));
            node.setAssigneeHint(assigneeHint(task, names));
            node.setActionEmpName(task.getActionEmpId() == null ? null : names.get(task.getActionEmpId()));
            node.setRemark(salaryMasked ? null : task.getRemark());
            node.setActivatedAt(task.getActivatedAt());
            node.setActedAt(task.getActedAt());
            if (node.getActionEmpName() == null && task.getActionUserId() != null) node.setActionEmpName("管理员");
            if (task.getStatus() == 0 && task.getActivatedAt() == null) node.setStatusLabel("等待前序审批");
            node.setCreatedAt(task.getCreatedAt());
            node.setStepStatus(stepStatus(task, currentSeq));
            nodes.add(node);
        }
        detail.setNodes(nodes);
        return detail;
    }

    private WfProgressVO toProgress(WfTask current, Map<Long, String> names, LoginUser user) {
        WfProgressVO vo = new WfProgressVO();
        vo.setNodeCode(current.getNodeCode());
        vo.setTaskId(current.getId());
        if ("MANAGER".equals(current.getNodeCode())) {
            vo.setNodeLabel("直属上级");
            String name = current.getAssigneeEmpId() == null ? null : names.get(current.getAssigneeEmpId());
            vo.setAssigneeHint(StringUtils.hasText(name) ? "待 " + name + " 审批" : "待直属上级审批");
        } else {
            vo.setNodeLabel("人事审批");
            vo.setAssigneeHint("待" + hrRoleLabel(current.getAssigneeRole()) + "审批");
        }
        vo.setActionableByMe(policy.canAct(current, user));
        return vo;
    }

    private static String nodeLabel(String code) {
        if ("MANAGER".equals(code)) return "直属上级";
        if ("HR".equals(code)) return "人事审批";
        return code == null ? "-" : code;
    }

    private static String statusLabel(Integer status) {
        if (status == null) return "-";
        return switch (status) {
            case 0 -> "待审批";
            case 1 -> "已通过";
            case 2 -> "已驳回";
            case 3 -> "已跳过";
            case 4 -> "已取消";
            default -> String.valueOf(status);
        };
    }

    private static String stepStatus(WfTask task, Integer currentSeq) {
        Integer st = task.getStatus();
        if (st == null) return "wait";
        if (st == WfTaskStatus.APPROVED || st == WfTaskStatus.SKIPPED) return "finish";
        if (st == WfTaskStatus.REJECTED) return "error";
        if (st == WfTaskStatus.CANCELLED) return "wait";
        if (st == WfTaskStatus.PENDING && currentSeq != null && Objects.equals(task.getNodeSeq(), currentSeq)) {
            return "process";
        }
        return "wait";
    }

    private static String assigneeHint(WfTask task, Map<Long, String> names) {
        if ("MANAGER".equals(task.getNodeCode())) {
            String name = task.getAssigneeEmpId() == null ? null : names.get(task.getAssigneeEmpId());
            return StringUtils.hasText(name) ? name : "直属上级";
        }
        return hrRoleLabel(task.getAssigneeRole());
    }

    private static String hrRoleLabel(String role) {
        if (!StringUtils.hasText(role)) {
            return "人事";
        }
        return switch (role) {
            case "HR_ER" -> "员工关系";
            case "HR_SSC" -> "共享服务";
            case "HR_ADMIN" -> "人事管理员";
            case "HR_COMP" -> "薪酬专员";
            default -> role;
        };
    }

    private boolean fillBizContent(WfFlowDetailVO detail, boolean participant) {
        String type = detail.getBizType();
        Long id = detail.getBizId();
        if (type == null || id == null) {
            return false;
        }
        switch (type) {
            case "LEAVE" -> {
                LeaveRequest row = leaveRequestMapper.selectById(id);
                if (row == null) {
                    return false;
                }
                String typeName = "";
                if (row.getLeaveTypeId() != null) {
                    LeaveType leaveType = leaveTypeMapper.selectById(row.getLeaveTypeId());
                    if (leaveType != null && StringUtils.hasText(leaveType.getTypeName())) {
                        typeName = leaveType.getTypeName() + "，";
                    }
                }
                String days = row.getDays() == null ? "" : row.getDays().stripTrailingZeros().toPlainString() + " 天";
                detail.setSummary(typeName + formatRange(row.getStartTime(), row.getEndTime())
                        + (days.isEmpty() ? "" : "，共 " + days));
                detail.setReason(row.getReason());
            }
            case "OVERTIME" -> {
                OvertimeRequest row = overtimeRequestMapper.selectById(id);
                if (row == null) {
                    return false;
                }
                detail.setSummary(row.getWorkDate() + " "
                        + (row.getStartTime() == null ? "" : row.getStartTime().toString())
                        + " 至 "
                        + (row.getEndTime() == null ? "" : row.getEndTime().toString())
                        + (row.getHours() == null ? "" : "，" + row.getHours().stripTrailingZeros().toPlainString() + " 小时")
                        + ("LEAVE".equalsIgnoreCase(row.getCompensateType()) ? "，调休" : "，加班费"));
                detail.setReason(row.getReason());
            }
            case "MAKEUP" -> {
                AttendanceAppeal row = attendanceAppealMapper.selectById(id);
                if (row == null) {
                    return false;
                }
                detail.setSummary("补卡日期 " + row.getAttendDate()
                        + (row.getCheckIn() == null ? "" : "，上班 " + row.getCheckIn())
                        + (row.getCheckOut() == null ? "" : "，下班 " + row.getCheckOut()));
                detail.setReason(row.getReason());
            }
            case "FIELD" -> {
                FieldWorkRequest row = fieldWorkRequestMapper.selectById(id);
                if (row == null) {
                    return false;
                }
                detail.setSummary(row.getWorkDate() + (StringUtils.hasText(row.getLocation()) ? "，" + row.getLocation() : ""));
                detail.setReason(row.getReason());
            }
            case "PERSONNEL" -> {
                PersonnelChange row = personnelChangeMapper.selectById(id);
                if (row == null) {
                    return false;
                }
                String label = WorkflowNotifications.businessName(type, row.getChangeType());
                detail.setTitle(label + "申请 #" + id);
                String details = "";
                boolean masked = row.getChangeType() == 2 && !participant && !ApprovalPolicy.canSeeSalary(row.getEmployeeId());
                if (row.getChangeType() == 2) {
                    details = masked ? "（金额仅对经办人可见）" : "，原底薪 " +
                            (row.getOldSalary() == null ? "未设定" : row.getOldSalary()) + " → " + row.getNewSalary();
                } else if (row.getChangeType() == 1 && row.getToPositionId() != null) {
                    var target = positionMapper.selectById(row.getToPositionId());
                    var department = departmentMapper.selectById(row.getToDeptId());
                    details = "，调往 " + (department == null ? "" : department.getDeptName()) + " / "
                            + (target == null ? "" : target.getPositionName());
                }
                detail.setSummary(label + details
                        + (row.getEffectiveDate() == null ? "" : "，生效日 " + row.getEffectiveDate()));
                detail.setReason(masked ? "仅经办人可见" : row.getReason());
                return masked;
            }
            case "CONTRACT_RENEW" -> {
                ContractRenew row = contractRenewMapper.selectById(id);
                if (row == null) {
                    return false;
                }
                detail.setSummary("续签至 " + row.getNewEndDate()
                        + (row.getEffectiveDate() == null ? "" : "，生效日 " + row.getEffectiveDate()));
                detail.setReason(row.getRemark());
            }
            case "RETIRE" -> {
                RetireRecord row = retireRecordMapper.selectById(id);
                if (row == null) {
                    return false;
                }
                detail.setSummary(row.getRetireDate() == null ? "" : "退休日期 " + row.getRetireDate());
                detail.setReason(row.getReason());
            }
            default -> {
            }
        }
        return false;
    }

    private static String formatRange(LocalDateTime start, LocalDateTime end) {
        String left = start == null ? "-" : start.format(FLOW_TIME);
        String right = end == null ? "-" : end.format(FLOW_TIME);
        return left + " 至 " + right;
    }

    @Override
    public int runAutoEffects() {
        int n = 0;
        try {
            n += personnelWorkflowSupport.autoEffectDue();
        } catch (Exception e) {
            log.error("人事变更自动生效失败", e);
        }
        try {
            n += contractService.autoEffectRenewDue();
        } catch (Exception e) {
            log.error("合同续签自动生效失败", e);
        }
        try {
            n += retireService.autoEffectDue();
        } catch (Exception e) {
            log.error("退休自动生效失败", e);
        }
        return n;
    }
}
