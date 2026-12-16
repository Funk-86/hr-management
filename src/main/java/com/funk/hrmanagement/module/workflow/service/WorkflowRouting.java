package com.funk.hrmanagement.module.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.workflow.constant.WfTaskStatus;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.funk.hrmanagement.module.workflow.service.WorkflowNotifications.Event;

@Service
@RequiredArgsConstructor
public class WorkflowRouting {
    private final WfTaskMapper tasks;
    private final ManagerResolver managers;
    private final EmployeeMapper employees;
    private final DepartmentMapper departments;
    private final WorkflowNotifications notifications;
    @Value("${hr.workflow.reminder-hours:24}")
    private int reminderHours;
    private volatile long reminderCursor;
    @Value("${hr.workflow.sync-on-startup:true}")
    private boolean syncOnStartup;

    /** 启动时校正旧待办，首次升级的历史任务不批量补发邮件。 */
    @Transactional
    @EventListener(ApplicationReadyEvent.class)
    public void initialize() {
        if (syncOnStartup) reconcile(true);
    }

    @Transactional
    public void employeeChanged(Employee employee) {
        // 调岗、卸任、离退后，原部门不再挂靠这名员工。
        departments.update(null, new LambdaUpdateWrapper<Department>()
                .eq(Department::getLeaderId, employee.getId())
                .ne(managers.eligible(employee.getId(), employee.getDeptId()), Department::getId, employee.getDeptId())
                .set(Department::getLeaderId, null));
        reconcile();
    }

    /** 两个节点均保留，只有 activated_at 非空的待审节点能够被操作。 */
    public void activate(WfTask next) {
        LocalDateTime now = LocalDateTime.now();
        int changed = tasks.update(null, new LambdaUpdateWrapper<WfTask>()
                .eq(WfTask::getId, next.getId()).eq(WfTask::getStatus, WfTaskStatus.PENDING)
                .isNull(WfTask::getActivatedAt).set(WfTask::getActivatedAt, now)
                .set(WfTask::getPreviousUserId, next.getPreviousUserId())
                .set(WfTask::getPreviousEmpId, next.getPreviousEmpId())
                .set(WfTask::getRouteVersion, 1));
        if (changed != 1) throw new BusinessException("审批进度已变化，请刷新");
        next.setRouteVersion(1);
        next.setActivatedAt(now);
        notifications.alert(next, Event.PENDING);
    }

    @Transactional
    @Scheduled(initialDelayString = "${hr.workflow.reconcile-delay-ms:30000}",
               fixedDelayString = "${hr.workflow.reconcile-ms:300000}")
    public int reconcile() {
        return reconcile(false);
    }

    private int reconcile(boolean startup) {
        List<WfTask> open = tasks.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getStatus, WfTaskStatus.PENDING).eq(WfTask::getNodeSeq, 1)
                .isNotNull(WfTask::getActivatedAt).orderByAsc(WfTask::getId));
        if (open.isEmpty()) return 0;
        Set<Long> ids = open.stream().map(WfTask::getSubjectEmpId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) return 0;
        Map<Long, Employee> subjects = employees.selectList(new LambdaQueryWrapper<Employee>()
                .select(Employee::getId, Employee::getDeptId).in(Employee::getId, ids))
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));
        ManagerResolver.Directory directory = managers.directory();
        int count = 0;
        for (WfTask current : open) {
            Employee subject = subjects.get(current.getSubjectEmpId());
            if (subject == null) continue;
            Employee manager = directory.manager(subject, current.getApplicantEmpId());
            Long next = manager == null ? null : manager.getId();
            if (Objects.equals(current.getAssigneeEmpId(), next) && next != null) continue;
            List<WfTask> flow = tasks.lockFlow(current.getBizType(), current.getBizId());
            if (flow.size() != 2) continue;
            WfTask first = flow.get(0);
            if (first.getStatus() != WfTaskStatus.PENDING
                    || !Objects.equals(first.getRouteVersion(), current.getRouteVersion())) continue;
            boolean legacy = startup && first.getRouteVersion() == 0;
            notifications.close(first);
            if (!legacy) notifications.alert(first, Event.HANDOVER);
            tasks.recordHandover(first.getId(), first.getAssigneeEmpId(), next);
            LocalDateTime now = LocalDateTime.now();
            int version = legacy ? 0 : first.getRouteVersion() + 1;
            tasks.update(null, new LambdaUpdateWrapper<WfTask>()
                    .eq(WfTask::getId, first.getId())
                    .set(WfTask::getAssigneeEmpId, next)
                    .set(WfTask::getActivatedAt, now)
                    .set(WfTask::getRouteVersion, version)
                    .set(next == null, WfTask::getStatus, WfTaskStatus.SKIPPED)
                    .set(next == null, WfTask::getActedAt, now)
                    .set(next == null, WfTask::getRemark, "组织调整后无有效上级，转人事终审"));
            if (next == null) {
                if (legacy) {
                    tasks.update(null, new LambdaUpdateWrapper<WfTask>().eq(WfTask::getId, flow.get(1).getId())
                            .eq(WfTask::getStatus, 0).set(WfTask::getActivatedAt, now));
                } else {
                    activate(flow.get(1));
                }
            } else {
                first.setAssigneeEmpId(next);
                first.setRouteVersion(version);
                if (!legacy) notifications.alert(first, Event.PENDING);
            }
            count++;
        }
        return count;
    }

    @Transactional
    @Scheduled(initialDelayString = "${hr.workflow.reminder-ms:900000}",
               fixedDelayString = "${hr.workflow.reminder-ms:900000}")
    public void remindOverdue() {
        if (reminderHours <= 0) return;
        // 升级前的历史数据不批量补发邮件。一个节点每次分派仅提醒一次。
        // 即使一整页候选人关闭了提醒，下一轮仍能检查后面的单据。
        List<WfTask> overdue = tasks.selectList(new LambdaQueryWrapper<WfTask>()
                .gt(WfTask::getId, reminderCursor)
                .eq(WfTask::getStatus, WfTaskStatus.PENDING).gt(WfTask::getRouteVersion, 0)
                .le(WfTask::getActivatedAt, LocalDateTime.now().minusHours(reminderHours))
                .apply("""
                    NOT EXISTS (SELECT 1 FROM wf_delivery d WHERE d.task_id=wf_task.id
                       AND d.route_version=wf_task.route_version AND d.event_code='REMINDER')
                    """).orderByAsc(WfTask::getId).last("LIMIT 200 FOR UPDATE SKIP LOCKED"));
        for (WfTask task : overdue) notifications.alert(task, Event.REMINDER);
        reminderCursor = overdue.size() < 200 ? 0L : overdue.get(overdue.size() - 1).getId();
    }
}
