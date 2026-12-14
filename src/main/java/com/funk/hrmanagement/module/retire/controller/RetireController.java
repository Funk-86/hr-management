package com.funk.hrmanagement.module.retire.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.annotation.OperationLog;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.retire.dto.RetireCreateDTO;
import com.funk.hrmanagement.module.retire.entity.PensionGrade;
import com.funk.hrmanagement.module.retire.entity.PensionPayment;
import com.funk.hrmanagement.module.retire.entity.RetireRecord;
import com.funk.hrmanagement.module.retire.service.RetireService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "退休管理")
@RestController
@RequestMapping("/retire")
@RequiredArgsConstructor
public class RetireController {
    private final RetireService retireService;

    @GetMapping("/records")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_ER','HR_COMP')")
    public Result<List<RetireRecord>> records(@RequestParam(required = false) Long employeeId) {
        return Result.success(retireService.list(employeeId));
    }

    @PostMapping("/records")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_ER')")
    @OperationLog(module = "退休", value = "发起")
    public Result<Long> create(@Valid @RequestBody RetireCreateDTO dto) {
        return Result.success(retireService.create(dto));
    }

    @PostMapping("/records/{id}/effect")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_ER')")
    public Result<Void> effect(@PathVariable Long id) {
        retireService.effectNow(id); return Result.success();
    }

    @PostMapping("/records/{id}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_ER')")
    @OperationLog(module = "退休", value = "撤销")
    public Result<Void> cancel(@PathVariable Long id) {
        retireService.cancel(id);
        return Result.success();
    }

    @PostMapping("/records/{id}/stop-pay")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    @OperationLog(module = "退休", value = "停发养老金")
    public Result<Void> stopPay(@PathVariable Long id) {
        retireService.stopPay(id);
        return Result.success();
    }

    @PostMapping("/records/{id}/resume-pay")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    @OperationLog(module = "退休", value = "恢复养老金")
    public Result<Void> resumePay(@PathVariable Long id) {
        retireService.resumePay(id);
        return Result.success();
    }

    @GetMapping("/pension-grades")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP','HR_ER')")
    public Result<List<PensionGrade>> grades() { return Result.success(retireService.listGrades()); }

    @PostMapping("/pension-grades")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    public Result<Long> saveGrade(@RequestBody PensionGrade grade) {
        return Result.success(retireService.saveGrade(grade));
    }

    @DeleteMapping("/pension-grades/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    public Result<Void> deleteGrade(@PathVariable Long id) {
        retireService.deleteGrade(id); return Result.success();
    }

    @GetMapping("/pension-payments")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP','HR_ER')")
    public Result<List<PensionPayment>> payments(@RequestParam(required = false) Long employeeId) {
        return Result.success(retireService.listPayments(employeeId));
    }

    @PostMapping("/pension-payments/generate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    public Result<Integer> generate(@RequestBody Map<String, String> body) {
        return Result.success(retireService.generateMonthPayments(body.get("payMonth")));
    }

    @PostMapping("/pension-payments/{id}/pay")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')")
    @OperationLog(module = "退休", value = "确认发放")
    public Result<Void> markPaid(@PathVariable Long id) {
        retireService.markPaymentPaid(id);
        return Result.success();
    }
}
