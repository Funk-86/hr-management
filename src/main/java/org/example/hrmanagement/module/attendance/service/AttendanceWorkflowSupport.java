package org.example.hrmanagement.module.attendance.service;

public interface AttendanceWorkflowSupport {
    void onOvertimeApproved(Long bizId, String remark);
    void onOvertimeRejected(Long bizId, String remark);
    void onMakeupApproved(Long bizId, String remark);
    void onMakeupRejected(Long bizId, String remark);
    void onFieldApproved(Long bizId, String remark);
    void onFieldRejected(Long bizId, String remark);
}
