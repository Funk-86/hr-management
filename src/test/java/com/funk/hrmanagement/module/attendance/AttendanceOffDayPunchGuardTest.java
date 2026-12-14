package com.funk.hrmanagement.module.attendance;

import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.attendance.mapper.OvertimeRequestMapper;
import com.funk.hrmanagement.module.attendance.service.AttendanceOffDayPunchGuard;
import com.funk.hrmanagement.module.attendancegroup.entity.AttendanceGroupMember;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkSchedule;
import com.funk.hrmanagement.module.attendancegroup.mapper.AttendanceGroupMemberMapper;
import com.funk.hrmanagement.module.attendancegroup.mapper.WorkScheduleMapper;
import com.funk.hrmanagement.module.holiday.service.HolidayService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttendanceOffDayPunchGuardTest {

    @Mock
    private HolidayService holidayService;
    @Mock
    private OvertimeRequestMapper overtimeRequestMapper;
    @Mock
    private AttendanceGroupMemberMapper groupMemberMapper;
    @Mock
    private WorkScheduleMapper workScheduleMapper;

    @InjectMocks
    private AttendanceOffDayPunchGuard guard;

    @Test
    void workDayAllowsPunchWithoutOvertime() {
        LocalDate day = LocalDate.of(2026, 9, 15);
        when(groupMemberMapper.selectOne(any())).thenReturn(null);
        when(holidayService.isOffDay(day)).thenReturn(false);
        assertDoesNotThrow(() -> guard.assertCanPunch(1L, day));
    }

    @Test
    void offDayBlocksWithoutApprovedOvertime() {
        LocalDate day = LocalDate.of(2026, 10, 1);
        when(groupMemberMapper.selectOne(any())).thenReturn(null);
        when(holidayService.isOffDay(day)).thenReturn(true);
        when(overtimeRequestMapper.selectCount(any())).thenReturn(0L);
        BusinessException ex = assertThrows(BusinessException.class, () -> guard.assertCanPunch(1L, day));
        assertTrue(ex.getMessage().contains("休息日"));
    }

    @Test
    void offDayAllowsWithApprovedOvertime() {
        LocalDate day = LocalDate.of(2026, 10, 1);
        when(groupMemberMapper.selectOne(any())).thenReturn(null);
        when(holidayService.isOffDay(day)).thenReturn(true);
        when(overtimeRequestMapper.selectCount(any())).thenReturn(1L);
        assertDoesNotThrow(() -> guard.assertCanPunch(1L, day));
    }

    @Test
    void scheduleOffRequiresOvertime() {
        LocalDate day = LocalDate.of(2026, 9, 20);
        AttendanceGroupMember member = new AttendanceGroupMember();
        member.setEmployeeId(1L);
        member.setGroupId(9L);
        WorkSchedule schedule = new WorkSchedule();
        schedule.setGroupId(9L);
        schedule.setWorkDate(day);
        schedule.setDayType("OFF");
        when(groupMemberMapper.selectOne(any())).thenReturn(member);
        when(workScheduleMapper.selectOne(any())).thenReturn(schedule);
        when(overtimeRequestMapper.selectCount(any())).thenReturn(0L);
        assertThrows(BusinessException.class, () -> guard.assertCanPunch(1L, day));
    }
}