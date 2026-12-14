package com.funk.hrmanagement.module.attendance.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.module.attendance.entity.Attendance;
import com.funk.hrmanagement.module.attendance.mapper.AttendanceMapper;
import com.funk.hrmanagement.module.attendance.service.AttendanceAbsentMarkService;
import com.funk.hrmanagement.module.attendance.service.AttendanceOffDayPunchGuard;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceAbsentMarkServiceImpl implements AttendanceAbsentMarkService {

    private static final int STATUS_ABSENT = 4;
    private static final int STATUS_LEAVE = 5;
    private static final int STATUS_FIELD = 6;
    private static final String AUTO_REMARK = "系统日结：工作日未打卡自动记缺勤";

    private final EmployeeMapper employeeMapper;
    private final AttendanceMapper attendanceMapper;
    private final AttendanceOffDayPunchGuard offDayPunchGuard;

    @Override
    public int markAbsentForYesterday() {
        return markAbsentForDate(LocalDate.now().minusDays(1));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int markAbsentForDate(LocalDate date) {
        if (date == null) {
            date = LocalDate.now().minusDays(1);
        }
        if (date.isAfter(LocalDate.now())) {
            log.info("[缺勤日结] 跳过未来日期 {}", date);
            return 0;
        }

        List<Employee> employees = employeeMapper.selectList(
                new LambdaQueryWrapper<Employee>()
                        .in(Employee::getStatus, 1, 2));
        if (employees.isEmpty()) {
            return 0;
        }

        List<Attendance> dayRecords = attendanceMapper.selectList(
                new LambdaQueryWrapper<Attendance>().eq(Attendance::getAttendDate, date));
        Map<Long, Attendance> byEmp = new HashMap<>();
        for (Attendance a : dayRecords) {
            if (a.getEmployeeId() != null) {
                byEmp.putIfAbsent(a.getEmployeeId(), a);
            }
        }

        int marked = 0;
        for (Employee emp : employees) {
            if (!isOnPayroll(emp, date)) {
                continue;
            }
            if (!shouldAttend(emp.getId(), date)) {
                continue;
            }
            Attendance existing = byEmp.get(emp.getId());
            if (existing != null) {
                Integer st = existing.getStatus();
                if (Objects.equals(st, STATUS_LEAVE) || Objects.equals(st, STATUS_FIELD)) {
                    continue;
                }
                if (existing.getCheckIn() != null) {
                    continue;
                }
                if (Objects.equals(st, STATUS_ABSENT)) {
                    continue;
                }
                existing.setStatus(STATUS_ABSENT);
                existing.setRemark(AUTO_REMARK);
                attendanceMapper.updateById(existing);
                marked++;
                continue;
            }

            Attendance row = new Attendance();
            row.setEmployeeId(emp.getId());
            row.setAttendDate(date);
            row.setStatus(STATUS_ABSENT);
            row.setRemark(AUTO_REMARK);
            attendanceMapper.insert(row);
            marked++;
        }

        log.info("[缺勤日结] date={} marked={}", date, marked);
        return marked;
    }

    /** 工作日，或休息日但已批加班（应到岗）。 */
    private boolean shouldAttend(Long employeeId, LocalDate date) {
        if (!offDayPunchGuard.isOffDayForEmployee(employeeId, date)) {
            return true;
        }
        return offDayPunchGuard.hasApprovedOvertime(employeeId, date);
    }

    private boolean isOnPayroll(Employee emp, LocalDate date) {
        if (emp.getHireDate() != null && date.isBefore(emp.getHireDate())) {
            return false;
        }
        if (emp.getLeaveDate() != null && date.isAfter(emp.getLeaveDate())) {
            return false;
        }
        return true;
    }
}
