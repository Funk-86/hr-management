package com.funk.hrmanagement.module.salary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.common.util.SeniorityUtil;
import com.funk.hrmanagement.module.attendance.entity.Attendance;
import com.funk.hrmanagement.module.attendance.mapper.AttendanceMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.position.entity.Position;
import com.funk.hrmanagement.module.position.mapper.PositionMapper;
import com.funk.hrmanagement.module.salary.dto.AttendanceDeductRuleUpdateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryBatchGenerateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryCreateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryGenerateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryUpdateDTO;
import com.funk.hrmanagement.module.salary.entity.AttendanceDeductRule;
import com.funk.hrmanagement.module.salary.entity.Salary;
import com.funk.hrmanagement.module.salary.entity.SalaryAdjust;
import com.funk.hrmanagement.module.salary.entity.SalaryBaseDict;
import com.funk.hrmanagement.module.salary.entity.SalaryRevision;
import com.funk.hrmanagement.module.salary.entity.SalaryRewardSwitch;
import com.funk.hrmanagement.module.salary.entity.SalaryRuleLog;
import com.funk.hrmanagement.module.salary.entity.SalaryStatutoryRule;
import com.funk.hrmanagement.module.salary.entity.SeniorityGrade;
import com.funk.hrmanagement.module.salary.service.SeniorityGradeService;
import com.funk.hrmanagement.module.salary.mapper.AttendanceDeductRuleMapper;
import com.funk.hrmanagement.module.salary.mapper.SalaryAdjustMapper;
import com.funk.hrmanagement.module.salary.mapper.SalaryBaseDictMapper;
import com.funk.hrmanagement.module.salary.mapper.SalaryMapper;
import com.funk.hrmanagement.module.salary.mapper.SalaryRevisionMapper;
import com.funk.hrmanagement.module.salary.mapper.SalaryRewardSwitchMapper;
import com.funk.hrmanagement.module.salary.mapper.SalaryRuleLogMapper;
import com.funk.hrmanagement.module.salary.mapper.SalaryStatutoryRuleMapper;
import com.funk.hrmanagement.module.salary.service.SalaryService;
import com.funk.hrmanagement.module.salary.vo.AttendanceDeductRuleVO;
import com.funk.hrmanagement.module.salary.vo.SalaryBatchGenerateVO;
import com.funk.hrmanagement.module.salary.vo.SalaryPreviewVO;
import com.funk.hrmanagement.module.salary.vo.SalaryVO;
import com.funk.hrmanagement.module.task.entity.TaskAssignee;
import com.funk.hrmanagement.module.task.entity.TaskHallDeduct;
import com.funk.hrmanagement.module.task.mapper.TaskAssigneeMapper;
import com.funk.hrmanagement.module.task.mapper.TaskHallDeductMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SalaryServiceImpl implements SalaryService {

    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final int STATUS_LATE = 2;
    private static final int STATUS_ABSENT = 4;
    private static final int STATUS_LEAVE = 5;
    private static final int STATUS_FIELD = 6;

    private final SalaryMapper salaryMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final SalaryBaseDictMapper salaryBaseDictMapper;
    private final TaskAssigneeMapper taskAssigneeMapper;
    private final TaskHallDeductMapper taskHallDeductMapper;
    private final AttendanceMapper attendanceMapper;
    private final AttendanceDeductRuleMapper deductRuleMapper;
    private final SeniorityGradeService seniorityGradeService;
    private final SalaryStatutoryRuleMapper statutoryRuleMapper;
    private final SalaryRevisionMapper salaryRevisionMapper;
    private final SalaryAdjustMapper salaryAdjustMapper;
    private final SalaryRewardSwitchMapper rewardSwitchMapper;
    private final SalaryRuleLogMapper salaryRuleLogMapper;

    @Override
    public PageResult<SalaryVO> getSalaryAll(PageQuery page) {
        IPage<Salary> iPage = salaryMapper.selectPage(
                new Page<>(page.getPageNum(), page.getPageSize()),
                new LambdaQueryWrapper<Salary>().orderByDesc(Salary::getSalaryMonth));
        List<Salary> list = iPage.getRecords();
        if (list == null || list.isEmpty()) {
            return PageResult.empty();
        }

        Set<Long> employeeIds = list.stream()
                .map(Salary::getEmployeeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Employee> employeeMap = employeeIds.isEmpty()
                ? Map.of()
                : employeeMapper.selectBatchIds(employeeIds).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e));

        Set<Long> positionIds = list.stream()
                .map(Salary::getPositionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> positionNames = positionIds.isEmpty()
                ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName, (a, b) -> a));

        Set<Long> salaryIds = list.stream().map(Salary::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> pendingSalaryIds = salaryIds.isEmpty()
                ? Set.of()
                : salaryAdjustMapper.selectList(new LambdaQueryWrapper<SalaryAdjust>()
                        .in(SalaryAdjust::getSalaryId, salaryIds)
                        .eq(SalaryAdjust::getStatus, 0))
                .stream()
                .map(SalaryAdjust::getSalaryId)
                .collect(Collectors.toSet());

        List<SalaryVO> vos = list.stream().map(salary -> {
            Employee emp = salary.getEmployeeId() == null
                    ? null
                    : employeeMap.get(salary.getEmployeeId());
            // Map.of() 不允许 null key；历史薪资 position_id 可能为空
            String positionName = salary.getPositionId() == null
                    ? null
                    : positionNames.get(salary.getPositionId());
            return toSalaryVO(
                    salary,
                    emp != null ? emp.getName() : null,
                    emp != null ? emp.getEmpNo() : null,
                    positionName,
                    pendingSalaryIds.contains(salary.getId()) ? 1 : 0);
        }).collect(Collectors.toList());

        PageResult<SalaryVO> result = new PageResult<>();
        result.setRecords(vos);
        result.setTotal(iPage.getTotal());
        result.setPageNum(iPage.getCurrent());
        result.setPageSize(iPage.getSize());
        result.setPages(iPage.getPages());
        return result;
    }

    @Override
    public SalaryVO getSalaryById(Long id) {
        if (id == null) {
            throw new BusinessException("id不为空");
        }
        Salary salary = salaryMapper.selectById(id);
        if (salary == null) {
            throw new BusinessException("薪资不存在");
        }
        Employee emp = employeeMapper.selectById(salary.getEmployeeId());
        if (emp == null) {
            throw new BusinessException("员工不存在");
        }
        String positionName = null;
        if (salary.getPositionId() != null) {
            Position p = positionMapper.selectById(salary.getPositionId());
            positionName = p == null ? null : p.getPositionName();
        }
        return toSalaryVO(salary, emp.getName(), emp.getEmpNo(), positionName);
    }

    @Override
    public PageResult<SalaryVO> getMyPaidSalaries(PageQuery page, String salaryMonth) {
        Long employeeId = SecurityUtil.requireEmployeeId();
        LambdaQueryWrapper<Salary> wrapper = new LambdaQueryWrapper<Salary>()
                .eq(Salary::getEmployeeId, employeeId)
                .eq(Salary::getStatus, 1)
                .orderByDesc(Salary::getSalaryMonth);
        if (StringUtils.hasText(salaryMonth)) {
            wrapper.eq(Salary::getSalaryMonth, salaryMonth.trim());
        }
        IPage<Salary> iPage = salaryMapper.selectPage(
                new Page<>(page.getPageNum(), page.getPageSize()), wrapper);
        List<Salary> list = iPage.getRecords();
        if (list == null || list.isEmpty()) {
            return PageResult.empty();
        }
        Employee emp = employeeMapper.selectById(employeeId);
        Set<Long> positionIds = list.stream()
                .map(Salary::getPositionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> positionNames = positionIds.isEmpty()
                ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName, (a, b) -> a));

        List<SalaryVO> vos = list.stream().map(salary -> toSalaryVO(
                salary,
                emp != null ? emp.getName() : null,
                emp != null ? emp.getEmpNo() : null,
                salary.getPositionId() == null ? null : positionNames.get(salary.getPositionId())
        )).collect(Collectors.toList());

        PageResult<SalaryVO> result = new PageResult<>();
        result.setRecords(vos);
        result.setTotal(iPage.getTotal());
        result.setPageNum(iPage.getCurrent());
        result.setPageSize(iPage.getSize());
        result.setPages(iPage.getPages());
        return result;
    }

    @Override
    public List<SalaryVO> listMyPaidForExport(String salaryMonth) {
        Long employeeId = SecurityUtil.requireEmployeeId();
        LambdaQueryWrapper<Salary> wrapper = new LambdaQueryWrapper<Salary>()
                .eq(Salary::getEmployeeId, employeeId)
                .eq(Salary::getStatus, 1)
                .orderByDesc(Salary::getSalaryMonth);
        if (StringUtils.hasText(salaryMonth)) {
            wrapper.eq(Salary::getSalaryMonth, salaryMonth.trim());
        }
        List<Salary> list = salaryMapper.selectList(wrapper);
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        Employee emp = employeeMapper.selectById(employeeId);
        Set<Long> positionIds = list.stream()
                .map(Salary::getPositionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> positionNames = positionIds.isEmpty()
                ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName, (a, b) -> a));
        return list.stream().map(salary -> toSalaryVO(
                salary,
                emp != null ? emp.getName() : null,
                emp != null ? emp.getEmpNo() : null,
                salary.getPositionId() == null ? null : positionNames.get(salary.getPositionId())
        )).collect(Collectors.toList());
    }

    @Override
    public SalaryVO getMySalaryById(Long id) {
        Long employeeId = SecurityUtil.requireEmployeeId();
        SalaryVO vo = getSalaryById(id);
        if (!Objects.equals(vo.getEmployeeId(), employeeId)) {
            throw new BusinessException("无权查看该薪资条");
        }
        if (vo.getStatus() == null || vo.getStatus() != 1) {
            throw new BusinessException("仅可查看已发放的薪资条");
        }
        return vo;
    }

    @Override
    public SalaryPreviewVO previewGenerate(SalaryGenerateDTO dto) {
        Employee employee = requireEmployee(dto.getEmployeeId());
        YearMonth month = parseMonth(dto.getSalaryMonth());

        SalaryPreviewVO vo = new SalaryPreviewVO();
        vo.setEmployeeId(employee.getId());
        vo.setEmpNo(employee.getEmpNo());
        vo.setEmployeeName(employee.getName());
        vo.setSalaryMonth(month.format(MONTH_FMT));
        vo.setPositionId(employee.getPositionId());

        String tip = null;
        BigDecimal postBase = BigDecimal.ZERO;
        if (employee.getBaseSalary() != null) {
            postBase = employee.getBaseSalary();
            tip = "岗位基准=员工个人底薪（调薪生效）";
            if (employee.getPositionId() != null) {
                Position position = positionMapper.selectById(employee.getPositionId());
                vo.setPositionName(position == null ? null : position.getPositionName());
            }
        } else if (employee.getPositionId() == null) {
            tip = "员工未关联岗位，底薪按 0，请先维护岗位与底薪字典";
        } else {
            Position position = positionMapper.selectById(employee.getPositionId());
            vo.setPositionName(position == null ? null : position.getPositionName());
            SalaryBaseDict dict = salaryBaseDictMapper.selectOne(
                    new LambdaQueryWrapper<SalaryBaseDict>()
                            .eq(SalaryBaseDict::getPositionId, employee.getPositionId())
                            .eq(SalaryBaseDict::getStatus, 1)
                            .last("LIMIT 1"));
            if (dict == null || dict.getBaseSalary() == null) {
                tip = "该岗位未配置启用中的底薪字典，底薪按 0，请联系超级管理员在「字典管理-薪资字典」中维护";
            } else {
                postBase = dict.getBaseSalary();
                tip = "岗位基准=岗位底薪字典";
            }
        }

        LocalDate asOf = month.atEndOfMonth();
        int companyYears = SeniorityUtil.companyYears(employee.getHireDate(), asOf);
        int effectiveYears = SeniorityUtil.effectiveYears(
                employee.getHireDate(), employee.getSeniorityAdjustYears(), asOf);
        SeniorityGrade grade = seniorityGradeService.matchEnabled(effectiveYears);
        BigDecimal coeff = grade == null || grade.getSalaryCoeff() == null
                ? BigDecimal.ONE
                : grade.getSalaryCoeff();
        BigDecimal seniorityPay = grade == null || grade.getSeniorityPay() == null
                ? BigDecimal.ZERO
                : grade.getSeniorityPay();
        BigDecimal base = postBase.multiply(coeff).setScale(2, java.math.RoundingMode.HALF_UP);
        if (grade != null) {
            tip = (tip == null ? "" : tip + "；")
                    + "有效工龄" + effectiveYears + "年，系数" + coeff
                    + "，工龄津贴" + seniorityPay.toPlainString();
        }

        BigDecimal taskBonus = sumTaskBonus(employee.getId(), month);
        DeductCalc deductCalc = calcAttendanceDeduction(employee.getId(), month);
        BigDecimal hallDeduct = sumTaskHallDeduct(employee.getId(), month);
        boolean rewardOn = isRewardEnabled(month.format(MONTH_FMT));
        if (!rewardOn) {
            taskBonus = BigDecimal.ZERO;
            hallDeduct = BigDecimal.ZERO;
            tip = (tip == null ? "" : tip + "；") + "本月未启用奖惩，任务奖金和任务扣款按 0";
        }
        BigDecimal totalDeduct = deductCalc.total.add(hallDeduct);
        String deductDetail = deductCalc.detail;
        if (hallDeduct.compareTo(BigDecimal.ZERO) > 0) {
            String hallPart = "任务大厅扣款 " + hallDeduct.toPlainString() + " 元";
            deductDetail = StringUtils.hasText(deductDetail) ? deductDetail + "；" + hallPart : hallPart;
        }

        vo.setBaseSalary(base);
        vo.setSeniorityPay(seniorityPay);
        vo.setSeniorityYears(effectiveYears);
        vo.setCompanySeniorityYears(companyYears);
        vo.setSalaryCoeff(coeff);
        vo.setTaskBonus(taskBonus);
        vo.setBonus(taskBonus);
        vo.setDeduction(totalDeduct);
        vo.setDeductDetail(deductDetail);
        StatutoryPack statutory = calcStatutory(base, seniorityPay, taskBonus);
        vo.setSocialInsurance(statutory.social());
        vo.setHousingFund(statutory.housing());
        vo.setIncomeTax(statutory.tax());
        vo.setActualSalary(base.add(seniorityPay).add(taskBonus)
                .subtract(totalDeduct)
                .subtract(statutory.social())
                .subtract(statutory.housing())
                .subtract(statutory.tax())
                .setScale(2, RoundingMode.HALF_UP));
        if (statutory.social().add(statutory.housing()).add(statutory.tax()).compareTo(BigDecimal.ZERO) > 0) {
            tip = (tip == null ? "" : tip + "；")
                    + "社保" + statutory.social().toPlainString()
                    + "+公积金" + statutory.housing().toPlainString()
                    + "+个税" + statutory.tax().toPlainString();
        }
        String trace = "岗位标准：" + (tip == null ? "未说明" : tip)
                + "；考勤扣款：" + (StringUtils.hasText(deductDetail) ? deductDetail : "无")
                + "；任务奖金：已确认评分合计 " + taskBonus.toPlainString()
                + "；社保/公积金/个税：按人事经理维护的参数计算";
        if (trace.length() > 1000) {
            trace = trace.substring(0, 1000);
        }
        vo.setTraceDetail(trace);
        vo.setTip(tip);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SalaryBatchGenerateVO generateBatch(SalaryBatchGenerateDTO dto) {
        YearMonth month = parseMonth(dto.getSalaryMonth());
        String monthText = month.format(MONTH_FMT);
        List<Employee> employees;
        if (dto.getEmployeeIds() != null && !dto.getEmployeeIds().isEmpty()) {
            employees = employeeMapper.selectBatchIds(dto.getEmployeeIds());
        } else {
            employees = employeeMapper.selectList(
                    new LambdaQueryWrapper<Employee>().in(Employee::getStatus, 1, 2));
        }
        SalaryBatchGenerateVO result = new SalaryBatchGenerateVO();
        for (Employee emp : employees) {
            if (emp == null || emp.getId() == null) {
                continue;
            }
            try {
                Long exists = salaryMapper.selectCount(new LambdaQueryWrapper<Salary>()
                        .eq(Salary::getEmployeeId, emp.getId())
                        .eq(Salary::getSalaryMonth, monthText));
                if (exists != null && exists > 0) {
                    result.setFailed(result.getFailed() + 1);
                    result.getErrors().add(emp.getName() + "(" + emp.getEmpNo() + "): 当月已有薪资记录，已跳过");
                    continue;
                }
                SalaryGenerateDTO gen = new SalaryGenerateDTO();
                gen.setEmployeeId(emp.getId());
                gen.setSalaryMonth(monthText);
                SalaryPreviewVO preview = previewGenerate(gen);
                SalaryCreateDTO create = new SalaryCreateDTO();
                create.setEmployeeId(emp.getId());
                create.setSalaryMonth(monthText);
                create.setPositionId(preview.getPositionId());
                create.setBaseSalary(preview.getBaseSalary());
                create.setSeniorityPay(preview.getSeniorityPay());
                create.setSeniorityYears(preview.getSeniorityYears());
                create.setBonus(preview.getBonus());
                create.setDeduction(preview.getDeduction());
                create.setSocialInsurance(preview.getSocialInsurance());
                create.setHousingFund(preview.getHousingFund());
                create.setIncomeTax(preview.getIncomeTax());
                create.setRemark(preview.getDeductDetail());
                createSalary(create);
                result.setSuccess(result.getSuccess() + 1);
            } catch (Exception e) {
                result.setFailed(result.getFailed() + 1);
                result.getErrors().add((emp.getName() != null ? emp.getName() : emp.getId())
                        + ": " + e.getMessage());
            }
        }
        return result;
    }

    @Override
    public List<AttendanceDeductRuleVO> listDeductRules() {
        return deductRuleMapper.selectList(
                new LambdaQueryWrapper<AttendanceDeductRule>().orderByAsc(AttendanceDeductRule::getId)
        ).stream().map(this::toDeductRuleVO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDeductRule(Long id, AttendanceDeductRuleUpdateDTO dto) {
        assertPayrollManager();
        if (id == null) {
            throw new BusinessException("编号不能为空");
        }
        AttendanceDeductRule existing = deductRuleMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException("扣款规则不存在");
        }
        String before = "金额" + existing.getUnitAmount() + "，启用" + existing.getEnabled();
        existing.setRuleCode(dto.getRuleCode());
        existing.setUnitAmount(dto.getUnitAmount());
        existing.setEnabled(dto.getEnabled());
        existing.setRemark(dto.getRemark());
        deductRuleMapper.updateById(existing);
        writeRuleLog("DEDUCT", String.valueOf(id), before,
                "金额" + dto.getUnitAmount() + "，启用" + dto.getEnabled());
    }

    private DeductCalc calcAttendanceDeduction(Long employeeId, YearMonth month) {
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        List<Attendance> records = attendanceMapper.selectList(
                new LambdaQueryWrapper<Attendance>()
                        .eq(Attendance::getEmployeeId, employeeId)
                        .ge(Attendance::getAttendDate, start)
                        .le(Attendance::getAttendDate, end)
        );

        Map<String, AttendanceDeductRule> rules = deductRuleMapper.selectList(
                new LambdaQueryWrapper<AttendanceDeductRule>().eq(AttendanceDeductRule::getEnabled, 1)
        ).stream().collect(Collectors.toMap(AttendanceDeductRule::getRuleCode, r -> r, (a, b) -> a));

        long lateDays = records.stream().filter(a -> Objects.equals(a.getStatus(), STATUS_LATE)).count();
        long absentDays = records.stream().filter(a -> Objects.equals(a.getStatus(), STATUS_ABSENT)).count();
        long missingDays = records.stream().filter(a -> {
            Integer status = a.getStatus();
            if (Objects.equals(status, STATUS_LEAVE) || Objects.equals(status, STATUS_FIELD)) {
                return false;
            }
            return a.getCheckIn() == null || a.getCheckOut() == null;
        }).count();

        BigDecimal total = BigDecimal.ZERO;
        List<String> parts = new ArrayList<>();

        AttendanceDeductRule lateRule = rules.get("LATE");
        if (lateRule != null && lateDays > 0) {
            BigDecimal amt = nz(lateRule.getUnitAmount()).multiply(BigDecimal.valueOf(lateDays));
            total = total.add(amt);
            parts.add("迟到" + lateDays + "天×" + lateRule.getUnitAmount() + "=" + amt);
        }
        AttendanceDeductRule absentRule = rules.get("ABSENT");
        if (absentRule != null && absentDays > 0) {
            BigDecimal amt = nz(absentRule.getUnitAmount()).multiply(BigDecimal.valueOf(absentDays));
            total = total.add(amt);
            parts.add("缺勤" + absentDays + "天×" + absentRule.getUnitAmount() + "=" + amt);
        }
        AttendanceDeductRule missingRule = rules.get("MISSING_CHECK");
        if (missingRule != null && missingDays > 0) {
            BigDecimal amt = nz(missingRule.getUnitAmount()).multiply(BigDecimal.valueOf(missingDays));
            total = total.add(amt);
            parts.add("缺卡" + missingDays + "天×" + missingRule.getUnitAmount() + "=" + amt);
        }

        DeductCalc calc = new DeductCalc();
        calc.total = total;
        calc.detail = parts.isEmpty() ? "无自动扣款" : String.join("；", parts);
        return calc;
    }

    private AttendanceDeductRuleVO toDeductRuleVO(AttendanceDeductRule rule) {
        AttendanceDeductRuleVO vo = new AttendanceDeductRuleVO();
        vo.setId(rule.getId());
        vo.setRuleCode(rule.getRuleCode());
        vo.setUnitAmount(rule.getUnitAmount());
        vo.setEnabled(rule.getEnabled());
        vo.setRemark(rule.getRemark());
        return vo;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    private static class DeductCalc {
        private BigDecimal total = BigDecimal.ZERO;
        private String detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createSalary(SalaryCreateDTO dto) {
        requireEmployee(dto.getEmployeeId());
        assertUniqueMonth(dto.getEmployeeId(), dto.getSalaryMonth(), null);
        SalaryGenerateDTO gen = new SalaryGenerateDTO();
        gen.setEmployeeId(dto.getEmployeeId());
        gen.setSalaryMonth(dto.getSalaryMonth());
        SalaryPreviewVO preview = previewGenerate(gen);

        Salary salary = new Salary();
        salary.setEmployeeId(preview.getEmployeeId());
        salary.setSalaryMonth(preview.getSalaryMonth());
        salary.setPositionId(preview.getPositionId());
        salary.setBaseSalary(preview.getBaseSalary());
        salary.setSeniorityPay(nz(preview.getSeniorityPay()));
        salary.setSeniorityYears(preview.getSeniorityYears());
        salary.setTaskBonus(nz(preview.getTaskBonus()));
        salary.setBonus(nz(preview.getBonus()));
        salary.setDeduction(nz(preview.getDeduction()));
        salary.setSocialInsurance(nz(preview.getSocialInsurance()));
        salary.setHousingFund(nz(preview.getHousingFund()));
        salary.setIncomeTax(nz(preview.getIncomeTax()));
        salary.setActualSalary(nz(preview.getActualSalary()));
        salary.setStatus(0);
        salary.setLocked(1);
        salary.setVersionNo(1);
        salary.setTraceDetail(preview.getTraceDetail());
        salary.setRemark(dto.getRemark());
        salaryMapper.insert(salary);
    }

    @Override
    public void updateSalary(Long id, SalaryUpdateDTO dto) {
        if (id == null) {
            throw new BusinessException("id不为空");
        }
        Salary existing = salaryMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException("薪资记录不存在");
        }
        if (existing.getStatus() != null && existing.getStatus() == 1) {
            throw new BusinessException("已发放，无法修改");
        }
        throw new BusinessException("核算结果已锁定，不能直接改金额，请提交调整申请");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void paySalary(Long id, LocalDate payDate) {
        if (id == null) {
            throw new BusinessException("编号不能为空");
        }
        Salary salary = salaryMapper.selectById(id);
        if (salary == null) {
            throw new BusinessException("薪资不存在");
        }
        if (salary.getStatus() != null && salary.getStatus() == 1) {
            throw new BusinessException("该薪资已发放，请勿重复操作");
        }
        if (salary.getStatus() == null || salary.getStatus() != 0) {
            throw new BusinessException("当前状态无法发放");
        }
        salary.setStatus(1);
        salary.setPayDate(payDate != null ? payDate : LocalDate.now());
        salaryMapper.updateById(salary);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSalary(Long id) {
        if (id == null) {
            throw new BusinessException("编号不能为空");
        }
        Salary salary = salaryMapper.selectById(id);
        if (salary == null) {
            throw new BusinessException("薪资记录不存在");
        }
        if (!isPayrollManager()) {
            throw new BusinessException("仅人事经理可删除未发放的核算");
        }
        if (salary.getStatus() == null || salary.getStatus() != 0) {
            throw new BusinessException("仅待发放状态的薪资可删除");
        }
        salaryMapper.deleteById(id);
    }

    private BigDecimal sumTaskBonus(Long employeeId, YearMonth month) {
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.atEndOfMonth().atTime(LocalTime.MAX);
        List<TaskAssignee> list = taskAssigneeMapper.selectList(
                new LambdaQueryWrapper<TaskAssignee>()
                        .eq(TaskAssignee::getEmployeeId, employeeId)
                        .eq(TaskAssignee::getStatus, 2)
                        .eq(TaskAssignee::getProgressConfirmed, 1)
                        .isNotNull(TaskAssignee::getScoreBonus)
                        .ge(TaskAssignee::getFinishTime, start)
                        .le(TaskAssignee::getFinishTime, end));
        return list.stream()
                .map(TaskAssignee::getScoreBonus)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumTaskHallDeduct(Long employeeId, YearMonth month) {
        String deductMonth = month.format(MONTH_FMT);
        List<TaskHallDeduct> list = taskHallDeductMapper.selectList(
                new LambdaQueryWrapper<TaskHallDeduct>()
                        .eq(TaskHallDeduct::getEmployeeId, employeeId)
                        .eq(TaskHallDeduct::getDeductMonth, deductMonth));
        return list.stream()
                .map(TaskHallDeduct::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private StatutoryPack resolveStatutory(SalaryCreateDTO dto, BigDecimal base, BigDecimal seniorityPay, BigDecimal bonus) {
        if (dto.getSocialInsurance() != null || dto.getHousingFund() != null || dto.getIncomeTax() != null) {
            return new StatutoryPack(
                    nz(dto.getSocialInsurance()),
                    nz(dto.getHousingFund()),
                    nz(dto.getIncomeTax()));
        }
        return calcStatutory(base, seniorityPay, bonus);
    }

    private StatutoryPack calcStatutory(BigDecimal base, BigDecimal seniorityPay, BigDecimal bonus) {
        BigDecimal socialRate = ruleRate("SOCIAL");
        BigDecimal housingRate = ruleRate("HOUSING");
        BigDecimal taxRate = ruleRate("TAX_RATE");
        BigDecimal social = nz(base).multiply(socialRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal housing = nz(base).multiply(housingRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal taxable = nz(base).add(nz(seniorityPay)).add(nz(bonus)).subtract(social).subtract(housing);
        if (taxable.compareTo(BigDecimal.ZERO) < 0) {
            taxable = BigDecimal.ZERO;
        }
        BigDecimal tax = taxable.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
        return new StatutoryPack(social, housing, tax);
    }

    private BigDecimal ruleRate(String code) {
        SalaryStatutoryRule rule = statutoryRuleMapper.selectOne(
                new LambdaQueryWrapper<SalaryStatutoryRule>()
                        .eq(SalaryStatutoryRule::getRuleCode, code)
                        .eq(SalaryStatutoryRule::getEnabled, 1)
                        .last("LIMIT 1"));
        if (rule == null || rule.getRate() == null) {
            return BigDecimal.ZERO;
        }
        return rule.getRate();
    }

    private record StatutoryPack(BigDecimal social, BigDecimal housing, BigDecimal tax) {}

    private Employee requireEmployee(Long employeeId) {
        Employee employee = employeeMapper.selectById(employeeId);
        if (employee == null) {
            throw new BusinessException("员工不存在");
        }
        return employee;
    }

    private void assertUniqueMonth(Long employeeId, String salaryMonth, Long excludeId) {
        LambdaQueryWrapper<Salary> wrapper = new LambdaQueryWrapper<Salary>()
                .eq(Salary::getEmployeeId, employeeId)
                .eq(Salary::getSalaryMonth, salaryMonth);
        if (excludeId != null) {
            wrapper.ne(Salary::getId, excludeId);
        }
        Long count = salaryMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException("该员工该月份已有薪资记录");
        }
    }

    private YearMonth parseMonth(String salaryMonth) {
        if (!StringUtils.hasText(salaryMonth)) {
            throw new BusinessException("薪资月份不能为空");
        }
        try {
            return YearMonth.parse(salaryMonth.trim(), MONTH_FMT);
        } catch (DateTimeParseException e) {
            throw new BusinessException("薪资月份格式应为 yyyy-MM");
        }
    }

    private SalaryVO toSalaryVO(Salary salary, String employeeName, String empNo, String positionName) {
        return toSalaryVO(salary, employeeName, empNo, positionName, null);
    }

    private SalaryVO toSalaryVO(Salary salary, String employeeName, String empNo, String positionName, Integer adjustPending) {
        SalaryVO salaryVO = new SalaryVO();
        salaryVO.setId(salary.getId());
        salaryVO.setEmployeeId(salary.getEmployeeId());
        salaryVO.setBaseSalary(salary.getBaseSalary());
        salaryVO.setSeniorityPay(salary.getSeniorityPay());
        salaryVO.setSeniorityYears(salary.getSeniorityYears());
        salaryVO.setTaskBonus(salary.getTaskBonus());
        salaryVO.setActualSalary(salary.getActualSalary());
        salaryVO.setSalaryMonth(salary.getSalaryMonth());
        salaryVO.setPositionId(salary.getPositionId());
        salaryVO.setPositionName(positionName);
        salaryVO.setEmployeeName(employeeName);
        salaryVO.setEmpNo(empNo);
        salaryVO.setStatus(salary.getStatus());
        salaryVO.setPayDate(salary.getPayDate());
        salaryVO.setRemark(salary.getRemark());
        salaryVO.setBonus(salary.getBonus());
        salaryVO.setDeduction(salary.getDeduction());
        salaryVO.setSocialInsurance(salary.getSocialInsurance());
        salaryVO.setHousingFund(salary.getHousingFund());
        salaryVO.setIncomeTax(salary.getIncomeTax());
        salaryVO.setVersionNo(salary.getVersionNo());
        salaryVO.setLocked(salary.getLocked());
        salaryVO.setTraceDetail(salary.getTraceDetail());
        if (adjustPending != null) {
            salaryVO.setAdjustPending(adjustPending);
        } else {
            Long pending = salaryAdjustMapper.selectCount(new LambdaQueryWrapper<SalaryAdjust>()
                    .eq(SalaryAdjust::getSalaryId, salary.getId())
                    .eq(SalaryAdjust::getStatus, 0));
            salaryVO.setAdjustPending(pending != null && pending > 0 ? 1 : 0);
        }
        return salaryVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void requestRecalculate(Long salaryId, String reason) {
        Salary salary = requireSalary(salaryId);
        Long pending = salaryAdjustMapper.selectCount(new LambdaQueryWrapper<SalaryAdjust>()
                .eq(SalaryAdjust::getSalaryId, salaryId)
                .eq(SalaryAdjust::getStatus, 0));
        if (pending != null && pending > 0) {
            throw new BusinessException("已有待审批的调整申请");
        }
        SalaryAdjust adjust = new SalaryAdjust();
        adjust.setSalaryId(salaryId);
        adjust.setReason(reason.trim());
        adjust.setStatus(0);
        adjust.setApplicantEmpId(SecurityUtil.getEmployeeId());
        adjust.setCreatedAt(LocalDateTime.now());
        salaryAdjustMapper.insert(adjust);
        writeRuleLog("ADJUST_REQUEST", String.valueOf(salary.getId()), null, reason.trim());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveRecalculate(Long salaryId) {
        assertPayrollManager();
        SalaryAdjust adjust = requirePendingAdjust(salaryId);
        Salary existing = requireSalary(salaryId);
        if (existing.getStatus() != null && existing.getStatus() == 1) {
            throw new BusinessException("已发放薪资不能重算");
        }
        saveRevision(existing, adjust.getReason());

        SalaryGenerateDTO gen = new SalaryGenerateDTO();
        gen.setEmployeeId(existing.getEmployeeId());
        gen.setSalaryMonth(existing.getSalaryMonth());
        SalaryPreviewVO preview = previewGenerate(gen);
        int nextVersion = (existing.getVersionNo() == null ? 1 : existing.getVersionNo()) + 1;
        existing.setBaseSalary(preview.getBaseSalary());
        existing.setSeniorityPay(nz(preview.getSeniorityPay()));
        existing.setSeniorityYears(preview.getSeniorityYears());
        existing.setTaskBonus(nz(preview.getTaskBonus()));
        existing.setBonus(nz(preview.getBonus()));
        existing.setDeduction(nz(preview.getDeduction()));
        existing.setSocialInsurance(nz(preview.getSocialInsurance()));
        existing.setHousingFund(nz(preview.getHousingFund()));
        existing.setIncomeTax(nz(preview.getIncomeTax()));
        existing.setActualSalary(nz(preview.getActualSalary()));
        existing.setTraceDetail(preview.getTraceDetail());
        existing.setVersionNo(nextVersion);
        existing.setLocked(1);
        salaryMapper.updateById(existing);

        adjust.setStatus(1);
        adjust.setApproverEmpId(SecurityUtil.getEmployeeId());
        adjust.setDecidedAt(LocalDateTime.now());
        salaryAdjustMapper.updateById(adjust);
        writeRuleLog("ADJUST_APPROVE", String.valueOf(salaryId), "版本" + (nextVersion - 1), "版本" + nextVersion);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectRecalculate(Long salaryId, String reason) {
        assertPayrollManager();
        SalaryAdjust adjust = requirePendingAdjust(salaryId);
        adjust.setStatus(2);
        adjust.setApproverEmpId(SecurityUtil.getEmployeeId());
        adjust.setDecidedAt(LocalDateTime.now());
        salaryAdjustMapper.updateById(adjust);
        writeRuleLog("ADJUST_REJECT", String.valueOf(salaryId), adjust.getReason(), reason);
    }

    @Override
    public Integer getRewardEnabled(String salaryMonth) {
        return isRewardEnabled(salaryMonth) ? 1 : 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setRewardEnabled(String salaryMonth, boolean enabled) {
        assertPayrollManager();
        YearMonth.parse(salaryMonth.trim(), MONTH_FMT);
        String month = salaryMonth.trim();
        SalaryRewardSwitch existing = rewardSwitchMapper.selectById(month);
        int before = existing == null || existing.getEnabled() == null ? 1 : existing.getEnabled();
        SalaryRewardSwitch row = existing == null ? new SalaryRewardSwitch() : existing;
        row.setSalaryMonth(month);
        row.setEnabled(enabled ? 1 : 0);
        row.setUpdatedBy(SecurityUtil.getEmployeeId());
        row.setUpdatedAt(LocalDateTime.now());
        if (existing == null) {
            rewardSwitchMapper.insert(row);
        } else {
            rewardSwitchMapper.updateById(row);
        }
        writeRuleLog("REWARD_SWITCH", month, String.valueOf(before), enabled ? "1" : "0");
    }

    @Override
    public List<SalaryStatutoryRule> listStatutoryRules() {
        return statutoryRuleMapper.selectList(
                new LambdaQueryWrapper<SalaryStatutoryRule>().orderByAsc(SalaryStatutoryRule::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatutoryRate(String ruleCode, BigDecimal rate) {
        assertPayrollManager();
        SalaryStatutoryRule rule = statutoryRuleMapper.selectOne(
                new LambdaQueryWrapper<SalaryStatutoryRule>()
                        .eq(SalaryStatutoryRule::getRuleCode, ruleCode)
                        .last("LIMIT 1"));
        if (rule == null) {
            throw new BusinessException("扣款参数不存在");
        }
        if (rate == null) {
            throw new BusinessException("比例不能为空");
        }
        String before = rule.getRate() == null ? "0" : rule.getRate().toPlainString();
        rule.setRate(rate);
        statutoryRuleMapper.updateById(rule);
        writeRuleLog("STATUTORY", ruleCode, before, rate.toPlainString());
    }

    private void saveRevision(Salary existing, String reason) {
        SalaryRevision revision = new SalaryRevision();
        revision.setSalaryId(existing.getId());
        revision.setVersionNo(existing.getVersionNo() == null ? 1 : existing.getVersionNo());
        revision.setBaseSalary(nz(existing.getBaseSalary()));
        revision.setSeniorityPay(nz(existing.getSeniorityPay()));
        revision.setTaskBonus(nz(existing.getTaskBonus()));
        revision.setBonus(nz(existing.getBonus()));
        revision.setDeduction(nz(existing.getDeduction()));
        revision.setSocialInsurance(nz(existing.getSocialInsurance()));
        revision.setHousingFund(nz(existing.getHousingFund()));
        revision.setIncomeTax(nz(existing.getIncomeTax()));
        revision.setActualSalary(nz(existing.getActualSalary()));
        revision.setTraceDetail(existing.getTraceDetail());
        revision.setReason(reason);
        revision.setOperatorEmpId(SecurityUtil.getEmployeeId());
        revision.setCreatedAt(LocalDateTime.now());
        salaryRevisionMapper.insert(revision);
    }

    private SalaryAdjust requirePendingAdjust(Long salaryId) {
        SalaryAdjust adjust = salaryAdjustMapper.selectOne(new LambdaQueryWrapper<SalaryAdjust>()
                .eq(SalaryAdjust::getSalaryId, salaryId)
                .eq(SalaryAdjust::getStatus, 0)
                .orderByDesc(SalaryAdjust::getId)
                .last("LIMIT 1"));
        if (adjust == null) {
            throw new BusinessException("没有待审批的调整申请");
        }
        return adjust;
    }

    private Salary requireSalary(Long id) {
        if (id == null) {
            throw new BusinessException("编号不能为空");
        }
        Salary salary = salaryMapper.selectById(id);
        if (salary == null) {
            throw new BusinessException("薪资记录不存在");
        }
        return salary;
    }

    private boolean isRewardEnabled(String salaryMonth) {
        SalaryRewardSwitch row = rewardSwitchMapper.selectById(salaryMonth);
        return row == null || row.getEnabled() == null || row.getEnabled() == 1;
    }

    private boolean isPayrollManager() {
        return SecurityUtil.hasAnyRole("SUPER_ADMIN", "HR_ADMIN");
    }

    private void assertPayrollManager() {
        if (!isPayrollManager()) {
            throw new BusinessException("岗位工资、奖惩规则和扣款参数仅人事经理可维护");
        }
    }

    private void writeRuleLog(String type, String key, String before, String after) {
        SalaryRuleLog log = new SalaryRuleLog();
        log.setBizType(type);
        log.setBizKey(key);
        log.setBeforeText(before);
        log.setAfterText(after);
        log.setOperatorEmpId(SecurityUtil.getEmployeeId());
        log.setCreatedAt(LocalDateTime.now());
        salaryRuleLogMapper.insert(log);
    }
}
