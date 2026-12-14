package com.funk.hrmanagement.module.attendancegroup.service;

import com.funk.hrmanagement.module.attendancegroup.entity.AttendanceGroup;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkSchedule;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkShift;

import java.time.LocalDate;
import java.util.List;

public interface AttendanceGroupService {
    List<WorkShift> listShifts();
    Long createShift(WorkShift shift);
    void updateShift(Long id, WorkShift shift);
    void deleteShift(Long id);

    List<AttendanceGroup> listGroups();
    Long createGroup(AttendanceGroup group);
    void updateGroup(Long id, AttendanceGroup group);
    void deleteGroup(Long id);
    void setMembers(Long groupId, List<Long> employeeIds);
    List<Long> listMemberIds(Long groupId);

    List<WorkSchedule> listSchedules(Long groupId, LocalDate from, LocalDate to);
    void upsertSchedule(WorkSchedule schedule);
    void generateMonth(Long groupId, int year, int month);
}
