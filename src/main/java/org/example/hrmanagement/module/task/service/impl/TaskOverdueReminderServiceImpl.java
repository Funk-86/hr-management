package org.example.hrmanagement.module.task.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.hrmanagement.module.auth.entity.Role;
import org.example.hrmanagement.module.auth.entity.User;
import org.example.hrmanagement.module.auth.entity.UserRole;
import org.example.hrmanagement.module.auth.mapper.RoleMapper;
import org.example.hrmanagement.module.auth.mapper.UserMapper;
import org.example.hrmanagement.module.auth.mapper.UserRoleMapper;
import org.example.hrmanagement.module.employee.entity.Employee;
import org.example.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.example.hrmanagement.module.notification.constant.NotificationBizType;
import org.example.hrmanagement.module.notification.entity.Notification;
import org.example.hrmanagement.module.notification.mapper.NotificationMapper;
import org.example.hrmanagement.module.notification.service.NotificationService;
import org.example.hrmanagement.module.task.entity.Task;
import org.example.hrmanagement.module.task.entity.TaskAssignee;
import org.example.hrmanagement.module.task.mapper.TaskAssigneeMapper;
import org.example.hrmanagement.module.task.mapper.TaskMapper;
import org.example.hrmanagement.module.task.service.TaskOverdueReminderService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaskOverdueReminderServiceImpl implements TaskOverdueReminderService {

    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int BATCH_LIMIT = 200;
    /** 到期前多久提醒 */
    private static final int PRE_DUE_HOURS = 24;
    /** 逾期几天后升级主管 */
    private static final int ESCALATE_AFTER_DAYS = 3;
    /** 逾期几天后停止每日催执行人 */
    private static final int STOP_ASSIGNEE_NAG_DAYS = 7;

    private final TaskMapper taskMapper;
    private final TaskAssigneeMapper taskAssigneeMapper;
    private final EmployeeMapper employeeMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final NotificationMapper notificationMapper;
    private final NotificationService notificationService;

    @Override
    public int runReminder() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = LocalDateTime.of(today, LocalTime.MIN);
        LocalDateTime weekStart = LocalDateTime.of(
                today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), LocalTime.MIN);

        int sent = 0;
        sent += remindDueSoon(now, dayStart);
        sent += remindOverdue(now, today, dayStart, weekStart);

        log.info("[任务逾期提醒] 本轮新发送 {} 条通知", sent);
        return sent;
    }

    private int remindDueSoon(LocalDateTime now, LocalDateTime dayStart) {
        LocalDateTime soonEnd = now.plusHours(PRE_DUE_HOURS);
        List<Task> tasks = taskMapper.selectList(
                new LambdaQueryWrapper<Task>()
                        .in(Task::getStatus, List.of(0, 1))
                        .isNotNull(Task::getDueTime)
                        .gt(Task::getDueTime, now)
                        .le(Task::getDueTime, soonEnd)
                        .orderByAsc(Task::getDueTime)
                        .last("LIMIT " + BATCH_LIMIT));
        int sent = 0;
        for (Task task : tasks) {
            List<TaskAssignee> unfinished = listUnfinished(task.getId());
            if (unfinished.isEmpty()) {
                continue;
            }
            String dueText = DT.format(task.getDueTime());
            String title = "任务即将到期：" + titleOf(task);
            String content = String.format(
                    "任务「%s」将于 %s 截止，请尽快完成，避免逾期。",
                    titleOf(task), dueText);
            String link = linkOf(task);
            for (TaskAssignee a : unfinished) {
                sent += sendToEmployeeOnce(
                        a.getEmployeeId(), title, content,
                        NotificationBizType.TASK_DUE_SOON, task.getId(), link, dayStart);
            }
        }
        return sent;
    }

    private int remindOverdue(LocalDateTime now, LocalDate today,
                              LocalDateTime dayStart, LocalDateTime weekStart) {
        List<Task> overdueTasks = taskMapper.selectList(
                new LambdaQueryWrapper<Task>()
                        .in(Task::getStatus, List.of(0, 1))
                        .isNotNull(Task::getDueTime)
                        .lt(Task::getDueTime, now)
                        .orderByAsc(Task::getDueTime)
                        .last("LIMIT " + BATCH_LIMIT));
        if (overdueTasks.isEmpty()) {
            return 0;
        }

        int sent = 0;
        for (Task task : overdueTasks) {
            long overdueDays = ChronoUnit.DAYS.between(task.getDueTime().toLocalDate(), today);
            if (overdueDays < 0) {
                overdueDays = 0;
            }
            List<TaskAssignee> unfinished = listUnfinished(task.getId());
            String dueText = DT.format(task.getDueTime());
            String link = linkOf(task);

            // 1-7 天：每日催执行人；创建人每天也收
            if (overdueDays < STOP_ASSIGNEE_NAG_DAYS) {
                String title = "任务逾期催办：" + titleOf(task);
                String content = String.format(
                        "任务「%s」已逾期 %d 天（截止 %s）。请尽快完成；若无法完成请联系主管改派或申请关闭。",
                        titleOf(task), overdueDays, dueText);
                Set<Long> empIds = new HashSet<>();
                for (TaskAssignee a : unfinished) {
                    if (a.getEmployeeId() != null) {
                        empIds.add(a.getEmployeeId());
                    }
                }
                if (task.getCreatorId() != null) {
                    empIds.add(task.getCreatorId());
                }
                for (Long empId : empIds) {
                    sent += sendToEmployeeOnce(
                            empId, title, content,
                            NotificationBizType.TASK_OVERDUE, task.getId(), link, dayStart);
                }
            } else {
                // 7 天后：每周提醒创建人处理关单/改派，不再每日催执行人
                String title = "长期逾期待处理：" + titleOf(task);
                String content = String.format(
                        "任务「%s」已逾期 %d 天（截止 %s）。请改派、收回或按未完成关闭；逾期满 14 天系统将自动未完成关闭。",
                        titleOf(task), overdueDays, dueText);
                if (task.getCreatorId() != null) {
                    sent += sendToEmployeeOnce(
                            task.getCreatorId(), title, content,
                            NotificationBizType.TASK_OVERDUE, task.getId(), link, weekStart);
                }
            }

            // 满 3 天：升级部门经理（每日一次）
            if (overdueDays >= ESCALATE_AFTER_DAYS) {
                String title = "任务逾期升级：" + titleOf(task);
                String content = String.format(
                        "下属任务「%s」已逾期 %d 天（截止 %s）。请跟进催办、改派或未完成关闭。",
                        titleOf(task), overdueDays, dueText);
                for (Long managerEmpId : listDeptManagerEmployeeIds(resolveTaskDeptId(task, unfinished))) {
                    // 经理若也是执行人/创建人，升级类型仍单独发，便于区分
                    sent += sendToEmployeeOnce(
                            managerEmpId, title, content,
                            NotificationBizType.TASK_OVERDUE_ESCALATE, task.getId(), link,
                            overdueDays >= STOP_ASSIGNEE_NAG_DAYS ? weekStart : dayStart);
                }
            }
        }
        return sent;
    }

    private List<TaskAssignee> listUnfinished(Long taskId) {
        return taskAssigneeMapper.selectList(
                new LambdaQueryWrapper<TaskAssignee>()
                        .eq(TaskAssignee::getTaskId, taskId)
                        .in(TaskAssignee::getStatus, List.of(0, 1)));
    }

    private Long resolveTaskDeptId(Task task, List<TaskAssignee> unfinished) {
        if (task.getDeptId() != null) {
            return task.getDeptId();
        }
        if (task.getCreatorId() != null) {
            Employee creator = employeeMapper.selectById(task.getCreatorId());
            if (creator != null && creator.getDeptId() != null) {
                return creator.getDeptId();
            }
        }
        for (TaskAssignee a : unfinished) {
            if (a.getEmployeeId() == null) {
                continue;
            }
            Employee emp = employeeMapper.selectById(a.getEmployeeId());
            if (emp != null && emp.getDeptId() != null) {
                return emp.getDeptId();
            }
        }
        return null;
    }

    private Set<Long> listDeptManagerEmployeeIds(Long deptId) {
        if (deptId == null) {
            return Set.of();
        }
        Role role = roleMapper.selectOne(
                new LambdaQueryWrapper<Role>()
                        .eq(Role::getRoleCode, "DEPT_MANAGER")
                        .eq(Role::getStatus, 1)
                        .last("LIMIT 1"));
        if (role == null) {
            return Set.of();
        }
        List<UserRole> urs = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRole>().eq(UserRole::getRoleId, role.getId()));
        if (urs.isEmpty()) {
            return Set.of();
        }
        Set<Long> userIds = urs.stream().map(UserRole::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Set.of();
        }
        List<User> users = userMapper.selectList(
                new LambdaQueryWrapper<User>()
                        .in(User::getId, userIds)
                        .eq(User::getStatus, 1)
                        .isNotNull(User::getEmployeeId));
        if (users.isEmpty()) {
            return Set.of();
        }
        Set<Long> empIds = users.stream().map(User::getEmployeeId).collect(Collectors.toSet());
        return employeeMapper.selectList(
                        new LambdaQueryWrapper<Employee>()
                                .in(Employee::getId, empIds)
                                .eq(Employee::getDeptId, deptId)
                                .ne(Employee::getStatus, 3))
                .stream()
                .map(Employee::getId)
                .collect(Collectors.toSet());
    }

    private int sendToEmployeeOnce(Long employeeId, String title, String content,
                                   String bizType, Long taskId, String link,
                                   LocalDateTime since) {
        if (employeeId == null) {
            return 0;
        }
        Long userId = resolveUserId(employeeId);
        if (userId == null || alreadyNotifiedSince(userId, taskId, bizType, since)) {
            return 0;
        }
        notificationService.sendToUsers(List.of(userId), title, content, bizType, taskId, link);
        return 1;
    }

    private Long resolveUserId(Long employeeId) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>()
                        .eq(User::getEmployeeId, employeeId)
                        .eq(User::getStatus, 1)
                        .last("LIMIT 1"));
        return user == null ? null : user.getId();
    }

    private boolean alreadyNotifiedSince(Long userId, Long taskId, String bizType, LocalDateTime since) {
        Long count = notificationMapper.selectCount(
                new LambdaQueryWrapper<Notification>()
                        .eq(Notification::getUserId, userId)
                        .eq(Notification::getBizType, bizType)
                        .eq(Notification::getBizId, taskId)
                        .ge(Notification::getCreatedAt, since));
        return count != null && count > 0;
    }

    private static String titleOf(Task task) {
        return StringUtils.hasText(task.getTitle()) ? task.getTitle() : "未命名任务";
    }

    private static String linkOf(Task task) {
        return NotificationBizType.DEFAULT_TASK_LINK + "?taskId=" + task.getId();
    }
}
