package com.funk.hrmanagement.module.attendance.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.common.security.EmployeeDataScope;
import com.funk.hrmanagement.module.attendance.dto.AttendanceAdvanceQueryDTO;
import com.funk.hrmanagement.module.attendance.dto.AttendanceAppealCreateDTO;
import com.funk.hrmanagement.module.attendance.dto.FieldWorkCreateDTO;
import com.funk.hrmanagement.module.attendance.dto.OvertimeCreateDTO;
import com.funk.hrmanagement.module.attendance.entity.Attendance;
import com.funk.hrmanagement.module.attendance.entity.AttendanceAppeal;
import com.funk.hrmanagement.module.attendance.entity.FieldWorkRequest;
import com.funk.hrmanagement.module.attendance.entity.OvertimeRequest;
import com.funk.hrmanagement.module.attendance.mapper.AttendanceAppealMapper;
import com.funk.hrmanagement.module.attendance.mapper.AttendanceMapper;
import com.funk.hrmanagement.module.attendance.mapper.FieldWorkRequestMapper;
import com.funk.hrmanagement.module.attendance.mapper.OvertimeRequestMapper;
import com.funk.hrmanagement.module.attendance.entity.CompLeaveBalance;
import com.funk.hrmanagement.module.attendance.mapper.CompLeaveBalanceMapper;
import com.funk.hrmanagement.module.attendance.service.AttendanceAdvanceService;
import com.funk.hrmanagement.module.workflow.constant.WfBizType;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import com.funk.hrmanagement.module.workflow.vo.WfProgressVO;
import org.springframework.context.annotation.Lazy;
import com.funk.hrmanagement.module.attendance.vo.AttendanceAppealVO;
import com.funk.hrmanagement.module.attendance.vo.FieldWorkRequestVO;
import com.funk.hrmanagement.module.attendance.vo.OvertimeRequestVO;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AttendanceAdvanceServiceImpl implements AttendanceAdvanceService {

    private static final int STATUS_FIELD = 6;
    private static final int DATE_WINDOW_DAYS = 31;

    private final OvertimeRequestMapper overtimeRequestMapper;
    private final AttendanceAppealMapper appealMapper;
    private final FieldWorkRequestMapper fieldWorkRequestMapper;
    private final AttendanceMapper attendanceMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeDataScope employeeDataScope;
    private final CompLeaveBalanceMapper compLeaveBalanceMapper;

    @org.springframework.beans.factory.annotation.Autowired
    @Lazy
    private WorkflowService workflowService;

    private static final int OVERTIME_FUTURE_DAYS = 60;
    private static final int OVERTIME_MAX_SPAN_DAYS = 14;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createOvertime(OvertimeCreateDTO dto) {
        Long employeeId = SecurityUtil.requireEmployeeId();
        LocalDate startDate = dto.getWorkDate();
        LocalDate endDate = dto.getWorkDateEnd() == null ? startDate : dto.getWorkDateEnd();
        if (endDate.isBefore(startDate)) {
            throw new BusinessException("结束日期不能早于开始日期");
        }
        long span = java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (span > OVERTIME_MAX_SPAN_DAYS) {
            throw new BusinessException("单次最多申请 " + OVERTIME_MAX_SPAN_DAYS + " 天加班");
        }
        if (!dto.getEndTime().isAfter(dto.getStartTime())) {
            throw new BusinessException("结束时间必须晚于开始时间");
        }
        BigDecimal hours = dto.getHours();
        if (hours == null || hours.compareTo(BigDecimal.ZERO) <= 0) {
            hours = calcHours(dto.getStartTime(), dto.getEndTime());
        }
        String compensate = dto.getCompensateType() == null || dto.getCompensateType().isBlank()
                ? "PAY" : dto.getCompensateType().toUpperCase();
        if (!"PAY".equals(compensate) && !"LEAVE".equals(compensate)) {
            throw new BusinessException("补偿方式仅支持 PAY/LEAVE");
        }

        int created = 0;
        for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
            assertOvertimeDateInRange(d);
            Long pending = overtimeRequestMapper.selectCount(
                    new LambdaQueryWrapper<OvertimeRequest>()
                            .eq(OvertimeRequest::getEmployeeId, employeeId)
                            .eq(OvertimeRequest::getWorkDate, d)
                            .eq(OvertimeRequest::getStatus, 0));
            if (pending != null && pending > 0) {
                throw new BusinessException(d + " 已有待审加班申请，请勿重复提交");
            }
            OvertimeRequest req = new OvertimeRequest();
            req.setEmployeeId(employeeId);
            req.setWorkDate(d);
            req.setStartTime(dto.getStartTime());
            req.setEndTime(dto.getEndTime());
            req.setHours(hours);
            req.setCompensateType(compensate);
            req.setPayRate("PAY".equals(compensate) ? new BigDecimal("1.5") : null);
            req.setReason(dto.getReason());
            req.setStatus(0);
            overtimeRequestMapper.insert(req);
            workflowService.startTwoLevel(WfBizType.OVERTIME, req.getId(), employeeId, "HR_ER");
            created++;
        }
        if (created == 0) {
            throw new BusinessException("未创建任何加班申请");
        }
    }

    private BigDecimal calcHours(LocalTime start, LocalTime end) {
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes <= 0) {
            throw new BusinessException("加班时长不合法");
        }
        return BigDecimal.valueOf(minutes)
                .divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP);
    }

    /** 加班允许过去31天至未来60天（便于节假日提前申请） */
    private void assertOvertimeDateInRange(LocalDate date) {
        if (date == null) {
            throw new BusinessException("日期不能为空");
        }
        LocalDate today = LocalDate.now();
        LocalDate min = today.minusDays(DATE_WINDOW_DAYS);
        LocalDate max = today.plusDays(OVERTIME_FUTURE_DAYS);
        if (date.isBefore(min) || date.isAfter(max)) {
            throw new BusinessException(
                    "加班日期仅允许过去" + DATE_WINDOW_DAYS + "天至未来" + OVERTIME_FUTURE_DAYS + "天");
        }
    }

    @Override
    public PageResult<OvertimeRequestVO> listOvertime(AttendanceAdvanceQueryDTO query) {
        LambdaQueryWrapper<OvertimeRequest> wrapper = new LambdaQueryWrapper<>();
        applyScope(wrapper, OvertimeRequest::getEmployeeId);
        applyAdvanceFilters(wrapper, query, OvertimeRequest::getStatus,
                OvertimeRequest::getWorkDate, OvertimeRequest::getWorkDate);
        wrapper.orderByDesc(OvertimeRequest::getCreatedAt, OvertimeRequest::getId);
        IPage<OvertimeRequest> iPage = overtimeRequestMapper.selectPage(
                new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return toPage(iPage, list -> {
            Map<Long, String> names = loadEmpNames(list.stream().map(OvertimeRequest::getEmployeeId).collect(Collectors.toSet()));
            Map<Long, WfProgressVO> progress = workflowService.describeCurrentBatch(
                    WfBizType.OVERTIME, list.stream().map(OvertimeRequest::getId).collect(Collectors.toSet()));
            return list.stream().map(r -> {
                OvertimeRequestVO vo = new OvertimeRequestVO();
                vo.setId(r.getId());
                vo.setEmployeeId(r.getEmployeeId());
                vo.setEmployeeName(names.get(r.getEmployeeId()));
                vo.setWorkDate(r.getWorkDate());
                vo.setStartTime(r.getStartTime());
                vo.setEndTime(r.getEndTime());
                vo.setHours(r.getHours());
                vo.setCompensateType(r.getCompensateType());
                vo.setPayRate(r.getPayRate());
                vo.setReason(r.getReason());
                vo.setStatus(r.getStatus());
                vo.setApproveTime(r.getApproveTime());
                vo.setApproveRemark(r.getApproveRemark());
                fillProgress(WfBizType.OVERTIME, r.getId(), progress,
                        vo::setCurrentNodeLabel, vo::setCurrentAssigneeHint, vo::setActionableByMe);
                if (progress.containsKey(r.getId())) vo.setCurrentTaskId(progress.get(r.getId()).getTaskId());
                vo.setCancellableByMe(Integer.valueOf(0).equals(r.getStatus()) && cancellableByMe(r.getEmployeeId()));
                return vo;
            }).toList();
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveOvertime(Long id, String remark) {
        workflowService.approveCurrent(WfBizType.OVERTIME, id, true, remark);
    }


    private void fillProgress(String bizType, Long bizId, Map<Long, WfProgressVO> progress,
                              java.util.function.Consumer<String> nodeLabel,
                              java.util.function.Consumer<String> hint,
                              java.util.function.Consumer<Boolean> actionable) {
        WfProgressVO p = progress.get(bizId);
        if (p == null) {
            return;
        }
        nodeLabel.accept(p.getNodeLabel());
        hint.accept(p.getAssigneeHint());
        actionable.accept(Boolean.TRUE.equals(p.getActionableByMe()));
    }

    /**
     * 加班审批仅标注已有考勤台账行；不得在无打卡时凭空造正常日。
     * 休息日打卡门禁看加班申请状态，不看考勤行。
     */
    private void writeOvertimeAttendance(OvertimeRequest req) {
        String note = "加班已通过#" + req.getId() + "，" + req.getHours() + "小时";
        Attendance existing = attendanceMapper.selectOne(
                new LambdaQueryWrapper<Attendance>()
                        .eq(Attendance::getEmployeeId, req.getEmployeeId())
                        .eq(Attendance::getAttendDate, req.getWorkDate())
                        .last("LIMIT 1"));
        if (existing == null) {
            return;
        }
        existing.setRemark(mergeRemark(existing.getRemark(), note));
        attendanceMapper.updateById(existing);
    }

    @Override
    public void rejectOvertime(Long id, String remark) {
        workflowService.approveCurrent(WfBizType.OVERTIME, id, false, remark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOvertime(Long id) {
        OvertimeRequest req = loadPending(overtimeRequestMapper.selectById(id));
        assertOwner(req.getEmployeeId());
        workflowService.cancelFlow(WfBizType.OVERTIME, id);
        int changed = overtimeRequestMapper.update(null, new LambdaUpdateWrapper<OvertimeRequest>()
                .eq(OvertimeRequest::getId, id).eq(OvertimeRequest::getStatus, 0)
                .set(OvertimeRequest::getStatus, 3).set(OvertimeRequest::getApproveTime, LocalDateTime.now()));
        if (changed != 1) throw new BusinessException("申请已处理");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createAppeal(AttendanceAppealCreateDTO dto) {
        Long employeeId = SecurityUtil.requireEmployeeId();
        assertDateInRange(dto.getAttendDate());
        Long pending = appealMapper.selectCount(
                new LambdaQueryWrapper<AttendanceAppeal>()
                        .eq(AttendanceAppeal::getEmployeeId, employeeId)
                        .eq(AttendanceAppeal::getAttendDate, dto.getAttendDate())
                        .eq(AttendanceAppeal::getStatus, 0));
        if (pending != null && pending > 0) {
            throw new BusinessException("该日已有待审补卡申请，请勿重复提交");
        }
        AttendanceAppeal appeal = new AttendanceAppeal();
        appeal.setEmployeeId(employeeId);
        appeal.setAttendDate(dto.getAttendDate());
        appeal.setAttendanceId(dto.getAttendanceId());
        appeal.setFromStatus(dto.getFromStatus());
        appeal.setToStatus(dto.getToStatus());
        appeal.setCheckIn(dto.getCheckIn());
        appeal.setCheckOut(dto.getCheckOut());
        appeal.setReason(dto.getReason());
        appeal.setStatus(0);
        appealMapper.insert(appeal);
        workflowService.startTwoLevel(WfBizType.MAKEUP, appeal.getId(), employeeId, "HR_ER");
    }

    @Override
    public PageResult<AttendanceAppealVO> listAppeals(AttendanceAdvanceQueryDTO query) {
        LambdaQueryWrapper<AttendanceAppeal> wrapper = new LambdaQueryWrapper<>();
        applyScope(wrapper, AttendanceAppeal::getEmployeeId);
        applyAdvanceFilters(wrapper, query, AttendanceAppeal::getStatus,
                AttendanceAppeal::getAttendDate, AttendanceAppeal::getAttendDate);
        wrapper.orderByDesc(AttendanceAppeal::getCreatedAt, AttendanceAppeal::getId);
        IPage<AttendanceAppeal> iPage = appealMapper.selectPage(
                new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return toPage(iPage, list -> {
            Map<Long, String> names = loadEmpNames(list.stream().map(AttendanceAppeal::getEmployeeId).collect(Collectors.toSet()));
            Map<Long, WfProgressVO> progress = workflowService.describeCurrentBatch(
                    WfBizType.MAKEUP, list.stream().map(AttendanceAppeal::getId).collect(Collectors.toSet()));
            return list.stream().map(r -> {
                AttendanceAppealVO vo = new AttendanceAppealVO();
                vo.setId(r.getId());
                vo.setEmployeeId(r.getEmployeeId());
                vo.setEmployeeName(names.get(r.getEmployeeId()));
                vo.setAttendDate(r.getAttendDate());
                vo.setAttendanceId(r.getAttendanceId());
                vo.setFromStatus(r.getFromStatus());
                vo.setToStatus(r.getToStatus());
                vo.setCheckIn(r.getCheckIn());
                vo.setCheckOut(r.getCheckOut());
                vo.setReason(r.getReason());
                vo.setStatus(r.getStatus());
                vo.setApproveTime(r.getApproveTime());
                vo.setApproveRemark(r.getApproveRemark());
                fillProgress(WfBizType.MAKEUP, r.getId(), progress,
                        vo::setCurrentNodeLabel, vo::setCurrentAssigneeHint, vo::setActionableByMe);
                if (progress.containsKey(r.getId())) vo.setCurrentTaskId(progress.get(r.getId()).getTaskId());
                vo.setCancellableByMe(Integer.valueOf(0).equals(r.getStatus()) && cancellableByMe(r.getEmployeeId()));
                return vo;
            }).toList();
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveAppeal(Long id, String remark) {
        workflowService.approveCurrent(WfBizType.MAKEUP, id, true, remark);
    }

    @Override
    public void rejectAppeal(Long id, String remark) {
        workflowService.approveCurrent(WfBizType.MAKEUP, id, false, remark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAppeal(Long id) {
        AttendanceAppeal appeal = loadPending(appealMapper.selectById(id));
        assertOwner(appeal.getEmployeeId());
        workflowService.cancelFlow(WfBizType.MAKEUP, id);
        int changed = appealMapper.update(null, new LambdaUpdateWrapper<AttendanceAppeal>()
                .eq(AttendanceAppeal::getId, id).eq(AttendanceAppeal::getStatus, 0)
                .set(AttendanceAppeal::getStatus, 3).set(AttendanceAppeal::getApproveTime, LocalDateTime.now()));
        if (changed != 1) throw new BusinessException("申请已处理");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createFieldWork(FieldWorkCreateDTO dto) {
        Long employeeId = SecurityUtil.requireEmployeeId();
        assertFieldWorkDate(dto.getWorkDate());
        Long duplicate = fieldWorkRequestMapper.selectCount(
                new LambdaQueryWrapper<FieldWorkRequest>()
                        .eq(FieldWorkRequest::getEmployeeId, employeeId)
                        .eq(FieldWorkRequest::getWorkDate, dto.getWorkDate())
                        .in(FieldWorkRequest::getStatus, 0, 1));
        if (duplicate != null && duplicate > 0) {
            throw new BusinessException("该日已有外勤申请，请勿重复提交");
        }
        FieldWorkRequest req = new FieldWorkRequest();
        req.setEmployeeId(employeeId);
        req.setWorkDate(dto.getWorkDate());
        req.setLocation(dto.getLocation());
        req.setReason(dto.getReason());
        req.setStatus(0);
        fieldWorkRequestMapper.insert(req);
        workflowService.startTwoLevel(WfBizType.FIELD, req.getId(), employeeId, "HR_ER");
    }

    @Override
    public PageResult<FieldWorkRequestVO> listFieldWork(AttendanceAdvanceQueryDTO query) {
        LambdaQueryWrapper<FieldWorkRequest> wrapper = new LambdaQueryWrapper<>();
        applyScope(wrapper, FieldWorkRequest::getEmployeeId);
        applyAdvanceFilters(wrapper, query, FieldWorkRequest::getStatus,
                FieldWorkRequest::getWorkDate, FieldWorkRequest::getWorkDate);
        wrapper.orderByDesc(FieldWorkRequest::getCreatedAt, FieldWorkRequest::getId);
        IPage<FieldWorkRequest> iPage = fieldWorkRequestMapper.selectPage(
                new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return toPage(iPage, list -> {
            Map<Long, String> names = loadEmpNames(list.stream().map(FieldWorkRequest::getEmployeeId).collect(Collectors.toSet()));
            Map<Long, WfProgressVO> progress = workflowService.describeCurrentBatch(
                    WfBizType.FIELD, list.stream().map(FieldWorkRequest::getId).collect(Collectors.toSet()));
            return list.stream().map(r -> {
                FieldWorkRequestVO vo = new FieldWorkRequestVO();
                vo.setId(r.getId());
                vo.setEmployeeId(r.getEmployeeId());
                vo.setEmployeeName(names.get(r.getEmployeeId()));
                vo.setWorkDate(r.getWorkDate());
                vo.setLocation(r.getLocation());
                vo.setReason(r.getReason());
                vo.setStatus(r.getStatus());
                vo.setApproveTime(r.getApproveTime());
                vo.setApproveRemark(r.getApproveRemark());
                fillProgress(WfBizType.FIELD, r.getId(), progress,
                        vo::setCurrentNodeLabel, vo::setCurrentAssigneeHint, vo::setActionableByMe);
                if (progress.containsKey(r.getId())) vo.setCurrentTaskId(progress.get(r.getId()).getTaskId());
                vo.setCancellableByMe(Integer.valueOf(0).equals(r.getStatus()) && cancellableByMe(r.getEmployeeId()));
                return vo;
            }).toList();
        });
    }

    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveFieldWork(Long id, String remark) {
        workflowService.approveCurrent(WfBizType.FIELD, id, true, remark);
    }

    @Override
    public void rejectFieldWork(Long id, String remark) {
        workflowService.approveCurrent(WfBizType.FIELD, id, false, remark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelFieldWork(Long id) {
        FieldWorkRequest req = loadPending(fieldWorkRequestMapper.selectById(id));
        assertOwner(req.getEmployeeId());
        workflowService.cancelFlow(WfBizType.FIELD, id);
        int changed = fieldWorkRequestMapper.update(null, new LambdaUpdateWrapper<FieldWorkRequest>()
                .eq(FieldWorkRequest::getId, id).eq(FieldWorkRequest::getStatus, 0)
                .set(FieldWorkRequest::getStatus, 3).set(FieldWorkRequest::getApproveTime, LocalDateTime.now()));
        if (changed != 1) throw new BusinessException("申请已处理");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onOvertimeApproved(Long bizId, String remark) {
        OvertimeRequest req = overtimeRequestMapper.selectById(bizId);
        if (req == null || req.getStatus() == null || req.getStatus() != 0) {
            throw new BusinessException("申请已处理或已撤销");
        }
        fillApprove(req::setApproverId, req::setApproveTime, req::setApproveRemark, req::setStatus, 1, remark);
        int claimed = overtimeRequestMapper.update(null, new LambdaUpdateWrapper<OvertimeRequest>()
                .eq(OvertimeRequest::getId, req.getId())
                .eq(OvertimeRequest::getStatus, 0)
                .set(OvertimeRequest::getStatus, 1)
                .set(OvertimeRequest::getApproverId, req.getApproverId())
                .set(OvertimeRequest::getApproveTime, req.getApproveTime())
                .set(OvertimeRequest::getApproveRemark, req.getApproveRemark()));
        if (claimed != 1) {
            throw new BusinessException("申请已处理或已撤销");
        }
        writeOvertimeAttendance(req);
        if ("LEAVE".equalsIgnoreCase(req.getCompensateType()) && req.getHours() != null) {
            CompLeaveBalance bal = compLeaveBalanceMapper.selectOne(
                    new LambdaQueryWrapper<CompLeaveBalance>()
                            .eq(CompLeaveBalance::getEmployeeId, req.getEmployeeId())
                            .last("LIMIT 1"));
            if (bal == null) {
                bal = new CompLeaveBalance();
                bal.setEmployeeId(req.getEmployeeId());
                bal.setHours(req.getHours());
                bal.setUpdatedAt(LocalDateTime.now());
                compLeaveBalanceMapper.insert(bal);
            } else {
                BigDecimal current = bal.getHours() == null ? BigDecimal.ZERO : bal.getHours();
                BigDecimal next = current.add(req.getHours());
                int rows = compLeaveBalanceMapper.update(null, new LambdaUpdateWrapper<CompLeaveBalance>()
                        .eq(CompLeaveBalance::getId, bal.getId())
                        .eq(bal.getHours() != null, CompLeaveBalance::getHours, bal.getHours())
                        .isNull(bal.getHours() == null, CompLeaveBalance::getHours)
                        .set(CompLeaveBalance::getHours, next)
                        .set(CompLeaveBalance::getUpdatedAt, LocalDateTime.now()));
                if (rows != 1) {
                    throw new BusinessException("调休额度已变化，请重试");
                }
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onOvertimeRejected(Long bizId, String remark) {
        OvertimeRequest req = overtimeRequestMapper.selectById(bizId);
        if (req == null || req.getStatus() == null || req.getStatus() != 0) {
            throw new BusinessException("申请已处理或已撤销");
        }
        fillApprove(req::setApproverId, req::setApproveTime, req::setApproveRemark, req::setStatus, 2, remark);
        overtimeRequestMapper.updateById(req);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onMakeupApproved(Long bizId, String remark) {
        AttendanceAppeal appeal = appealMapper.selectById(bizId);
        if (appeal == null || appeal.getStatus() == null || appeal.getStatus() != 0) {
            throw new BusinessException("申请已处理或已撤销");
        }
        fillApprove(appeal::setApproverId, appeal::setApproveTime, appeal::setApproveRemark, appeal::setStatus, 1, remark);
        appealMapper.updateById(appeal);
        Attendance existing = null;
        if (appeal.getAttendanceId() != null) {
            existing = attendanceMapper.selectById(appeal.getAttendanceId());
        }
        if (existing == null) {
            existing = attendanceMapper.selectOne(
                    new LambdaQueryWrapper<Attendance>()
                            .eq(Attendance::getEmployeeId, appeal.getEmployeeId())
                            .eq(Attendance::getAttendDate, appeal.getAttendDate())
                            .last("LIMIT 1"));
        }
        String attRemark = "补卡单#" + appeal.getId();
        if (existing != null) {
            existing.setStatus(appeal.getToStatus());
            if (appeal.getCheckIn() != null) {
                existing.setCheckIn(appeal.getCheckIn());
            }
            if (appeal.getCheckOut() != null) {
                existing.setCheckOut(appeal.getCheckOut());
            }
            existing.setRemark(attRemark);
            attendanceMapper.updateById(existing);
        } else {
            Attendance attendance = new Attendance();
            attendance.setEmployeeId(appeal.getEmployeeId());
            attendance.setAttendDate(appeal.getAttendDate());
            attendance.setStatus(appeal.getToStatus());
            attendance.setCheckIn(appeal.getCheckIn());
            attendance.setCheckOut(appeal.getCheckOut());
            attendance.setRemark(attRemark);
            attendanceMapper.insert(attendance);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onMakeupRejected(Long bizId, String remark) {
        AttendanceAppeal appeal = appealMapper.selectById(bizId);
        if (appeal == null || appeal.getStatus() == null || appeal.getStatus() != 0) {
            throw new BusinessException("申请已处理或已撤销");
        }
        fillApprove(appeal::setApproverId, appeal::setApproveTime, appeal::setApproveRemark, appeal::setStatus, 2, remark);
        appealMapper.updateById(appeal);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onFieldApproved(Long bizId, String remark) {
        FieldWorkRequest req = fieldWorkRequestMapper.selectById(bizId);
        if (req == null || req.getStatus() == null || req.getStatus() != 0) {
            throw new BusinessException("申请已处理或已撤销");
        }
        fillApprove(req::setApproverId, req::setApproveTime, req::setApproveRemark, req::setStatus, 1, remark);
        fieldWorkRequestMapper.updateById(req);
        Attendance existing = attendanceMapper.selectOne(
                new LambdaQueryWrapper<Attendance>()
                        .eq(Attendance::getEmployeeId, req.getEmployeeId())
                        .eq(Attendance::getAttendDate, req.getWorkDate())
                        .last("LIMIT 1"));
        String attRemark = "外勤单#" + req.getId() + " " + req.getLocation();
        if (existing != null) {
            existing.setStatus(STATUS_FIELD);
            existing.setRemark(attRemark);
            attendanceMapper.updateById(existing);
        } else {
            Attendance attendance = new Attendance();
            attendance.setEmployeeId(req.getEmployeeId());
            attendance.setAttendDate(req.getWorkDate());
            attendance.setStatus(STATUS_FIELD);
            attendance.setRemark(attRemark);
            attendanceMapper.insert(attendance);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onFieldRejected(Long bizId, String remark) {
        FieldWorkRequest req = fieldWorkRequestMapper.selectById(bizId);
        if (req == null || req.getStatus() == null || req.getStatus() != 0) {
            throw new BusinessException("申请已处理或已撤销");
        }
        fillApprove(req::setApproverId, req::setApproveTime, req::setApproveRemark, req::setStatus, 2, remark);
        fieldWorkRequestMapper.updateById(req);
    }

    private void assertFieldWorkDate(LocalDate date) {
        if (date == null) {
            throw new BusinessException("外勤日期不能为空");
        }
        LocalDate today = LocalDate.now();
        LocalDate min = today.minusDays(DATE_WINDOW_DAYS);
        LocalDate max = today.plusDays(OVERTIME_FUTURE_DAYS);
        if (date.isBefore(min) || date.isAfter(max)) {
            throw new BusinessException("外勤日期仅允许过去" + DATE_WINDOW_DAYS + "天至未来" + OVERTIME_FUTURE_DAYS + "天");
        }
    }

    private void assertDateInRange(LocalDate date) {
        if (date == null) {
            throw new BusinessException("日期不能为空");
        }
        LocalDate today = LocalDate.now();
        LocalDate min = today.minusDays(DATE_WINDOW_DAYS);
        if (date.isAfter(today) || date.isBefore(min)) {
            throw new BusinessException("仅允许今天及过去" + DATE_WINDOW_DAYS + "天内的申请");
        }
    }

    private static String mergeRemark(String old, String note) {
        if (!StringUtils.hasText(old)) {
            return note;
        }
        if (old.contains(note)) {
            return old;
        }
        return old + "；" + note;
    }

    private <T> void applyAdvanceFilters(
            LambdaQueryWrapper<T> wrapper,
            AttendanceAdvanceQueryDTO query,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, Integer> statusCol,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, LocalDate> fromCol,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, LocalDate> toCol) {
        if (query.getStatus() != null) {
            wrapper.eq(statusCol, query.getStatus());
        }
        if (query.getDateFrom() != null) {
            wrapper.ge(fromCol, query.getDateFrom());
        }
        if (query.getDateTo() != null) {
            wrapper.le(toCol, query.getDateTo());
        }
    }

    private <T> T loadPending(T entity) {
        if (entity == null) {
            throw new BusinessException("申请不存在");
        }
        Integer status;
        if (entity instanceof OvertimeRequest r) {
            status = r.getStatus();
        } else if (entity instanceof AttendanceAppeal r) {
            status = r.getStatus();
        } else if (entity instanceof FieldWorkRequest r) {
            status = r.getStatus();
        } else {
            throw new BusinessException("申请不存在");
        }
        if (status == null || status != 0) {
            throw new BusinessException("该申请已处理，无法再次处理");
        }
        return entity;
    }

    private void fillApprove(
            java.util.function.Consumer<Long> setApprover,
            java.util.function.Consumer<LocalDateTime> setTime,
            java.util.function.Consumer<String> setRemark,
            java.util.function.Consumer<Integer> setStatus,
            int status,
            String remark) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Long userId = null;
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser) {
            userId = loginUser.getUserId();
        }
        setApprover.accept(userId);
        setTime.accept(LocalDateTime.now());
        setRemark.accept(remark);
        setStatus.accept(status);
    }

    private void assertOwner(Long employeeId) {
        if (!Objects.equals(employeeId, SecurityUtil.requireEmployeeId())) {
            throw new BusinessException("只能撤销本人申请");
        }
    }

    private Boolean cancellableByMe(Long applicantEmpId) {
        Long me = SecurityUtil.getEmployeeId();
        return me != null && Objects.equals(me, applicantEmpId);
    }

    private <T> void applyScope(LambdaQueryWrapper<T> wrapper,
                                com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, Long> col) {
        if (SecurityUtil.hasRole("EMPLOYEE") && !SecurityUtil.isManagerUp()) {
            wrapper.eq(col, SecurityUtil.requireEmployeeId());
            return;
        }
        if (SecurityUtil.isHrStaff()) {
            return;
        }
        List<Long> empIds = employeeMapper.selectList(
                new LambdaQueryWrapper<Employee>().in(Employee::getDeptId, employeeDataScope.managedDepartments())
        ).stream().map(Employee::getId).toList();
        if (empIds.isEmpty()) {
            wrapper.eq(col, -1L);
            return;
        }
        wrapper.in(col, empIds);
    }

    private Map<Long, String> loadEmpNames(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return employeeMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName));
    }

    private <E, V> PageResult<V> toPage(IPage<E> iPage, Function<List<E>, List<V>> mapper) {
        List<E> records = iPage.getRecords();
        if (records == null || records.isEmpty()) {
            return PageResult.of(iPage, List.of());
        }
        return PageResult.of(iPage, mapper.apply(records));
    }
}
