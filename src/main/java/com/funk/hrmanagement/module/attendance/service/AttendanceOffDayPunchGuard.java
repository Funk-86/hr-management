package com.funk.hrmanagement.module.attendance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.attendance.entity.OvertimeRequest;
import com.funk.hrmanagement.module.attendance.mapper.OvertimeRequestMapper;
import com.funk.hrmanagement.module.attendancegroup.entity.AttendanceGroupMember;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkSchedule;
import com.funk.hrmanagement.module.attendancegroup.mapper.AttendanceGroupMemberMapper;
import com.funk.hrmanagement.module.attendancegroup.mapper.WorkScheduleMapper;
import com.funk.hrmanagement.module.holiday.service.HolidayService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * 休息日打卡门禁：休息日/节假日须有已批准加班。
 */
@Service
@RequiredArgsConstructor
public class AttendanceOffDayPunchGuard {
    private static final int OVERTIME_APPROVED = 1;

    private final HolidayService holidayService;
    private final OvertimeRequestMapper overtimeRequestMapper;
    private final AttendanceGroupMemberMapper groupMemberMapper;
    private final WorkScheduleMapper workScheduleMapper;

    public void assertCanPunch(Long employeeId, LocalDate date) {
        if (employeeId == null || date == null) {
            return;
        }
        if (!isOffDayForEmployee(employeeId, date)) {
            return;
        }
        if (hasApprovedOvertime(employeeId, date)) {
            return;
        }
        throw new BusinessException("今天是休息日/节假日，请先申请并获批加班后再打卡");
    }

    public boolean isOffDayForEmployee(Long employeeId, LocalDate date) {
        AttendanceGroupMember member = groupMemberMapper.selectOne(
                new LambdaQueryWrapper<AttendanceGroupMember>()
                        .eq(AttendanceGroupMember::getEmployeeId, employeeId)
                        .last("LIMIT 1"));
        if (member != null && member.getGroupId() != null) {
            WorkSchedule schedule = workScheduleMapper.selectOne(
                    new LambdaQueryWrapper<WorkSchedule>()
                            .eq(WorkSchedule::getGroupId, member.getGroupId())
                            .eq(WorkSchedule::getWorkDate, date)
                            .last("LIMIT 1"));
            if (schedule != null && schedule.getDayType() != null) {
                return "OFF".equalsIgnoreCase(schedule.getDayType());
            }
        }
        return holidayService.isOffDay(date);
    }

    public boolean hasApprovedOvertime(Long employeeId, LocalDate date) {
        Long count = overtimeRequestMapper.selectCount(
                new LambdaQueryWrapper<OvertimeRequest>()
                        .eq(OvertimeRequest::getEmployeeId, employeeId)
                        .eq(OvertimeRequest::getWorkDate, date)
                        .eq(OvertimeRequest::getStatus, OVERTIME_APPROVED));
        return count != null && count > 0;
    }
}