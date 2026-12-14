package com.funk.hrmanagement.module.contract.service;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.contract.dto.ContractRenewDTO;
import com.funk.hrmanagement.module.contract.dto.ContractSaveDTO;
import com.funk.hrmanagement.module.contract.entity.ContractRenew;
import com.funk.hrmanagement.module.contract.entity.HrContract;
import com.funk.hrmanagement.module.workflow.service.WorkflowCallback;
import java.util.List;
public interface ContractService extends WorkflowCallback {
    PageResult<HrContract> page(Long employeeId, String status, int pageNum, int pageSize);
    Long create(ContractSaveDTO dto);
    void update(Long id, ContractSaveDTO dto);
    Long startRenew(Long contractId, ContractRenewDTO dto);
    List<ContractRenew> listRenews(Long contractId);
    void cancelRenew(Long renewId);
    void effectRenewNow(Long renewId);
    int autoEffectRenewDue();
}
