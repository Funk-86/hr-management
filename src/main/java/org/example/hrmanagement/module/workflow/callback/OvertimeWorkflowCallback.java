package org.example.hrmanagement.module.workflow.callback;

import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.module.attendance.service.AttendanceWorkflowSupport;
import org.example.hrmanagement.module.workflow.constant.WfBizType;
import org.example.hrmanagement.module.workflow.service.WorkflowCallback;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OvertimeWorkflowCallback implements WorkflowCallback {

    private final AttendanceWorkflowSupport attendanceWorkflowSupport;

    @Override
    public String bizType() {
        return WfBizType.OVERTIME;
    }

    @Override
    public void onFinalApproved(Long bizId, String remark) {
        attendanceWorkflowSupport.onOvertimeApproved(bizId, remark);
    }

    @Override
    public void onRejected(Long bizId, String remark) {
        attendanceWorkflowSupport.onOvertimeRejected(bizId, remark);
    }
}
