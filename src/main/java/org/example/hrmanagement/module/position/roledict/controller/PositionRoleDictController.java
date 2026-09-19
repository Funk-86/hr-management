package org.example.hrmanagement.module.position.roledict.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.annotation.OperationLog;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.position.roledict.dto.PositionRoleDictSaveDTO;
import org.example.hrmanagement.module.position.roledict.service.PositionRoleDictService;
import org.example.hrmanagement.module.position.roledict.vo.PositionRoleDictVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "岗位角色字典")
@RestController
@RequestMapping("/dict/position-role")
@RequiredArgsConstructor
public class PositionRoleDictController {

    private final PositionRoleDictService positionRoleDictService;

    @Operation(summary = "岗位角色字典列表")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_COMP','HR_ER')")
    @GetMapping
    public Result<List<PositionRoleDictVO>> list() {
        return Result.success(positionRoleDictService.list());
    }

    @Operation(summary = "新增岗位角色映射")
    @OperationLog(module = "字典管理", value = "新增岗位角色字典")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PostMapping
    public Result<Void> save(@Valid @RequestBody PositionRoleDictSaveDTO dto) {
        positionRoleDictService.save(dto);
        return Result.success();
    }

    @Operation(summary = "修改岗位角色映射")
    @OperationLog(module = "字典管理", value = "修改岗位角色字典")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody PositionRoleDictSaveDTO dto) {
        positionRoleDictService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除岗位角色映射")
    @OperationLog(module = "字典管理", value = "删除岗位角色字典")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        positionRoleDictService.delete(id);
        return Result.success();
    }
}
