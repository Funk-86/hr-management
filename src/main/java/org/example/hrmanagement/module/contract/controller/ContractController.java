package org.example.hrmanagement.module.contract.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.annotation.OperationLog;
import org.example.hrmanagement.common.result.PageResult;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.contract.dto.ContractRenewDTO;
import org.example.hrmanagement.module.contract.dto.ContractSaveDTO;
import org.example.hrmanagement.module.contract.entity.HrContract;
import org.example.hrmanagement.module.contract.service.ContractService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "合同主数据")
@RestController
@RequestMapping("/contracts")
@RequiredArgsConstructor
public class ContractController {
    private final ContractService contractService;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER')")
    public Result<PageResult<HrContract>> page(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(contractService.page(employeeId, status, pageNum, pageSize));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    @OperationLog(module = "合同", value = "新增")
    public Result<Long> create(@Valid @RequestBody ContractSaveDTO dto) {
        return Result.success(contractService.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ContractSaveDTO dto) {
        contractService.update(id, dto); return Result.success();
    }

    @PostMapping("/{id}/renew")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')")
    @OperationLog(module = "合同", value = "发起续签")
    public Result<Long> renew(@PathVariable Long id, @Valid @RequestBody ContractRenewDTO dto) {
        return Result.success(contractService.startRenew(id, dto));
    }
}
