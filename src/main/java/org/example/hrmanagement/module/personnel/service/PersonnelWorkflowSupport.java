package org.example.hrmanagement.module.personnel.service;

/** 人事异动终审/自动生效（由工作流回调与定时任务触发） */
public interface PersonnelWorkflowSupport {
    void onWorkflowApproved(Long bizId, String remark);
    void onWorkflowRejected(Long bizId, String remark);
    /** 扫描生效日已到的通过单并落地，返回成功条数 */
    int autoEffectDue();
}
