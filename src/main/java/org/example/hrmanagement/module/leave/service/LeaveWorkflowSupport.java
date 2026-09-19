package org.example.hrmanagement.module.leave.service;

/** 请假终审副作用（由工作流回调触发） */
public interface LeaveWorkflowSupport {
    void onWorkflowApproved(Long bizId, String remark);
    void onWorkflowRejected(Long bizId, String remark);
}
