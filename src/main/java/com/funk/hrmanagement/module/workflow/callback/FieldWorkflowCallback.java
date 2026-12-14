package com.funk.hrmanagement.module.workflow.callback;

import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.module.attendance.service.AttendanceWorkflowSupport;
import com.funk.hrmanagement.module.workflow.constant.WfBizType;
import com.funk.hrmanagement.module.workflow.service.WorkflowCallback;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FieldWorkflowCallback implements WorkflowCallback {

    private final AttendanceWorkflowSupport attendanceWorkflowSupport;

    @Override
    public String bizType() {
        return WfBizType.FIELD;
    }

    @Override
    public void onFinalApproved(Long bizId, String remark) {
        attendanceWorkflowSupport.onFieldApproved(bizId, remark);
    }

    @Override
    public void onRejected(Long bizId, String remark) {
        attendanceWorkflowSupport.onFieldRejected(bizId, remark);
    }
}
