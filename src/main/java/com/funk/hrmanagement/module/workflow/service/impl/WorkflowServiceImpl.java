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
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.auth.mapper.RoleMapper;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.auth.mapper.UserRoleMapper;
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
    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;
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
    public void startTwoLevel(String bizType, Long bizId, Long applicantEmpId, String hrRole) {
        cancelOpenTasks(bizType, bizId);
        Long managerId = managerResolver.resolveManagerEmployeeId(applicantEmpId);
        if (managerId != null) {
            insertTask(bizType, bizId, 1, "MANAGER", managerId, null, WfTaskStatus.PENDING, applicantEmpId);
            insertTask(bizType, bizId, 2, "HR", null, hrRole, WfTaskStatus.PENDING, applicantEmpId);
            // 人事节点等待一级审批完成——状态保持待审，但仅一级可操作
        } else {
            insertTask(bizType, bizId, 1, "MANAGER", null, null, WfTaskStatus.SKIPPED, applicantEmpId);
            insertTask(bizType, bizId, 2, "HR", null, hrRole, WfTaskStatus.PENDING, applicantEmpId);
        }
    }

    private void insertTask(String bizType, Long bizId, int seq, String code,
                            Long assigneeEmpId, String assigneeRole, int status, Long applicantEmpId) {
        WfTask t = new WfTask();
        t.setBizType(bizType);
        t.setBizId(bizId);
        t.setNodeSeq(seq);
        t.setNodeCode(code);
        t.setAssigneeEmpId(assigneeEmpId);
        t.setAssigneeRole(assigneeRole);
        t.setApplicantEmpId(applicantEmpId);
        t.setStatus(status);
        t.setCreatedAt(LocalDateTime.now());
        if (status == WfTaskStatus.SKIPPED) {
            t.setRemark("无上级，自动跳过");
            t.setActedAt(LocalDateTime.now());
        }
        wfTaskMapper.insert(t);
    }

    @Override
    @Transactional
    public void approveCurrent(String bizType, Long bizId, boolean approved, String remark) {
        LoginUser user = SecurityUtil.getLoginUser();
        Long empId = user.getEmployeeId();
        WfTask current = findActionableTask(bizType, bizId, user);
        if (current == null) {
            throw new BusinessException("当前没有可处理的审批节点");
        }
        int nextStatus = approved ? WfTaskStatus.APPROVED : WfTaskStatus.REJECTED;
        int claimed = wfTaskMapper.update(null, new LambdaUpdateWrapper<WfTask>()
                .eq(WfTask::getId, current.getId())
                .eq(WfTask::getStatus, WfTaskStatus.PENDING)
                .set(WfTask::getStatus, nextStatus)
                .set(WfTask::getActionEmpId, empId)
                .set(WfTask::getActionUserId, user.getUserId())
                .set(WfTask::getRemark, remark)
                .set(WfTask::getActedAt, LocalDateTime.now()));
        if (claimed != 1) {
            throw new BusinessException("该审批节点已处理");
        }
        current.setStatus(nextStatus);
        if (!approved) {
            cancelOpenAfter(bizType, bizId, current.getNodeSeq());
            callback(bizType).onRejected(bizId, remark);
            return;
        }

        WfTask next = wfTaskMapper.selectOne(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getBizType, bizType)
                .eq(WfTask::getBizId, bizId)
                .eq(WfTask::getNodeSeq, current.getNodeSeq() + 1)
                .last("LIMIT 1"));
        if (next != null && Objects.equals(next.getStatus(), WfTaskStatus.PENDING)) {
            // 等待人事节点
            return;
        }
        // 无下一待审节点则终审完成
        WorkflowCallback cb = callback(bizType);
        if (cb.needsEffectStep()) {
            // 业务在 onFinalApproved 中自行置为已通过待生效
            cb.onFinalApproved(bizId, remark);
        } else {
            cb.onFinalApproved(bizId, remark);
        }
    }

    private WfTask findActionableTask(String bizType, Long bizId, LoginUser user) {
        List<WfTask> pending = wfTaskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getBizType, bizType)
                .eq(WfTask::getBizId, bizId)
                .eq(WfTask::getStatus, WfTaskStatus.PENDING)
                .orderByAsc(WfTask::getNodeSeq));
        if (pending.isEmpty()) {
            return null;
        }
        // 仅最低序号的待审节点可操作
        WfTask current = pending.get(0);
        if (SecurityUtil.isSuperAdmin()) {
            return current;
        }
        if ("MANAGER".equals(current.getNodeCode())) {
            if (user.getEmployeeId() != null && Objects.equals(user.getEmployeeId(), current.getAssigneeEmpId())) {
                return current;
            }
            throw new BusinessException("仅直属上级可审批该节点");
        }
        // 人事节点：超管/人事管理员始终可批；否则严格匹配 assignee_role
        if (SecurityUtil.isHrStaff()) {
            String need = current.getAssigneeRole();
            if (SecurityUtil.hasRole("HR_ADMIN")
                    || !StringUtils.hasText(need)
                    || SecurityUtil.hasRole(need)) {
                return current;
            }
            throw new BusinessException("当前节点需角色: " + need);
        }
        throw new BusinessException("无权审批该节点");
    }

    @Override
    @Transactional
    public void cancelFlow(String bizType, Long bizId) {
        cancelOpenTasks(bizType, bizId);
    }

    private void cancelOpenTasks(String bizType, Long bizId) {
        List<WfTask> list = wfTaskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getBizType, bizType)
                .eq(WfTask::getBizId, bizId)
                .eq(WfTask::getStatus, WfTaskStatus.PENDING));
        for (WfTask t : list) {
            t.setStatus(WfTaskStatus.CANCELLED);
            t.setActedAt(LocalDateTime.now());
            wfTaskMapper.updateById(t);
        }
    }

    private void cancelOpenAfter(String bizType, Long bizId, int afterSeq) {
        List<WfTask> list = wfTaskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getBizType, bizType)
                .eq(WfTask::getBizId, bizId)
                .gt(WfTask::getNodeSeq, afterSeq)
                .eq(WfTask::getStatus, WfTaskStatus.PENDING));
        for (WfTask t : list) {
            t.setStatus(WfTaskStatus.CANCELLED);
            t.setActedAt(LocalDateTime.now());
            wfTaskMapper.updateById(t);
        }
    }

    @Override
    public PageResult<WfTodoVO> pageTodos(String scope, String bizType, PageQuery page) {
        LoginUser user = SecurityUtil.getLoginUser();
        LambdaQueryWrapper<WfTask> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(bizType)) {
            qw.eq(WfTask::getBizType, bizType);
        }
        String sc = scope == null ? "pending" : scope;
        if ("pending".equalsIgnoreCase(sc) || "todo".equalsIgnoreCase(sc)) {
            qw.eq(WfTask::getStatus, WfTaskStatus.PENDING);
            applyAssigneeFilter(qw, user);
            // 仅展示各业务最低序号可操作节点——近似条件：待审且
            // （经理节点或经理已审完）
            qw.and(w -> w.eq(WfTask::getNodeSeq, 1)
                    .or(x -> x.eq(WfTask::getNodeSeq, 2)
                            .apply("NOT EXISTS (SELECT 1 FROM wf_task t2 WHERE t2.biz_type=wf_task.biz_type AND t2.biz_id=wf_task.biz_id AND t2.node_seq=1 AND t2.status=0)")));
        } else if ("done".equalsIgnoreCase(sc)) {
            qw.in(WfTask::getStatus, WfTaskStatus.APPROVED, WfTaskStatus.REJECTED);
            if (!SecurityUtil.isSuperAdmin()) {
                if (user.getEmployeeId() != null) {
                    qw.eq(WfTask::getActionEmpId, user.getEmployeeId());
                } else {
                    qw.eq(WfTask::getActionUserId, user.getUserId());
                }
            }
        } else if ("mine".equalsIgnoreCase(sc)) {
            Long empId = user.getEmployeeId();
            if (empId == null) {
                qw.apply("1=0");
            } else {
                qw.eq(WfTask::getApplicantEmpId, empId);
            }
        }
        qw.orderByDesc(WfTask::getCreatedAt, WfTask::getId);
        IPage<WfTask> iPage = wfTaskMapper.selectPage(new Page<>(page.getPageNum(), page.getPageSize()), qw);
        Map<String, String> titleMap = titleMap();
        Map<String, String> linkMap = linkMap();
        List<WfTodoVO> vos = iPage.getRecords().stream().map(t -> {
            WfTodoVO vo = new WfTodoVO();
            vo.setTaskId(t.getId());
            vo.setBizType(t.getBizType());
            vo.setBizId(t.getBizId());
            vo.setNodeSeq(t.getNodeSeq());
            vo.setNodeCode(t.getNodeCode());
            vo.setStatus(t.getStatus());
            vo.setTitle(titleMap.getOrDefault(t.getBizType(), t.getBizType()) + " #" + t.getBizId());
            vo.setLink(linkMap.getOrDefault(t.getBizType(), "/hr/todo"));
            vo.setCreatedAt(t.getCreatedAt());
            vo.setActedAt(t.getActedAt());
            vo.setRemark(t.getRemark());
            return vo;
        }).toList();
        PageResult<WfTodoVO> result = new PageResult<>();
        result.setRecords(vos);
        result.setTotal(iPage.getTotal());
        result.setPageNum(iPage.getCurrent());
        result.setPageSize(iPage.getSize());
        result.setPages(iPage.getPages());
        return result;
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
                ? Map.of()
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
        Set<Long> empIds = new java.util.HashSet<>();
        for (WfTask task : tasks) {
            if (task.getAssigneeEmpId() != null) empIds.add(task.getAssigneeEmpId());
            if (task.getActionEmpId() != null) empIds.add(task.getActionEmpId());
            if (task.getApplicantEmpId() != null) empIds.add(task.getApplicantEmpId());
        }
        Map<Long, String> names = empIds.isEmpty()
                ? Map.of()
                : employeeMapper.selectBatchIds(empIds).stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));

        Integer currentSeq = null;
        WfTask actionable = null;
        for (WfTask task : tasks) {
            if (Objects.equals(task.getStatus(), WfTaskStatus.PENDING)) {
                currentSeq = task.getNodeSeq();
                actionable = task;
                break;
            }
        }

        LoginUser user = SecurityUtil.getLoginUser();
        WfFlowDetailVO detail = new WfFlowDetailVO();
        detail.setBizType(bizType);
        detail.setBizId(bizId);
        detail.setTitle(titleMap().getOrDefault(bizType, bizType) + " #" + bizId);
        detail.setApplicantEmpId(tasks.get(0).getApplicantEmpId());
        detail.setApplicantName(names.get(tasks.get(0).getApplicantEmpId()));
        detail.setCreatedAt(tasks.get(0).getCreatedAt());
        fillBizContent(detail);
        detail.setCurrentNodeSeq(currentSeq);
        detail.setActionableByMe(actionable != null && canActOn(actionable, user));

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
            node.setRemark(task.getRemark());
            node.setActedAt(task.getActedAt());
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
        if ("MANAGER".equals(current.getNodeCode())) {
            vo.setNodeLabel("直属上级");
            String name = current.getAssigneeEmpId() == null ? null : names.get(current.getAssigneeEmpId());
            vo.setAssigneeHint(StringUtils.hasText(name) ? "待 " + name + " 审批" : "待直属上级审批");
        } else {
            vo.setNodeLabel("人事审批");
            vo.setAssigneeHint("待" + hrRoleLabel(current.getAssigneeRole()) + "审批");
        }
        vo.setActionableByMe(canActOn(current, user));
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

    private boolean canActOn(WfTask current, LoginUser user) {
        if (user == null) {
            return false;
        }
        if (SecurityUtil.isSuperAdmin()) {
            return true;
        }
        if ("MANAGER".equals(current.getNodeCode())) {
            return user.getEmployeeId() != null
                    && Objects.equals(user.getEmployeeId(), current.getAssigneeEmpId());
        }
        if (!SecurityUtil.isHrStaff()) {
            return false;
        }
        String need = current.getAssigneeRole();
        return SecurityUtil.hasRole("HR_ADMIN")
                || !StringUtils.hasText(need)
                || SecurityUtil.hasRole(need);
    }

    private void applyAssigneeFilter(LambdaQueryWrapper<WfTask> qw, LoginUser user) {
        if (SecurityUtil.isSuperAdmin() || SecurityUtil.hasRole("HR_ADMIN")) {
            return;
        }
        Long empId = user.getEmployeeId();
        List<String> roles = SecurityUtil.getRoles();
        qw.and(w -> {
            boolean any = false;
            if (empId != null) {
                w.eq(WfTask::getAssigneeEmpId, empId);
                any = true;
            }
            if (roles != null && !roles.isEmpty()) {
                if (any) {
                    w.or().in(WfTask::getAssigneeRole, roles);
                } else {
                    w.in(WfTask::getAssigneeRole, roles);
                }
                any = true;
            }
            if (!any) {
                w.apply("1=0");
            }
        });
    }

    private void fillBizContent(WfFlowDetailVO detail) {
        String type = detail.getBizType();
        Long id = detail.getBizId();
        if (type == null || id == null) {
            return;
        }
        switch (type) {
            case "LEAVE" -> {
                LeaveRequest row = leaveRequestMapper.selectById(id);
                if (row == null) {
                    return;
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
                    return;
                }
                detail.setSummary(row.getWorkDate() + " "
                        + (row.getStartTime() == null ? "" : row.getStartTime().toString())
                        + " 至 "
                        + (row.getEndTime() == null ? "" : row.getEndTime().toString())
                        + (row.getHours() == null ? "" : "，" + row.getHours().stripTrailingZeros().toPlainString() + " 小时"));
                detail.setReason(row.getReason());
            }
            case "MAKEUP" -> {
                AttendanceAppeal row = attendanceAppealMapper.selectById(id);
                if (row == null) {
                    return;
                }
                detail.setSummary("补卡日期 " + row.getAttendDate());
                detail.setReason(row.getReason());
            }
            case "FIELD" -> {
                FieldWorkRequest row = fieldWorkRequestMapper.selectById(id);
                if (row == null) {
                    return;
                }
                detail.setSummary(row.getWorkDate() + (StringUtils.hasText(row.getLocation()) ? "，" + row.getLocation() : ""));
                detail.setReason(row.getReason());
            }
            case "PERSONNEL" -> {
                PersonnelChange row = personnelChangeMapper.selectById(id);
                if (row == null) {
                    return;
                }
                detail.setSummary(personnelTypeLabel(row.getChangeType())
                        + (row.getEffectiveDate() == null ? "" : "，生效日 " + row.getEffectiveDate()));
                detail.setReason(row.getReason());
            }
            case "CONTRACT_RENEW" -> {
                ContractRenew row = contractRenewMapper.selectById(id);
                if (row == null) {
                    return;
                }
                detail.setSummary("续签至 " + row.getNewEndDate()
                        + (row.getEffectiveDate() == null ? "" : "，生效日 " + row.getEffectiveDate()));
                detail.setReason(row.getRemark());
            }
            case "RETIRE" -> {
                RetireRecord row = retireRecordMapper.selectById(id);
                if (row == null) {
                    return;
                }
                detail.setSummary(row.getRetireDate() == null ? "" : "退休日期 " + row.getRetireDate());
                detail.setReason(row.getReason());
            }
            default -> {
            }
        }
    }

    private static String formatRange(LocalDateTime start, LocalDateTime end) {
        String left = start == null ? "-" : start.format(FLOW_TIME);
        String right = end == null ? "-" : end.format(FLOW_TIME);
        return left + " 至 " + right;
    }

    private static String personnelTypeLabel(Integer type) {
        if (type == null) {
            return "人事异动";
        }
        return switch (type) {
            case 1 -> "调岗";
            case 2 -> "调薪";
            case 3 -> "离职";
            case 4 -> "入职完善";
            default -> "人事异动";
        };
    }

    private Map<String, String> titleMap() {
        Map<String, String> m = new HashMap<>();
        m.put("LEAVE", "请假审批");
        m.put("OVERTIME", "加班审批");
        m.put("MAKEUP", "补卡审批");
        m.put("FIELD", "外勤审批");
        m.put("PERSONNEL", "人事异动审批");
        m.put("CONTRACT_RENEW", "合同续签审批");
        m.put("RETIRE", "退休办理审批");
        return m;
    }

    private Map<String, String> linkMap() {
        Map<String, String> m = new HashMap<>();
        m.put("LEAVE", "/hr/leave");
        m.put("OVERTIME", "/hr/attendance");
        m.put("MAKEUP", "/hr/attendance");
        m.put("FIELD", "/hr/attendance");
        m.put("PERSONNEL", "/hr/personnel");
        m.put("CONTRACT_RENEW", "/hr/contract");
        m.put("RETIRE", "/hr/retire");
        return m;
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
