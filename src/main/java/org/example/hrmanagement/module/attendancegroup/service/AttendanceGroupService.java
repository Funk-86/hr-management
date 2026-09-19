package org.example.hrmanagement.module.attendancegroup.service;

import org.example.hrmanagement.module.attendancegroup.entity.AttendanceGroup;
import org.example.hrmanagement.module.attendancegroup.entity.WorkSchedule;
import org.example.hrmanagement.module.attendancegroup.entity.WorkShift;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
