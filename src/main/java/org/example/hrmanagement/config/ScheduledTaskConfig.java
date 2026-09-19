package org.example.hrmanagement.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.hrmanagement.module.document.service.ContractExpireReminderService;
import org.example.hrmanagement.module.employee.service.ProbationReminderService;
import org.example.hrmanagement.module.task.service.TaskOverdueReminderService;
import org.example.hrmanagement.module.task.service.TaskService;
import org.example.hrmanagement.module.workflow.service.WorkflowService;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class ScheduledTaskConfig {

    private final ProbationReminderService probationReminderService;
    private final ContractExpireReminderService contractExpireReminderService;
    private final TaskOverdueReminderService taskOverdueReminderService;
    private final TaskService taskService;
    private final WorkflowService workflowService;

    @Scheduled(cron = "0 0 9 * * ?")
    public void probationReminder() {
        try {
            int sent = probationReminderService.runReminder();
            log.info("[定时任务] 试用期提醒执行完成，新发送 {} 条", sent);
        } catch (Exception e) {
            log.error("[定时任务] 试用期提醒执行失败", e);
        }
    }

    @Scheduled(cron = "0 15 9 * * ?")
    public void contractExpireReminder() {
        try {
            int sent = contractExpireReminderService.runReminder();
            log.info("[定时任务] 合同到期提醒执行完成，新发送 {} 条", sent);
        } catch (Exception e) {
            log.error("[定时任务] 合同到期提醒执行失败", e);
        }
    }

    @Scheduled(cron = "0 30 9 * * ?")
    public void taskOverdueReminder() {
        try {
            int sent = taskOverdueReminderService.runReminder();
            log.info("[定时任务] 任务逾期提醒执行完成，新发送 {} 条", sent);
        } catch (Exception e) {
            log.error("[定时任务] 任务逾期提醒执行失败", e);
        }
    }

    /** Long-overdue incomplete close — daily 10:00 after overdue reminders. */
    @Scheduled(cron = "0 0 10 * * ?")
    public void taskAutoCloseLongOverdue() {
        try {
            int closed = taskService.autoCloseLongOverdue();
            log.info("[定时任务] 长期逾期未完成自动关闭 {} 条", closed);
        } catch (Exception e) {
            log.error("[定时任务] 长期逾期自动关闭失败", e);
        }
    }

    /** 人事/续签/退休按生效日自动落地 — 每日 00:30 */
    @Scheduled(cron = "0 30 0 * * ?")
    public void workflowAutoEffect() {
        try {
            int n = workflowService.runAutoEffects();
            log.info("[定时任务] 审批生效日自动落地 {} 条", n);
        } catch (Exception e) {
            log.error("[定时任务] 审批自动生效失败", e);
        }
    }

    @Scheduled(fixedRate = 30 * 60 * 1000)
    public void heartbeat() {
        log.debug("[定时任务] 心跳检测 - 调度器正常运行");
    }
}