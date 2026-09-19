package org.example.hrmanagement.module.salary.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.annotation.OperationLog;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.salary.dto.SeniorityGradeSaveDTO;
import org.example.hrmanagement.module.salary.service.SeniorityGradeService;
import org.example.hrmanagement.module.salary.vo.SeniorityGradeVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "工龄薪档")
@RestController
@RequestMapping("/salary/seniority-grades")
@RequiredArgsConstructor
public class SeniorityGradeController {

    private final SeniorityGradeService seniorityGradeService;

    @Operation(summary = "工龄薪档列表")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    @GetMapping
    public Result<List<SeniorityGradeVO>> list() {
        return Result.success(seniorityGradeService.list());
    }

    @Operation(summary = "新增工龄薪档")
    @OperationLog(module = "工龄薪档", value = "新增")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody SeniorityGradeSaveDTO dto) {
        return Result.success(seniorityGradeService.create(dto));
    }

    @Operation(summary = "更新工龄薪档")
    @OperationLog(module = "工龄薪档", value = "更新")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SeniorityGradeSaveDTO dto) {
        seniorityGradeService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除工龄薪档")
    @OperationLog(module = "工龄薪档", value = "删除")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        seniorityGradeService.delete(id);
        return Result.success();
    }
}
