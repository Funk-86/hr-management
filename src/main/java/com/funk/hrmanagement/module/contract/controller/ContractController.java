package com.funk.hrmanagement.module.contract.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.annotation.OperationLog;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.contract.dto.ContractRenewDTO;
import com.funk.hrmanagement.module.contract.dto.ContractSaveDTO;
import com.funk.hrmanagement.module.contract.entity.ContractRenew;
import com.funk.hrmanagement.module.contract.entity.HrContract;
import com.funk.hrmanagement.module.contract.service.ContractService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER')")
    @OperationLog(module = "合同", value = "发起续签")
    public Result<Long> renew(@PathVariable Long id, @Valid @RequestBody ContractRenewDTO dto) {
        return Result.success(contractService.startRenew(id, dto));
    }

    @GetMapping("/renews")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER')")
    public Result<List<ContractRenew>> listRenews(@RequestParam(required = false) Long contractId) {
        return Result.success(contractService.listRenews(contractId));
    }

    @PostMapping("/renews/{id}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER')")
    @OperationLog(module = "合同", value = "撤销续签")
    public Result<Void> cancelRenew(@PathVariable Long id) {
        contractService.cancelRenew(id);
        return Result.success();
    }

    @PostMapping("/renews/{id}/effect")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER')")
    @OperationLog(module = "合同", value = "续签立即生效")
    public Result<Void> effectRenew(@PathVariable Long id) {
        contractService.effectRenewNow(id);
        return Result.success();
    }
}
