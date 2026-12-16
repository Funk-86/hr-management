package com.funk.hrmanagement.module.contract.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.contract.dto.ContractRenewDTO;
import com.funk.hrmanagement.module.contract.dto.ContractSaveDTO;
import com.funk.hrmanagement.module.contract.entity.ContractRenew;
import com.funk.hrmanagement.module.contract.entity.HrContract;
import com.funk.hrmanagement.module.contract.mapper.ContractRenewMapper;
import com.funk.hrmanagement.module.contract.mapper.HrContractMapper;
import com.funk.hrmanagement.module.contract.service.ContractService;
import com.funk.hrmanagement.module.document.entity.EmployeeDocument;
import com.funk.hrmanagement.module.document.mapper.EmployeeDocumentMapper;
import com.funk.hrmanagement.module.workflow.constant.WfBizType;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import com.funk.hrmanagement.module.workflow.service.WorkflowOperations;
import com.funk.hrmanagement.module.workflow.service.WorkflowEffects;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContractServiceImpl implements ContractService {
    private final HrContractMapper contractMapper;
    private final ContractRenewMapper renewMapper;
    private final EmployeeDocumentMapper documentMapper;
    private final WorkflowEffects effects;
    private final WorkflowOperations operations;
    private final WfTaskMapper tasks;
    @Autowired @Lazy private WorkflowService workflowService;

    @Override public String bizType() { return WfBizType.CONTRACT_RENEW; }
    @Override public boolean needsEffectStep() { return true; }

    @Override
    public PageResult<HrContract> page(Long employeeId, String status, int pageNum, int pageSize) {
        markExpiredContracts();
        var qw = new LambdaQueryWrapper<HrContract>()
                .eq(employeeId != null, HrContract::getEmployeeId, employeeId)
                .eq(status != null && !status.isBlank(), HrContract::getStatus, status)
                .orderByDesc(HrContract::getCreatedAt, HrContract::getId);
        var ip = contractMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        PageResult<HrContract> r = new PageResult<>();
        r.setRecords(ip.getRecords());
        r.setTotal(ip.getTotal());
        r.setPageNum(ip.getCurrent());
        r.setPageSize(ip.getSize());
        r.setPages(ip.getPages());
        return r;
    }

    /** ACTIVE 且 endDate 早于今天 → EXPIRED，一条更新，避免分页时全表逐条写 */
    private void markExpiredContracts() {
        contractMapper.update(null, new LambdaUpdateWrapper<HrContract>()
                .eq(HrContract::getStatus, "ACTIVE")
                .isNotNull(HrContract::getEndDate)
                .lt(HrContract::getEndDate, LocalDate.now())
                .set(HrContract::getStatus, "EXPIRED")
                .set(HrContract::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public Long create(ContractSaveDTO dto) {
        Long c = contractMapper.selectCount(new LambdaQueryWrapper<HrContract>().eq(HrContract::getContractNo, dto.getContractNo()));
        if (c != null && c > 0) throw new BusinessException("合同编号已存在");
        HrContract e = new HrContract();
        e.setContractNo(dto.getContractNo());
        e.setEmployeeId(dto.getEmployeeId());
        e.setContractType(dto.getContractType() != null ? dto.getContractType() : 1);
        e.setStartDate(dto.getStartDate());
        e.setEndDate(dto.getEndDate());
        e.setSignDate(dto.getSignDate());
        e.setDocumentId(dto.getDocumentId());
        e.setRemark(dto.getRemark());
        e.setStatus("ACTIVE");
        e.setCreatedAt(LocalDateTime.now());
        e.setUpdatedAt(LocalDateTime.now());
        contractMapper.insert(e);
        return e.getId();
    }

    @Override
    public void update(Long id, ContractSaveDTO dto) {
        HrContract e = contractMapper.selectById(id);
        if (e == null) throw new BusinessException("合同不存在");
        e.setStartDate(dto.getStartDate());
        e.setEndDate(dto.getEndDate());
        e.setSignDate(dto.getSignDate());
        e.setDocumentId(dto.getDocumentId());
        e.setRemark(dto.getRemark());
        if (dto.getContractType() != null) e.setContractType(dto.getContractType());
        e.setUpdatedAt(LocalDateTime.now());
        contractMapper.updateById(e);
    }

    @Override
    @Transactional
    public Long startRenew(Long contractId, ContractRenewDTO dto) {
        if (!SecurityUtil.isHrSsc()) throw new BusinessException("仅共享服务可发起续签");
        HrContract c = contractMapper.selectOne(new LambdaQueryWrapper<HrContract>()
                .eq(HrContract::getId, contractId).last("FOR UPDATE"));
        if (c == null) throw new BusinessException("合同不存在");
        if (dto.getNewEndDate() == null || (c.getEndDate() != null && !dto.getNewEndDate().isAfter(c.getEndDate()))
                || dto.getNewEndDate().isBefore(dto.getEffectiveDate() == null ? LocalDate.now() : dto.getEffectiveDate())) {
            throw new BusinessException("续签日期必须晚于原到期日且不早于生效日");
        }
        if (renewMapper.selectCount(new LambdaQueryWrapper<ContractRenew>().eq(ContractRenew::getContractId, contractId)
                .in(ContractRenew::getStatus, 0, 1)) > 0) throw new BusinessException("该合同已有待处理续签单");
        ContractRenew r = new ContractRenew();
        r.setContractId(contractId);
        r.setEmployeeId(c.getEmployeeId());
        r.setNewEndDate(dto.getNewEndDate());
        r.setEffectiveDate(dto.getEffectiveDate() != null ? dto.getEffectiveDate() : LocalDate.now());
        r.setStatus(0);
        r.setRemark(dto.getRemark());
        r.setCreatedAt(LocalDateTime.now());
        renewMapper.insert(r);
        workflowService.startTwoLevel(WfBizType.CONTRACT_RENEW, r.getId(), r.getEmployeeId(), "HR_SSC");
        return r.getId();
    }

    @Override
    public List<ContractRenew> listRenews(Long contractId) {
        List<ContractRenew> rows = renewMapper.selectList(new LambdaQueryWrapper<ContractRenew>()
                .eq(contractId != null, ContractRenew::getContractId, contractId)
                .orderByDesc(ContractRenew::getCreatedAt));
        var flows = operations.load(WfBizType.CONTRACT_RENEW, rows.stream().map(ContractRenew::getId).toList());
        rows.forEach(row -> row.setWorkflow(WorkflowOperations.access("HR_SSC", row.getStatus(),
                row.getEmployeeId(), flows.get(row.getId()))));
        return rows;
    }

    @Override
    @Transactional
    public void cancelRenew(Long renewId) {
        var flow = tasks.lockFlow(WfBizType.CONTRACT_RENEW, renewId);
        ContractRenew r = lockedRecord(renewId);
        if (r == null) throw new BusinessException("续签单不存在");
        if (r.getStatus() == null || (r.getStatus() != 0 && r.getStatus() != 1)) {
            throw new BusinessException("仅待审批/待生效可撤销");
        }
        if (!WorkflowOperations.access("HR_SSC", r.getStatus(), r.getEmployeeId(), flow).cancellableByMe()) {
            throw new BusinessException("待审单仅发起人可撤回，待生效单需由对应人事办理");
        }
        r.setStatus(3);
        renewMapper.updateById(r);
        workflowService.cancelFlow(WfBizType.CONTRACT_RENEW, renewId);
    }

    @Override
    @Transactional
    public void effectRenewNow(Long renewId) {
        var flow = tasks.lockFlow(WfBizType.CONTRACT_RENEW, renewId);
        ContractRenew r = lockedRecord(renewId);
        if (r == null || r.getStatus() == null || r.getStatus() != 1) {
            throw new BusinessException("仅通过待生效可立即生效");
        }
        if (!WorkflowOperations.access("HR_SSC", r.getStatus(), r.getEmployeeId(), flow).effectiveByMe()) {
            throw new BusinessException("仅对应人事可办理生效，且不能办理本人单据");
        }
        effectRenew(r);
    }

    @Override
    @Transactional
    public void onFinalApproved(Long bizId, String remark) {
        ContractRenew r = renewMapper.selectById(bizId);
        if (r == null || r.getStatus() == null || r.getStatus() != 0) throw new BusinessException("申请已处理或已撤销");
        r.setStatus(1);
        renewMapper.updateById(r);
        if (!r.getEffectiveDate().isAfter(LocalDate.now())) {
            effectRenew(r);
        }
    }

    @Override
    @Transactional
    public void onRejected(Long bizId, String remark) {
        ContractRenew r = renewMapper.selectById(bizId);
        if (r == null || r.getStatus() == null || r.getStatus() != 0) throw new BusinessException("申请已处理或已撤销");
        r.setStatus(2);
        renewMapper.updateById(r);
    }

    @Override
    public int autoEffectRenewDue() {
        List<Long> ids = renewMapper.selectList(new LambdaQueryWrapper<ContractRenew>()
                .select(ContractRenew::getId).eq(ContractRenew::getStatus, 1)
                .le(ContractRenew::getEffectiveDate, LocalDate.now())).stream().map(ContractRenew::getId).toList();
        return effects.execute(WfBizType.CONTRACT_RENEW, ids, id -> effectRenew(lockedRecord(id)));
    }

    private ContractRenew lockedRecord(Long id) {
        return renewMapper.selectOne(new LambdaQueryWrapper<ContractRenew>()
                .eq(ContractRenew::getId, id).last("FOR UPDATE"));
    }

    private void effectRenew(ContractRenew r) {
        if (r == null || !Integer.valueOf(1).equals(r.getStatus())) throw new BusinessException("单据已处理");
        HrContract c = contractMapper.selectById(r.getContractId());
        if (c == null) throw new BusinessException("合同不存在");
        if (c.getEndDate() != null && !r.getNewEndDate().isAfter(c.getEndDate())) {
            throw new BusinessException("续签到期日必须晚于合同当前到期日");
        }
        c.setEndDate(r.getNewEndDate());
        c.setStatus("ACTIVE");
        c.setUpdatedAt(LocalDateTime.now());
        contractMapper.updateById(c);
        if (c.getDocumentId() != null) {
            EmployeeDocument doc = documentMapper.selectById(c.getDocumentId());
            if (doc != null) {
                doc.setExpireDate(r.getNewEndDate());
                documentMapper.updateById(doc);
            }
        }
        r.setStatus(4);
        renewMapper.updateById(r);
        workflowService.effectApplied(WfBizType.CONTRACT_RENEW, r.getId());
    }
}
