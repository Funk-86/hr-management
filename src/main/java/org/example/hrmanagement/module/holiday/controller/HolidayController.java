package org.example.hrmanagement.module.holiday.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.annotation.OperationLog;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.holiday.dto.HolidaySaveDTO;
import org.example.hrmanagement.module.holiday.entity.Holiday;
import org.example.hrmanagement.module.holiday.service.HolidayService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "节假日日历")
@RestController
@RequestMapping("/holidays")
@RequiredArgsConstructor
public class HolidayController {
    private final HolidayService holidayService;

    @Operation(summary = "按年查询")
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public Result<List<Holiday>> list(@RequestParam(required = false) Integer year) {
        return Result.success(holidayService.listByYear(year));
    }

    @Operation(summary = "新增")
    @OperationLog(module = "节假日", value = "新增")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody HolidaySaveDTO dto) {
        return Result.success(holidayService.create(dto));
    }

    @Operation(summary = "更新")
    @OperationLog(module = "节假日", value = "更新")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody HolidaySaveDTO dto) {
        holidayService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除")
    @OperationLog(module = "节假日", value = "删除")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        holidayService.delete(id);
        return Result.success();
    }
}
