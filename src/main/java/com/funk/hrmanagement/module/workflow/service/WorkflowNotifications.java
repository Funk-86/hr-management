package com.funk.hrmanagement.module.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.auth.service.UserSettingService;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.notification.service.NotificationService;
import com.funk.hrmanagement.module.personnel.entity.PersonnelChange;
import com.funk.hrmanagement.module.personnel.mapper.PersonnelChangeMapper;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowNotifications {
    private final WfTaskMapper tasks;
    private final EmployeeMapper employees;
    private final PersonnelChangeMapper changes;
    private final UserMapper users;
    private final UserSettingService preferences;
    private final NotificationService notifications;
    private final JdbcTemplate db;

    public enum Event {
        PENDING("待您审批"), REMINDER("审批超时提醒"), APPROVED("审批通过"), REJECTED("审批驳回"),
        CANCELLED("申请已撤销"), APPLIED("已生效"), FAILED("生效失败"), CC("申请抄送"), HANDOVER("审批已转交");
        final String label;
        Event(String label) { this.label = label; }
    }

    public static String link(WfTask task) {
        return "/hr/todo?bizType=" + task.getBizType() + "&bizId=" + task.getBizId();
    }

    public static String businessName(String type, Integer changeType) {
        return switch (type) {
            case "LEAVE" -> "请假";
            case "OVERTIME" -> "加班";
            case "MAKEUP" -> "补卡";
            case "FIELD" -> "外勤";
            case "PERSONNEL" -> switch (changeType == null ? 0 : changeType) {
                case 1 -> "调岗";
                case 2 -> "调薪";
                case 3 -> "离职";
                case 4 -> "入职完善";
                default -> "人事异动";
            };
            case "RETIRE" -> "退休办理";
            case "CONTRACT_RENEW" -> "合同续签";
            default -> "业务申请";
        };
    }

    public List<Long> assignees(WfTask task) {
        if ("MANAGER".equals(task.getNodeCode())) {
            return task.getAssigneeEmpId() == null ? List.of() : tasks.recipients(task, task.getAssigneeEmpId(), null);
        }
        if (task.getAssigneeRole() == null) return List.of();
        List<Long> ids = tasks.recipients(task, null, task.getAssigneeRole());
        if (ids.isEmpty()) ids = tasks.recipients(task, null, "HR_ADMIN");
        if (ids.isEmpty()) ids = tasks.recipients(task, null, "SUPER_ADMIN");
        return ids;
    }

    public void alert(WfTask task, Event event) {
        List<Long> ids = assignees(task);
        if (ids.isEmpty()) log.warn("审批任务 {} 无可用接收人，需管理员检查组织与账号", task.getId());
        send(task, event, ids);
    }

    public void copySubject(WfTask task) {
        if (!Objects.equals(task.getSubjectEmpId(), task.getApplicantEmpId())) {
            send(task, Event.CC, employeeAccounts(task.getSubjectEmpId()));
        }
    }

    public void result(WfTask task, Event event) {
        Set<Long> ids = new LinkedHashSet<>();
        if (task.getApplicantUserId() != null) ids.add(task.getApplicantUserId());
        else ids.addAll(employeeAccounts(task.getApplicantEmpId()));
        ids.addAll(employeeAccounts(task.getSubjectEmpId()));
        send(task, event, ids);
    }

    private List<Long> employeeAccounts(Long employeeId) {
        if (employeeId == null) return List.of();
        return users.selectList(new LambdaQueryWrapper<User>().select(User::getId)
                        .eq(User::getEmployeeId, employeeId).eq(User::getStatus, 1))
                .stream().map(User::getId).toList();
    }

    /** 同一节点被领取、撤销或交接后，停止投递旧提醒，并同步所有候选处理人的未读数。 */
    public void close(WfTask task) {
        db.update("""
                UPDATE wf_delivery SET mail_state='OBSOLETE'
                WHERE task_id=? AND event_code IN ('PENDING','REMINDER') AND mail_state IN ('QUEUED','RETRY')
                """, task.getId());
        notifications.resolveWorkflow(task.getId());
    }

    private void send(WfTask task, Event event, Collection<Long> recipients) {
        if (recipients.isEmpty()) return;
        Employee employee = task.getSubjectEmpId() == null ? null : employees.selectById(task.getSubjectEmpId());
        PersonnelChange change = "PERSONNEL".equals(task.getBizType()) ? changes.selectById(task.getBizId()) : null;
        String business = businessName(task.getBizType(), change == null ? null : change.getChangeType());
        String title = "【" + event.label + "】" + business + "申请 #" + task.getBizId();
        String person = employee == null ? "员工" : employee.getName();
        String content = switch (event) {
            case PENDING -> person + "的" + business + "申请已进入您的审批环节，请及时处理。";
            case REMINDER -> person + "的" + business + "申请已超过处理时限，请尽快处理。";
            case CANCELLED -> person + "的" + business + "申请已撤销，无需继续处理。";
            case APPROVED -> person + "的" + business + "申请已通过终审，请登录查看审批意见和生效安排。";
            case REJECTED -> person + "的" + business + "申请已驳回，请登录查看原因。";
            case APPLIED -> person + "的" + business + "申请已生效，相关记录已更新。";
            case FAILED -> person + "的" + business + "申请未能按计划生效，请核对业务信息后重试。";
            case CC -> "已为您提交" + business + "申请，您可以查看办理进度。";
            case HANDOVER -> "原由您负责的" + business + "审批已转交，无需继续处理。";
        };
        String kind = "WF_" + event.name();
        String link = event == Event.HANDOVER ? "/hr/todo" : link(task);
        for (Long userId : recipients) {
            if (!preferences.allowsNotification(userId, kind)) continue;
            try {
                db.update("""
                        INSERT INTO wf_delivery(task_id, route_version, event_code, user_id, title, content, link)
                        VALUES(?,?,?,?,?,?,?)
                        """, task.getId(), task.getRouteVersion(), event.name(), userId, title, content, link);
            } catch (DuplicateKeyException duplicate) {
                continue;
            }
            notifications.sendToUsers(List.of(userId), title, content, kind, task.getId(), link);
        }
    }
}
