package org.example.hrmanagement.module.task.service;

/**
 * 任务逾期生命周期：到期前提醒、逾期催办、升级主管、长期未完成自动关单入口由定时任务编排。
 */
public interface TaskOverdueReminderService {

    /**
     * 扫描即将到期 / 已逾期任务并发送站内信。
     * 规则：到期前 24h 提醒执行人；逾期 1-7 天催办执行人+创建人；逾期满 3 天升级部门经理；
     * 逾期满 7 天后不再每日催执行人，改为每周提醒经理/创建人处理关单或改派。
     *
     * @return 新发送的通知条数
     */
    int runReminder();
}
