package com.funk.hrmanagement.module.retire.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.common.util.SeniorityUtil;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.checklist.service.ChecklistService;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.retire.dto.RetireCreateDTO;
import com.funk.hrmanagement.module.retire.entity.PensionGrade;
import com.funk.hrmanagement.module.retire.entity.PensionPayment;
import com.funk.hrmanagement.module.retire.entity.RetireRecord;
import com.funk.hrmanagement.module.retire.mapper.PensionGradeMapper;
import com.funk.hrmanagement.module.retire.mapper.PensionPaymentMapper;
import com.funk.hrmanagement.module.retire.mapper.RetireRecordMapper;
import com.funk.hrmanagement.module.retire.service.RetireService;
import com.funk.hrmanagement.module.workflow.constant.WfBizType;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class RetireServiceImpl implements RetireService {
    private final RetireRecordMapper retireRecordMapper;
    private final PensionGradeMapper pensionGradeMapper;
    private final PensionPaymentMapper pensionPaymentMapper;
    private final EmployeeMapper employeeMapper;
    private final UserMapper userMapper;
    @Autowired @Lazy private WorkflowService workflowService;
    @Autowired(required = false) @Lazy private ChecklistService checklistService;

    @Override public String bizType() { return WfBizType.RETIRE; }
    @Override public boolean needsEffectStep() { return true; }

    @Override
    public List<RetireRecord> list(Long employeeId) {
        return retireRecordMapper.selectList(new LambdaQueryWrapper<RetireRecord>()
                .eq(employeeId != null, RetireRecord::getEmployeeId, employeeId)
                .orderByDesc(RetireRecord::getCreatedAt, RetireRecord::getId));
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

    /**
     * 多档命中时优先区间最窄（max-min 最小），并列取 minYears 最高。
     */
    private BigDecimal resolvePension(int years) {
        List<PensionGrade> grades = pensionGradeMapper.selectList(new LambdaQueryWrapper<PensionGrade>()
                .eq(PensionGrade::getStatus, 1).orderByAsc(PensionGrade::getMinYears));
        PensionGrade best = null;
        for (PensionGrade g : grades) {
            if (g.getMinYears() == null || g.getMaxYears() == null) continue;
            if (years >= g.getMinYears() && years < g.getMaxYears()) {
                if (best == null) {
                    best = g;
                    continue;
                }
                int span = g.getMaxYears() - g.getMinYears();
                int bestSpan = best.getMaxYears() - best.getMinYears();
                if (span < bestSpan
                        || (span == bestSpan && g.getMinYears() > best.getMinYears())) {
                    best = g;
                }
            }
        }
        return best == null || best.getMonthlyAmount() == null ? BigDecimal.ZERO : best.getMonthlyAmount();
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
    public void cancel(Long id) {
        RetireRecord r = retireRecordMapper.selectById(id);
        if (r == null) throw new BusinessException("退休单不存在");
        if (r.getStatus() == null || (r.getStatus() != 0 && r.getStatus() != 1)) {
            throw new BusinessException("仅待审批/待生效可撤销");
        }
        r.setStatus(3);
        retireRecordMapper.updateById(r);
        workflowService.cancelFlow(WfBizType.RETIRE, id);
    }

    @Override
    @Transactional
    public void stopPay(Long id) {
        RetireRecord r = requireEffected(id);
        r.setStopPay(1);
        retireRecordMapper.updateById(r);
    }

    @Override
    @Transactional
    public void resumePay(Long id) {
        RetireRecord r = requireEffected(id);
        r.setStopPay(0);
        retireRecordMapper.updateById(r);
    }

    private RetireRecord requireEffected(Long id) {
        RetireRecord r = retireRecordMapper.selectById(id);
        if (r == null) throw new BusinessException("退休单不存在");
        if (r.getStatus() == null || r.getStatus() != 4) {
            throw new BusinessException("仅已生效退休单可操作停发/恢复");
        }
        return r;
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public int autoEffectDue() {
        List<RetireRecord> list = retireRecordMapper.selectList(new LambdaQueryWrapper<RetireRecord>()
                .eq(RetireRecord::getStatus, 1)
                .le(RetireRecord::getRetireDate, LocalDate.now()));
        int n = 0;
        for (RetireRecord r : list) {
            try {
                effect(r);
                n++;
            } catch (Exception e) {
                log.warn("[退休自动生效] id={} 失败: {}", r.getId(), e.toString());
            }
        }
        return n;
    }

    private void effect(RetireRecord r) {
        Employee emp = employeeMapper.selectById(r.getEmployeeId());
        if (emp == null) throw new BusinessException("员工不存在");
        emp.setStatus(4); // 已退休
        emp.setLeaveDate(r.getRetireDate());
        employeeMapper.updateById(emp);

        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>()
                .eq(User::getEmployeeId, r.getEmployeeId()));
        for (User u : users) {
            if (u.getStatus() == null || u.getStatus() != 0) {
                u.setStatus(0);
                userMapper.updateById(u);
            }
        }

        if (checklistService != null) {
            checklistService.startForEmployee(r.getEmployeeId(), "OFFBOARD", "RETIRE", r.getId());
        }

        r.setStatus(4);
        retireRecordMapper.updateById(r);
    }

    @Override
    public List<PensionGrade> listGrades() {
        return pensionGradeMapper.selectList(new LambdaQueryWrapper<PensionGrade>().orderByAsc(PensionGrade::getMinYears));
    }

    @Override
    public Long saveGrade(PensionGrade grade) {
        if (grade.getMinYears() == null || grade.getMaxYears() == null) {
            throw new BusinessException("工龄上下限不能为空");
        }
        if (grade.getMinYears() >= grade.getMaxYears()) {
            throw new BusinessException("工龄下限须小于上限");
        }
        assertNoOverlappingGrade(grade);
        if (grade.getId() == null) {
            if (grade.getStatus() == null) grade.setStatus(1);
            pensionGradeMapper.insert(grade);
            return grade.getId();
        }
        pensionGradeMapper.updateById(grade);
        return grade.getId();
    }

    private void assertNoOverlappingGrade(PensionGrade grade) {
        List<PensionGrade> existing = pensionGradeMapper.selectList(new LambdaQueryWrapper<>());
        for (PensionGrade g : existing) {
            if (grade.getId() != null && Objects.equals(g.getId(), grade.getId())) {
                continue;
            }
            if (g.getMinYears() == null || g.getMaxYears() == null) {
                continue;
            }
            // 半开区间 [min, max) 重叠判断
            if (grade.getMinYears() < g.getMaxYears() && g.getMinYears() < grade.getMaxYears()) {
                throw new BusinessException("工龄档位区间与已有档位重叠: ["
                        + g.getMinYears() + "," + g.getMaxYears() + ")");
            }
        }
    }

    @Override
    public void deleteGrade(Long id) { pensionGradeMapper.deleteById(id); }

    @Override
    public List<PensionPayment> listPayments(Long employeeId) {
        return pensionPaymentMapper.selectList(new LambdaQueryWrapper<PensionPayment>()
                .eq(employeeId != null, PensionPayment::getEmployeeId, employeeId)
                .orderByDesc(PensionPayment::getPayMonth).orderByAsc(PensionPayment::getId));
    }

    @Override
    @Transactional
    public int generateMonthPayments(String payMonth) {
        List<RetireRecord> actives = retireRecordMapper.selectList(new LambdaQueryWrapper<RetireRecord>()
                .eq(RetireRecord::getStatus, 4)
                .and(w -> w.isNull(RetireRecord::getStopPay).or().eq(RetireRecord::getStopPay, 0)));
        java.util.Set<Long> already = actives.isEmpty()
                ? java.util.Set.of()
                : pensionPaymentMapper.selectList(new LambdaQueryWrapper<PensionPayment>()
                        .eq(PensionPayment::getPayMonth, payMonth)
                        .in(PensionPayment::getEmployeeId, actives.stream().map(RetireRecord::getEmployeeId).toList()))
                .stream()
                .map(PensionPayment::getEmployeeId)
                .collect(java.util.stream.Collectors.toSet());
        int n = 0;
        for (RetireRecord r : actives) {
            if (already.contains(r.getEmployeeId())) continue;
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

    @Override
    @Transactional
    public void markPaymentPaid(Long paymentId) {
        PensionPayment p = pensionPaymentMapper.selectById(paymentId);
        if (p == null) throw new BusinessException("发放单不存在");
        if (p.getStatus() != null && p.getStatus() == 1) return;
        p.setStatus(1);
        p.setPayDate(LocalDate.now());
        pensionPaymentMapper.updateById(p);
    }
}
