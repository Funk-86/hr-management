package org.example.hrmanagement.module.contract.service;
import org.example.hrmanagement.common.result.PageResult;
import org.example.hrmanagement.module.contract.dto.ContractRenewDTO;
import org.example.hrmanagement.module.contract.dto.ContractSaveDTO;
import org.example.hrmanagement.module.contract.entity.HrContract;
import org.example.hrmanagement.module.workflow.service.WorkflowCallback;
public interface ContractService extends WorkflowCallback {
    PageResult<HrContract> page(Long employeeId, String status, int pageNum, int pageSize);
    Long create(ContractSaveDTO dto);
    void update(Long id, ContractSaveDTO dto);
    Long startRenew(Long contractId, ContractRenewDTO dto);
    int autoEffectRenewDue();
}
