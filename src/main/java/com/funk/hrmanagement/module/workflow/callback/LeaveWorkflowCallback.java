package com.funk.hrmanagement.module.workflow.callback;

import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.module.leave.service.LeaveWorkflowSupport;
import com.funk.hrmanagement.module.workflow.constant.WfBizType;
import com.funk.hrmanagement.module.workflow.service.WorkflowCallback;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LeaveWorkflowCallback implements WorkflowCallback {

    private final LeaveWorkflowSupport leaveWorkflowSupport;

    @Override
    public String bizType() {
        return WfBizType.LEAVE;
    }

    @Override
    public void onFinalApproved(Long bizId, String remark) {
        leaveWorkflowSupport.onWorkflowApproved(bizId, remark);
    }

    @Override
    public void onRejected(Long bizId, String remark) {
        leaveWorkflowSupport.onWorkflowRejected(bizId, remark);
    }
}
