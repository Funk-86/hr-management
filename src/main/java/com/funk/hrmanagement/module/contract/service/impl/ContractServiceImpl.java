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
    public List<ContractRenew> listRenews(Long contractId) {
        return renewMapper.selectList(new LambdaQueryWrapper<ContractRenew>()
                .eq(contractId != null, ContractRenew::getContractId, contractId)
                .orderByDesc(ContractRenew::getCreatedAt));
    }

    @Override
    @Transactional
    public void cancelRenew(Long renewId) {
        ContractRenew r = renewMapper.selectById(renewId);
        if (r == null) throw new BusinessException("续签单不存在");
        if (r.getStatus() == null || (r.getStatus() != 0 && r.getStatus() != 1)) {
            throw new BusinessException("仅待审批/待生效可撤销");
        }
        r.setStatus(3);
        renewMapper.updateById(r);
        workflowService.cancelFlow(WfBizType.CONTRACT_RENEW, renewId);
    }

    @Override
    @Transactional
    public void effectRenewNow(Long renewId) {
        ContractRenew r = renewMapper.selectById(renewId);
        if (r == null || r.getStatus() == null || r.getStatus() != 1) {
            throw new BusinessException("仅通过待生效可立即生效");
        }
        effectRenew(r);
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
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public int autoEffectRenewDue() {
        List<ContractRenew> list = renewMapper.selectList(new LambdaQueryWrapper<ContractRenew>()
                .eq(ContractRenew::getStatus, 1)
                .le(ContractRenew::getEffectiveDate, LocalDate.now()));
        int n = 0;
        for (ContractRenew r : list) {
            try {
                effectRenew(r);
                n++;
            } catch (Exception e) {
                log.warn("[合同续签自动生效] id={} 失败: {}", r.getId(), e.toString());
            }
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
        if (c.getDocumentId() != null) {
            EmployeeDocument doc = documentMapper.selectById(c.getDocumentId());
            if (doc != null) {
                doc.setExpireDate(r.getNewEndDate());
                documentMapper.updateById(doc);
            }
        }
        r.setStatus(4);
        renewMapper.updateById(r);
    }
}
