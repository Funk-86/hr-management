package org.example.hrmanagement.module.workflow.callback;

import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.module.leave.service.LeaveWorkflowSupport;
import org.example.hrmanagement.module.workflow.constant.WfBizType;
import org.example.hrmanagement.module.workflow.service.WorkflowCallback;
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
