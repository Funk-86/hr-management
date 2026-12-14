package com.funk.hrmanagement.module.workflow.callback;

import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.module.personnel.service.PersonnelWorkflowSupport;
import com.funk.hrmanagement.module.workflow.constant.WfBizType;
import com.funk.hrmanagement.module.workflow.service.WorkflowCallback;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PersonnelWorkflowCallback implements WorkflowCallback {

    private final PersonnelWorkflowSupport personnelWorkflowSupport;

    @Override
    public String bizType() {
        return WfBizType.PERSONNEL;
    }

    @Override
    public void onFinalApproved(Long bizId, String remark) {
        personnelWorkflowSupport.onWorkflowApproved(bizId, remark);
    }

    @Override
    public void onRejected(Long bizId, String remark) {
        personnelWorkflowSupport.onWorkflowRejected(bizId, remark);
    }

    @Override
    public boolean needsEffectStep() {
        return true;
    }
}
