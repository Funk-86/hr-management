package org.example.hrmanagement.module.workflow.service;

import org.example.hrmanagement.common.dto.PageQuery;
import org.example.hrmanagement.common.result.PageResult;
import org.example.hrmanagement.module.workflow.vo.WfTodoVO;

public interface WorkflowService {
    void startTwoLevel(String bizType, Long bizId, Long applicantEmpId, String hrRole);
    void approveCurrent(String bizType, Long bizId, boolean approved, String remark);
    void cancelFlow(String bizType, Long bizId);
    PageResult<WfTodoVO> pageTodos(String scope, String bizType, PageQuery page);
    int runAutoEffects();
}
