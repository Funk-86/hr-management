package com.funk.hrmanagement.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.module.document.service.ContractExpireReminderService;
import com.funk.hrmanagement.module.employee.service.ProbationReminderService;
import com.funk.hrmanagement.module.retire.service.RetireService;
import com.funk.hrmanagement.module.task.service.TaskOverdueReminderService;
import com.funk.hrmanagement.module.task.service.TaskService;
import com.funk.hrmanagement.module.attendance.service.AttendanceAbsentMarkService;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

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
    private final AttendanceAbsentMarkService attendanceAbsentMarkService;
    private final RetireService retireService;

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

    /** 长期逾期未完成任务关闭——每日 10:00，在逾期提醒之后执行。 */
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


    /** 工作日未打卡记缺勤；每日 01:10 处理昨日。 */
    @Scheduled(cron = "0 10 1 * * ?")
    public void attendanceAbsentMark() {
        try {
            int n = attendanceAbsentMarkService.markAbsentForYesterday();
            log.info("[定时任务] 工作日未打卡自动记缺勤 {} 条", n);
        } catch (Exception e) {
            log.error("[定时任务] 缺勤日结失败", e);
        }
    }

    /** 养老金月度发放单生成 — 每月 1 日 02:00 */
    @Scheduled(cron = "0 0 2 1 * ?")
    public void pensionMonthPayments() {
        String payMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        try {
            int n = retireService.generateMonthPayments(payMonth);
            log.info("[定时任务] 养老金月度发放生成完成 month={}, created={}", payMonth, n);
        } catch (Exception e) {
            log.error("[定时任务] 养老金月度发放生成失败 month={}", payMonth, e);
        }
    }

    @Scheduled(fixedRate = 30 * 60 * 1000)
    public void heartbeat() {
        log.debug("[定时任务] 心跳检测 - 调度器正常运行");
    }
}