package org.example.hrmanagement.module.workflow.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.hrmanagement.common.dto.PageQuery;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.common.result.PageResult;
import org.example.hrmanagement.common.security.LoginUser;
import org.example.hrmanagement.common.util.SecurityUtil;
import org.example.hrmanagement.module.auth.entity.Role;
import org.example.hrmanagement.module.auth.entity.User;
import org.example.hrmanagement.module.auth.entity.UserRole;
import org.example.hrmanagement.module.auth.mapper.RoleMapper;
import org.example.hrmanagement.module.auth.mapper.UserMapper;
import org.example.hrmanagement.module.auth.mapper.UserRoleMapper;
import org.example.hrmanagement.module.employee.entity.Employee;
import org.example.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.example.hrmanagement.module.workflow.constant.WfTaskStatus;
import org.example.hrmanagement.module.workflow.entity.WfTask;
import org.example.hrmanagement.module.workflow.mapper.WfTaskMapper;
import org.example.hrmanagement.module.workflow.service.ManagerResolver;
import org.example.hrmanagement.module.workflow.service.WorkflowCallback;
import org.example.hrmanagement.module.workflow.service.WorkflowService;
import org.example.hrmanagement.module.workflow.vo.WfTodoVO;
import org.example.hrmanagement.module.contract.service.ContractService;
import org.example.hrmanagement.module.personnel.service.PersonnelWorkflowSupport;
import org.example.hrmanagement.module.retire.service.RetireService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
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
            insertTask(bizType, bizId, 1, "MANAGER", managerId, null, WfTaskStatus.PENDING);
            insertTask(bizType, bizId, 2, "HR", null, hrRole, WfTaskStatus.PENDING);
            // HR node waits until L1 done — keep status PENDING but only L1 is actionable
        } else {
            insertTask(bizType, bizId, 1, "MANAGER", null, null, WfTaskStatus.SKIPPED);
            insertTask(bizType, bizId, 2, "HR", null, hrRole, WfTaskStatus.PENDING);
        }
    }

    private void insertTask(String bizType, Long bizId, int seq, String code,
                            Long assigneeEmpId, String assigneeRole, int status) {
        WfTask t = new WfTask();
        t.setBizType(bizType);
        t.setBizId(bizId);
        t.setNodeSeq(seq);
        t.setNodeCode(code);
        t.setAssigneeEmpId(assigneeEmpId);
        t.setAssigneeRole(assigneeRole);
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
        current.setActionEmpId(empId);
        current.setActionUserId(user.getUserId());
        current.setRemark(remark);
        current.setActedAt(LocalDateTime.now());
        if (!approved) {
            current.setStatus(WfTaskStatus.REJECTED);
            wfTaskMapper.updateById(current);
            cancelOpenAfter(bizType, bizId, current.getNodeSeq());
            callback(bizType).onRejected(bizId, remark);
            return;
        }
        current.setStatus(WfTaskStatus.APPROVED);
        wfTaskMapper.updateById(current);

        WfTask next = wfTaskMapper.selectOne(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getBizType, bizType)
                .eq(WfTask::getBizId, bizId)
                .eq(WfTask::getNodeSeq, current.getNodeSeq() + 1)
                .last("LIMIT 1"));
        if (next != null && Objects.equals(next.getStatus(), WfTaskStatus.PENDING)) {
            // wait for HR node
            return;
        }
        // no next pending -> final
        WorkflowCallback cb = callback(bizType);
        if (cb.needsEffectStep()) {
            // business sets status=approved-waiting-effect itself in onFinalApproved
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
        // only lowest seq pending is actionable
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
        // HR node
        if (SecurityUtil.isHrStaff()) {
            String need = current.getAssigneeRole();
            if (!StringUtils.hasText(need) || SecurityUtil.hasRole(need) || SecurityUtil.hasRole("HR_ADMIN")) {
                return current;
            }
            // allow any HR staff for demo flexibility
            return current;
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
        if ("pending".equalsIgnoreCase(sc)) {
            qw.eq(WfTask::getStatus, WfTaskStatus.PENDING);
            applyAssigneeFilter(qw, user);
            // only show actionable lowest seq per biz — approximate: pending and
            // (manager node OR manager already done)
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
            // initiated — require joining business; simplified: all tasks where applicant is me via remark skip
            // For mine we list tasks node1 created for biz where employee is applicant — use employee filter via biz later
            qw.eq(WfTask::getNodeSeq, 1);
        }
        qw.orderByDesc(WfTask::getCreatedAt);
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

    private void applyAssigneeFilter(LambdaQueryWrapper<WfTask> qw, LoginUser user) {
        if (SecurityUtil.isSuperAdmin()) {
            return;
        }
        Long empId = user.getEmployeeId();
        List<String> roles = SecurityUtil.getRoles();
        qw.and(w -> {
            if (empId != null) {
                w.eq(WfTask::getAssigneeEmpId, empId);
            }
            if (roles != null && !roles.isEmpty()) {
                if (empId != null) {
                    w.or().in(WfTask::getAssigneeRole, roles);
                } else {
                    w.in(WfTask::getAssigneeRole, roles);
                }
            }
            if (SecurityUtil.isHrStaff()) {
                w.or().eq(WfTask::getNodeCode, "HR");
            }
        });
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
    @Transactional
    public int runAutoEffects() {
        int n = 0;
        try {
            n += personnelWorkflowSupport.autoEffectDue();
        } catch (Exception e) {
            log.error("personnel auto effect failed", e);
        }
        try {
            n += contractService.autoEffectRenewDue();
        } catch (Exception e) {
            log.error("contract renew auto effect failed", e);
        }
        try {
            n += retireService.autoEffectDue();
        } catch (Exception e) {
            log.error("retire auto effect failed", e);
        }
        return n;
    }
}
