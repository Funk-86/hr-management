package com.funk.hrmanagement.module.workflow.service;

import com.funk.hrmanagement.common.mail.MailService;
import com.funk.hrmanagement.module.auth.service.UserSettingService;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
@Slf4j
@RequiredArgsConstructor
public class WorkflowMailWorker {
    private final JdbcTemplate db;
    private final MailService mail;
    private final WfTaskMapper tasks;
    private final WorkflowNotifications notifications;
    private final UserSettingService preferences;
    @Value("${hr.workflow.mail-enabled:true}")
    private boolean enabled;

    private record Delivery(long task, long user, int version, String event, String title, String content,
                            String link, String name, String email, int attempts, LocalDateTime createdAt) {}

    @Scheduled(initialDelayString = "${hr.workflow.mail-delay-ms:10000}",
               fixedDelayString = "${hr.workflow.mail-delay-ms:10000}")
    public void drain() {
        if (!enabled) return;
        List<Long> ids = db.queryForList("""
                SELECT id FROM wf_delivery WHERE mail_state IN ('QUEUED','RETRY','SENDING') AND next_attempt<=NOW()
                ORDER BY next_attempt,id LIMIT 20
                """, Long.class);
        for (Long id : ids) {
            try {
                deliver(id);
            } catch (RuntimeException error) {
                log.warn("审批邮件队列 {} 处理异常 {}", id, error.getClass().getSimpleName());
            }
        }
    }

    // 领取后不持有数据库事务或行锁等待 SMTP，异常退出后租约到期可重新领取。
    private void deliver(Long id) {
        if (db.update("""
                UPDATE wf_delivery SET mail_state='SENDING',attempts=attempts+1,next_attempt=DATE_ADD(NOW(),INTERVAL 5 MINUTE)
                WHERE id=? AND mail_state IN ('QUEUED','RETRY','SENDING') AND next_attempt<=NOW()
                """, id) != 1) return;
        Delivery item = db.queryForObject("""
                SELECT d.*, e.name, e.email FROM wf_delivery d
                  LEFT JOIN sys_user u ON u.id=d.user_id AND u.status=1 AND u.deleted=0
                  LEFT JOIN hr_employee e ON e.id=u.employee_id AND e.deleted=0 AND e.status IN (1,2)
                WHERE d.id=?
                """, (rs, i) -> new Delivery(rs.getLong("task_id"), rs.getLong("user_id"),
                rs.getInt("route_version"), rs.getString("event_code"), rs.getString("title"),
                rs.getString("content"), rs.getString("link"), rs.getString("name"), rs.getString("email"),
                rs.getInt("attempts"), rs.getTimestamp("created_at").toLocalDateTime()), id);
        if (item == null) return;
        if (!StringUtils.hasText(item.email()) || item.email().endsWith(".invalid")
                || !preferences.allowsNotification(item.user(), "WF_" + item.event())) {
            finish(id, "SKIPPED");
            return;
        }
        WfTask task = tasks.selectById(item.task());
        boolean pending = "PENDING".equals(item.event()) || "REMINDER".equals(item.event());
        if (task == null || (pending && (task.getStatus() != 0 || task.getActivatedAt() == null
                || !Objects.equals(task.getRouteVersion(), item.version())
                || !notifications.assignees(task).contains(item.user())))) {
            finish(id, "OBSOLETE");
            return;
        }
        Map<String, String> details = new LinkedHashMap<>();
        details.put("申请单", item.title().replaceFirst("^【[^】]+】", ""));
        if (pending) details.put("当前环节", task.getNodeSeq() == 1 ? "直属上级初审" : "人事终审");
        details.put("通知时间", item.createdAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        try {
            mail.send(item.email(), item.name(), item.title(), item.content(), item.event(), item.link(), details);
        } catch (RuntimeException ex) {
            if (item.attempts() >= 4) {
                finish(id, "FAILED");
                log.warn("审批邮件 {} 已达最大尝试次数", id);
            } else {
                long delay = switch (item.attempts()) { case 1 -> 1; case 2 -> 5; default -> 30; };
                db.update("UPDATE wf_delivery SET mail_state='RETRY',next_attempt=DATE_ADD(NOW(),INTERVAL ? MINUTE) WHERE id=?",
                        delay, id);
            }
            return;
        }
        finish(id, "SENT");
    }

    private void finish(Long id, String state) {
        db.update("UPDATE wf_delivery SET mail_state=? WHERE id=?", state, id);
    }
}
