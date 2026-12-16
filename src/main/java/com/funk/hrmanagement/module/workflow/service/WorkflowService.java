package com.funk.hrmanagement.module.workflow.service;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.workflow.vo.WfFlowDetailVO;
import com.funk.hrmanagement.module.workflow.vo.WfProgressVO;
import com.funk.hrmanagement.module.workflow.vo.WfTodoVO;

import java.util.Collection;
import java.util.Map;

public interface WorkflowService {
    void startTwoLevel(String bizType, Long bizId, Long subjectEmpId, String hrRole);
    void approveTask(String bizType, Long bizId, Long taskId, boolean approved, String remark);
    long pendingCount();
    void effectApplied(String bizType, Long bizId);
    void approveCurrent(String bizType, Long bizId, boolean approved, String remark);
    void cancelFlow(String bizType, Long bizId);
    PageResult<WfTodoVO> pageTodos(String scope, String bizType, PageQuery page);
    int runAutoEffects();
    Map<Long, WfProgressVO> describeCurrentBatch(String bizType, Collection<Long> bizIds);
    WfFlowDetailVO getFlowDetail(String bizType, Long bizId);
}
