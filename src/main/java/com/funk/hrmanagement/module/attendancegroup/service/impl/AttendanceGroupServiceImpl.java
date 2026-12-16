package com.funk.hrmanagement.module.attendancegroup.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.funk.hrmanagement.module.holiday.entity.Holiday;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.attendancegroup.entity.AttendanceGroup;
import com.funk.hrmanagement.module.attendancegroup.entity.AttendanceGroupMember;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkSchedule;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkShift;
import com.funk.hrmanagement.module.attendancegroup.mapper.AttendanceGroupMapper;
import com.funk.hrmanagement.module.attendancegroup.mapper.AttendanceGroupMemberMapper;
import com.funk.hrmanagement.module.attendancegroup.mapper.WorkScheduleMapper;
import com.funk.hrmanagement.module.attendancegroup.mapper.WorkShiftMapper;
import com.funk.hrmanagement.module.attendancegroup.service.AttendanceGroupService;
import com.funk.hrmanagement.module.holiday.service.HolidayService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AttendanceGroupServiceImpl implements AttendanceGroupService {
    private final WorkShiftMapper shiftMapper;
    private final AttendanceGroupMapper groupMapper;
    private final AttendanceGroupMemberMapper memberMapper;
    private final WorkScheduleMapper scheduleMapper;
    private final HolidayService holidayService;

    @Override
    public List<WorkShift> listShifts() {
        return shiftMapper.selectList(new LambdaQueryWrapper<WorkShift>().orderByAsc(WorkShift::getId));
    }

    @Override
    public Long createShift(WorkShift shift) {
        if (shift.getStatus() == null) shift.setStatus(1);
        shiftMapper.insert(shift);
        return shift.getId();
    }

    @Override
    public void updateShift(Long id, WorkShift shift) {
        WorkShift old = shiftMapper.selectById(id);
        if (old == null) throw new BusinessException("班次不存在");
        old.setShiftName(shift.getShiftName());
        old.setStartTime(shift.getStartTime());
        old.setEndTime(shift.getEndTime());
        old.setStatus(shift.getStatus());
        old.setRemark(shift.getRemark());
        shiftMapper.updateById(old);
    }

    @Override
    public void deleteShift(Long id) { shiftMapper.deleteById(id); }

    @Override
    public List<AttendanceGroup> listGroups() {
        return groupMapper.selectList(new LambdaQueryWrapper<AttendanceGroup>().orderByAsc(AttendanceGroup::getId));
    }

    @Override
    public Long createGroup(AttendanceGroup group) {
        if (group.getStatus() == null) group.setStatus(1);
        groupMapper.insert(group);
        return group.getId();
    }

    @Override
    public void updateGroup(Long id, AttendanceGroup group) {
        AttendanceGroup old = groupMapper.selectById(id);
        if (old == null) throw new BusinessException("考勤组不存在");
        old.setGroupName(group.getGroupName());
        old.setDefaultShiftId(group.getDefaultShiftId());
        old.setDeptId(group.getDeptId());
        old.setStatus(group.getStatus());
        old.setRemark(group.getRemark());
        groupMapper.updateById(old);
    }

    @Override
    public void deleteGroup(Long id) {
        groupMapper.deleteById(id);
        memberMapper.delete(new LambdaQueryWrapper<AttendanceGroupMember>().eq(AttendanceGroupMember::getGroupId, id));
    }

    @Override
    @Transactional
    public void setMembers(Long groupId, List<Long> employeeIds) {
        if (groupMapper.selectById(groupId) == null) throw new BusinessException("考勤组不存在");
        memberMapper.delete(new LambdaQueryWrapper<AttendanceGroupMember>().eq(AttendanceGroupMember::getGroupId, groupId));
        if (employeeIds == null) return;
        for (Long empId : employeeIds) {
            memberMapper.delete(new LambdaQueryWrapper<AttendanceGroupMember>().eq(AttendanceGroupMember::getEmployeeId, empId));
            AttendanceGroupMember m = new AttendanceGroupMember();
            m.setGroupId(groupId);
            m.setEmployeeId(empId);
            memberMapper.insert(m);
        }
    }

    @Override
    public List<Long> listMemberIds(Long groupId) {
        return memberMapper.selectList(new LambdaQueryWrapper<AttendanceGroupMember>()
                .eq(AttendanceGroupMember::getGroupId, groupId))
                .stream().map(AttendanceGroupMember::getEmployeeId).toList();
    }

    @Override
    public List<WorkSchedule> listSchedules(Long groupId, LocalDate from, LocalDate to) {
        return scheduleMapper.selectList(new LambdaQueryWrapper<WorkSchedule>()
                .eq(WorkSchedule::getGroupId, groupId)
                .ge(from != null, WorkSchedule::getWorkDate, from)
                .le(to != null, WorkSchedule::getWorkDate, to)
                .orderByAsc(WorkSchedule::getWorkDate).orderByAsc(WorkSchedule::getId));
    }

    @Override
    public void upsertSchedule(WorkSchedule schedule) {
        WorkSchedule old = scheduleMapper.selectOne(new LambdaQueryWrapper<WorkSchedule>()
                .eq(WorkSchedule::getGroupId, schedule.getGroupId())
                .eq(WorkSchedule::getWorkDate, schedule.getWorkDate())
                .last("LIMIT 1"));
        if (old == null) {
            scheduleMapper.insert(schedule);
        } else {
            old.setDayType(schedule.getDayType());
            old.setShiftId(schedule.getShiftId());
            scheduleMapper.updateById(old);
        }
    }

    @Override
    @Transactional
    public void generateMonth(Long groupId, int year, int month) {
        AttendanceGroup g = groupMapper.selectById(groupId);
        if (g == null) throw new BusinessException("考勤组不存在");
        YearMonth ym = YearMonth.of(year, month);
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();
        // 预加载当月节假日，避免逐日查库导致体感卡顿
        var holidayOff = holidayService.listByYear(year).stream()
                .filter(h -> {
                    var d = h.getHolidayDate();
                    return d != null && !d.isBefore(from) && !d.isAfter(to);
                })
                .collect(java.util.stream.Collectors.toMap(
                        Holiday::getHolidayDate,
                        h -> !"WORKDAY".equalsIgnoreCase(h.getHolidayType()),
                        (a, b) -> a));
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            boolean off = holidayOff.containsKey(d)
                    ? Boolean.TRUE.equals(holidayOff.get(d))
                    : d.getDayOfWeek() == java.time.DayOfWeek.SATURDAY
                        || d.getDayOfWeek() == java.time.DayOfWeek.SUNDAY;
            WorkSchedule s = new WorkSchedule();
            s.setGroupId(groupId);
            s.setWorkDate(d);
            s.setDayType(off ? "OFF" : "WORK");
            s.setShiftId(off ? null : g.getDefaultShiftId());
            upsertSchedule(s);
        }
    }
}
