package com.funk.hrmanagement.module.attendancegroup.controller;

import com.funk.hrmanagement.common.exception.BusinessException;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.annotation.OperationLog;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.attendancegroup.entity.AttendanceGroup;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkSchedule;
import com.funk.hrmanagement.module.attendancegroup.entity.WorkShift;
import com.funk.hrmanagement.module.attendancegroup.service.AttendanceGroupService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Tag(name = "考勤组排班")
@RestController
@RequestMapping("/attendance-groups")
@RequiredArgsConstructor
public class AttendanceGroupController {
    private final AttendanceGroupService service;

    @GetMapping("/shifts")
    @PreAuthorize("isAuthenticated()")
    public Result<List<WorkShift>> shifts() { return Result.success(service.listShifts()); }

    @PostMapping("/shifts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    @OperationLog(module = "考勤组", value = "新增班次")
    public Result<Long> createShift(@RequestBody WorkShift shift) { return Result.success(service.createShift(shift)); }

    @PutMapping("/shifts/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> updateShift(@PathVariable Long id, @RequestBody WorkShift shift) {
        service.updateShift(id, shift); return Result.success();
    }

    @DeleteMapping("/shifts/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> deleteShift(@PathVariable Long id) { service.deleteShift(id); return Result.success(); }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public Result<List<AttendanceGroup>> groups() { return Result.success(service.listGroups()); }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Long> createGroup(@RequestBody AttendanceGroup g) { return Result.success(service.createGroup(g)); }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> updateGroup(@PathVariable Long id, @RequestBody AttendanceGroup g) {
        service.updateGroup(id, g); return Result.success();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> deleteGroup(@PathVariable Long id) { service.deleteGroup(id); return Result.success(); }

    @GetMapping("/{id}/members")
    @PreAuthorize("isAuthenticated()")
    public Result<List<Long>> members(@PathVariable Long id) { return Result.success(service.listMemberIds(id)); }

    @PutMapping("/{id}/members")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> setMembers(@PathVariable Long id, @RequestBody List<Long> employeeIds) {
        service.setMembers(id, employeeIds); return Result.success();
    }

    @GetMapping("/{id}/schedules")
    @PreAuthorize("isAuthenticated()")
    public Result<List<WorkSchedule>> schedules(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(service.listSchedules(id, from, to));
    }

    @PostMapping("/{id}/schedules")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> upsert(@PathVariable Long id, @RequestBody WorkSchedule s) {
        s.setGroupId(id); service.upsertSchedule(s); return Result.success();
    }

    @PostMapping("/{id}/schedules/generate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> generate(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        Integer year = body == null ? null : body.get("year");
        Integer month = body == null ? null : body.get("month");
        if (year == null || month == null) {
            throw new BusinessException("请指定年份和月份");
        }
        if (month < 1 || month > 12) {
            throw new BusinessException("月份无效");
        }
        service.generateMonth(id, year, month);
        return Result.success();
    }
}
