package org.example.hrmanagement.module.retire.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.common.util.SecurityUtil;
import org.example.hrmanagement.common.util.SeniorityUtil;
import org.example.hrmanagement.module.employee.entity.Employee;
import org.example.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.example.hrmanagement.module.retire.dto.RetireCreateDTO;
import org.example.hrmanagement.module.retire.entity.PensionGrade;
import org.example.hrmanagement.module.retire.entity.PensionPayment;
import org.example.hrmanagement.module.retire.entity.RetireRecord;
import org.example.hrmanagement.module.retire.mapper.PensionGradeMapper;
import org.example.hrmanagement.module.retire.mapper.PensionPaymentMapper;
import org.example.hrmanagement.module.retire.mapper.RetireRecordMapper;
import org.example.hrmanagement.module.retire.service.RetireService;
import org.example.hrmanagement.module.workflow.constant.WfBizType;
import org.example.hrmanagement.module.workflow.service.WorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RetireServiceImpl implements RetireService {
    private final RetireRecordMapper retireRecordMapper;
    private final PensionGradeMapper pensionGradeMapper;
    private final PensionPaymentMapper pensionPaymentMapper;
    private final EmployeeMapper employeeMapper;
    @Autowired @Lazy private WorkflowService workflowService;

    @Override public String bizType() { return WfBizType.RETIRE; }
    @Override public boolean needsEffectStep() { return true; }

    @Override
    public List<RetireRecord> list(Long employeeId) {
        return retireRecordMapper.selectList(new LambdaQueryWrapper<RetireRecord>()
                .eq(employeeId != null, RetireRecord::getEmployeeId, employeeId)
                .orderByDesc(RetireRecord::getCreatedAt));
    }

    @Override
    @Transactional
    public Long create(RetireCreateDTO dto) {
        Employee emp = employeeMapper.selectById(dto.getEmployeeId());
        if (emp == null) throw new BusinessException("员工不存在");
        Long pending = retireRecordMapper.selectCount(new LambdaQueryWrapper<RetireRecord>()
                .eq(RetireRecord::getEmployeeId, dto.getEmployeeId())
                .in(RetireRecord::getStatus, 0, 1));
        if (pending != null && pending > 0) throw new BusinessException("已有待处理退休单");

        int years = SeniorityUtil.effectiveYears(emp.getHireDate(),
                emp.getSeniorityAdjustYears() == null ? 0 : emp.getSeniorityAdjustYears(),
                dto.getRetireDate());
        BigDecimal amount = resolvePension(years);

        RetireRecord r = new RetireRecord();
        r.setEmployeeId(dto.getEmployeeId());
        r.setRetireDate(dto.getRetireDate());
        r.setReason(dto.getReason());
        r.setSeniorityYearsAtRetire(years);
        r.setMonthlyPensionAmount(amount);
        r.setStatus(0);
        r.setStopPay(0);
        r.setRemark(dto.getRemark());
        r.setCreatedAt(LocalDateTime.now());
        retireRecordMapper.insert(r);

        Long applicant = SecurityUtil.getLoginUserOrNull() != null && SecurityUtil.getLoginUserOrNull().getEmployeeId() != null
                ? SecurityUtil.getLoginUserOrNull().getEmployeeId() : dto.getEmployeeId();
        workflowService.startTwoLevel(WfBizType.RETIRE, r.getId(), applicant, "HR_ER");
        return r.getId();
    }

    private BigDecimal resolvePension(int years) {
        List<PensionGrade> grades = pensionGradeMapper.selectList(new LambdaQueryWrapper<PensionGrade>()
                .eq(PensionGrade::getStatus, 1).orderByAsc(PensionGrade::getMinYears));
        for (PensionGrade g : grades) {
            if (years >= g.getMinYears() && years < g.getMaxYears()) {
                return g.getMonthlyAmount();
            }
        }
        return BigDecimal.ZERO;
    }

    @Override
    @Transactional
    public void onFinalApproved(Long bizId, String remark) {
        RetireRecord r = retireRecordMapper.selectById(bizId);
        if (r == null || r.getStatus() == null || r.getStatus() != 0) return;
        r.setStatus(1);
        r.setRemark(remark);
        retireRecordMapper.updateById(r);
        if (!r.getRetireDate().isAfter(LocalDate.now())) {
            effect(r);
        }
    }

    @Override
    @Transactional
    public void onRejected(Long bizId, String remark) {
        RetireRecord r = retireRecordMapper.selectById(bizId);
        if (r == null || r.getStatus() == null || r.getStatus() != 0) return;
        r.setStatus(2);
        r.setRemark(remark);
        retireRecordMapper.updateById(r);
    }

    @Override
    @Transactional
    public void effectNow(Long id) {
        RetireRecord r = retireRecordMapper.selectById(id);
        if (r == null || r.getStatus() == null || r.getStatus() != 1) {
            throw new BusinessException("仅通过待生效可立即生效");
        }
        effect(r);
    }

    @Override
    @Transactional
    public int autoEffectDue() {
        List<RetireRecord> list = retireRecordMapper.selectList(new LambdaQueryWrapper<RetireRecord>()
                .eq(RetireRecord::getStatus, 1)
                .le(RetireRecord::getRetireDate, LocalDate.now()));
        int n = 0;
        for (RetireRecord r : list) {
            try { effect(r); n++; } catch (Exception ignored) {}
        }
        return n;
    }

    private void effect(RetireRecord r) {
        Employee emp = employeeMapper.selectById(r.getEmployeeId());
        if (emp == null) throw new BusinessException("员工不存在");
        emp.setStatus(4); // retired
        emp.setLeaveDate(r.getRetireDate());
        employeeMapper.updateById(emp);
        r.setStatus(4);
        retireRecordMapper.updateById(r);
    }

    @Override
    public List<PensionGrade> listGrades() {
        return pensionGradeMapper.selectList(new LambdaQueryWrapper<PensionGrade>().orderByAsc(PensionGrade::getMinYears));
    }

    @Override
    public Long saveGrade(PensionGrade grade) {
        if (grade.getId() == null) {
            if (grade.getStatus() == null) grade.setStatus(1);
            pensionGradeMapper.insert(grade);
            return grade.getId();
        }
        pensionGradeMapper.updateById(grade);
        return grade.getId();
    }

    @Override
    public void deleteGrade(Long id) { pensionGradeMapper.deleteById(id); }

    @Override
    public List<PensionPayment> listPayments(Long employeeId) {
        return pensionPaymentMapper.selectList(new LambdaQueryWrapper<PensionPayment>()
                .eq(employeeId != null, PensionPayment::getEmployeeId, employeeId)
                .orderByDesc(PensionPayment::getPayMonth));
    }

    @Override
    @Transactional
    public int generateMonthPayments(String payMonth) {
        List<RetireRecord> actives = retireRecordMapper.selectList(new LambdaQueryWrapper<RetireRecord>()
                .eq(RetireRecord::getStatus, 4)
                .eq(RetireRecord::getStopPay, 0));
        int n = 0;
        for (RetireRecord r : actives) {
            Long exist = pensionPaymentMapper.selectCount(new LambdaQueryWrapper<PensionPayment>()
                    .eq(PensionPayment::getEmployeeId, r.getEmployeeId())
                    .eq(PensionPayment::getPayMonth, payMonth));
            if (exist != null && exist > 0) continue;
            PensionPayment p = new PensionPayment();
            p.setEmployeeId(r.getEmployeeId());
            p.setRetireRecordId(r.getId());
            p.setPayMonth(payMonth);
            p.setAmount(r.getMonthlyPensionAmount());
            p.setStatus(0);
            pensionPaymentMapper.insert(p);
            n++;
        }
        return n;
    }
}
