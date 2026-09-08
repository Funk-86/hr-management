package org.example.hrmanagement.module.notification.constant;

public final class NotificationBizType {

    public static final String TASK_ASSIGN = "TASK_ASSIGN";
    public static final String TASK_URGE = "TASK_URGE";
    public static final String TASK_REJECT = "TASK_REJECT";
    /** 任务逾期定时提醒（催办执行人/创建人） */
    public static final String TASK_OVERDUE = "TASK_OVERDUE";
    /** 任务即将到期提醒 */
    public static final String TASK_DUE_SOON = "TASK_DUE_SOON";
    /** 任务逾期升级主管 */
    public static final String TASK_OVERDUE_ESCALATE = "TASK_OVERDUE_ESCALATE";
    public static final String PROBATION_REMIND = "PROBATION_REMIND";
    /** 劳动合同到期提醒 */
    public static final String CONTRACT_EXPIRE_REMIND = "CONTRACT_EXPIRE_REMIND";

    public static final String DEFAULT_TASK_LINK = "/hr/task";
    public static final String DEFAULT_EMPLOYEE_LINK = "/hr/employee";
    public static final String DEFAULT_CONTRACT_EXPIRE_LINK = "/hr/contract-expire";
    public static final String DEFAULT_DOCUMENT_LINK = "/hr/document";

    private NotificationBizType() {
    }
}
