package org.example.hrmanagement.module.contract.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.common.result.PageResult;
import org.example.hrmanagement.common.util.SecurityUtil;
import org.example.hrmanagement.module.contract.dto.ContractRenewDTO;
import org.example.hrmanagement.module.contract.dto.ContractSaveDTO;
import org.example.hrmanagement.module.contract.entity.ContractRenew;
import org.example.hrmanagement.module.contract.entity.HrContract;
import org.example.hrmanagement.module.contract.mapper.ContractRenewMapper;
import org.example.hrmanagement.module.contract.mapper.HrContractMapper;
import org.example.hrmanagement.module.contract.service.ContractService;
import org.example.hrmanagement.module.workflow.constant.WfBizType;
import org.example.hrmanagement.module.workflow.service.WorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ContractServiceImpl implements ContractService {
    private final HrContractMapper contractMapper;
    private final ContractRenewMapper renewMapper;
    @Autowired @Lazy private WorkflowService workflowService;

    @Override public String bizType() { return WfBizType.CONTRACT_RENEW; }
    @Override public boolean needsEffectStep() { return true; }

    @Override
    public PageResult<HrContract> page(Long employeeId, String status, int pageNum, int pageSize) {
        var qw = new LambdaQueryWrapper<HrContract>()
                .eq(employeeId != null, HrContract::getEmployeeId, employeeId)
                .eq(status != null && !status.isBlank(), HrContract::getStatus, status)
                .orderByDesc(HrContract::getCreatedAt);
        var ip = contractMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        PageResult<HrContract> r = new PageResult<>();
        r.setRecords(ip.getRecords());
        r.setTotal(ip.getTotal());
        r.setPageNum(ip.getCurrent());
        r.setPageSize(ip.getSize());
        r.setPages(ip.getPages());
        return r;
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
        HrContract c = contractMapper.selectById(contractId);
        if (c == null) throw new BusinessException("合同不存在");
        ContractRenew r = new ContractRenew();
        r.setContractId(contractId);
        r.setEmployeeId(c.getEmployeeId());
        r.setNewEndDate(dto.getNewEndDate());
        r.setEffectiveDate(dto.getEffectiveDate() != null ? dto.getEffectiveDate() : LocalDate.now());
        r.setStatus(0);
        r.setRemark(dto.getRemark());
        r.setCreatedAt(LocalDateTime.now());
        renewMapper.insert(r);
        Long applicant = SecurityUtil.getLoginUserOrNull() != null && SecurityUtil.getLoginUserOrNull().getEmployeeId() != null
                ? SecurityUtil.getLoginUserOrNull().getEmployeeId() : c.getEmployeeId();
        workflowService.startTwoLevel(WfBizType.CONTRACT_RENEW, r.getId(), applicant, "HR_SSC");
        return r.getId();
    }

    @Override
    @Transactional
    public void onFinalApproved(Long bizId, String remark) {
        ContractRenew r = renewMapper.selectById(bizId);
        if (r == null || r.getStatus() == null || r.getStatus() != 0) return;
        r.setStatus(1);
        r.setRemark(remark);
        renewMapper.updateById(r);
        if (!r.getEffectiveDate().isAfter(LocalDate.now())) {
            effectRenew(r);
        }
    }

    @Override
    @Transactional
    public void onRejected(Long bizId, String remark) {
        ContractRenew r = renewMapper.selectById(bizId);
        if (r == null || r.getStatus() == null || r.getStatus() != 0) return;
        r.setStatus(2);
        r.setRemark(remark);
        renewMapper.updateById(r);
    }

    @Override
    @Transactional
    public int autoEffectRenewDue() {
        List<ContractRenew> list = renewMapper.selectList(new LambdaQueryWrapper<ContractRenew>()
                .eq(ContractRenew::getStatus, 1)
                .le(ContractRenew::getEffectiveDate, LocalDate.now()));
        int n = 0;
        for (ContractRenew r : list) {
            try { effectRenew(r); n++; } catch (Exception ignored) {}
        }
        return n;
    }

    private void effectRenew(ContractRenew r) {
        HrContract c = contractMapper.selectById(r.getContractId());
        if (c == null) throw new BusinessException("合同不存在");
        c.setEndDate(r.getNewEndDate());
        c.setStatus("ACTIVE");
        c.setUpdatedAt(LocalDateTime.now());
        contractMapper.updateById(c);
        r.setStatus(4);
        renewMapper.updateById(r);
    }
}
