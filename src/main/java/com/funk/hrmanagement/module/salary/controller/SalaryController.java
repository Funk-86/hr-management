package com.funk.hrmanagement.module.salary.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import com.funk.hrmanagement.common.annotation.OperationLog;
import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.excel.ExcelExportHelper;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.salary.dto.AttendanceDeductRuleUpdateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryBatchGenerateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryCreateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryGenerateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryAdjustDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryUpdateDTO;
import com.funk.hrmanagement.module.salary.entity.SalaryStatutoryRule;
import com.funk.hrmanagement.module.salary.excel.SalaryMineExportRow;
import com.funk.hrmanagement.module.salary.service.SalaryService;
import com.funk.hrmanagement.module.salary.vo.AttendanceDeductRuleVO;
import com.funk.hrmanagement.module.salary.vo.SalaryBatchGenerateVO;
import com.funk.hrmanagement.module.salary.vo.SalaryPreviewVO;
import com.funk.hrmanagement.module.salary.vo.SalaryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Tag(name = "薪资管理")
@RestController
@RequestMapping("/salary")
public class SalaryController {
    @Autowired
    private SalaryService salaryService;

    @Operation(summary = "我的已发放薪资条")
    @PreAuthorize("hasAuthority('feat.salary.self')")
    @GetMapping("/mine")
    public Result<PageResult<SalaryVO>> getMySalaries(
            @Valid PageQuery page,
            @RequestParam(required = false) String salaryMonth) {
        return Result.success(salaryService.getMyPaidSalaries(page, salaryMonth));
    }

    @Operation(summary = "我的薪资条详情")
    @PreAuthorize("hasAuthority('feat.salary.self')")
    @GetMapping("/mine/{id}")
    public Result<SalaryVO> getMySalaryById(@PathVariable Long id) {
        return Result.success(salaryService.getMySalaryById(id));
    }

    @Operation(summary = "导出我的薪资条 Excel")
    @OperationLog(module = "薪资", value = "导出我的薪资条")
    @PreAuthorize("hasAuthority('feat.salary.self')")
    @GetMapping("/mine/export")
    public void exportMySalaries(
            HttpServletResponse response,
            @RequestParam(required = false) String salaryMonth) {
        List<SalaryVO> list = salaryService.listMyPaidForExport(salaryMonth);
        List<SalaryMineExportRow> rows = list.stream().map(this::toMineExportRow).toList();
        ExcelExportHelper.write(response, "我的薪资条.xlsx", "薪资", SalaryMineExportRow.class, rows);
    }

    private SalaryMineExportRow toMineExportRow(SalaryVO vo) {
        SalaryMineExportRow row = new SalaryMineExportRow();
        row.setSalaryMonth(vo.getSalaryMonth());
        row.setEmpNo(vo.getEmpNo());
        row.setEmployeeName(vo.getEmployeeName());
        row.setPositionName(vo.getPositionName());
        row.setBaseSalary(vo.getBaseSalary());
        row.setTaskBonus(vo.getTaskBonus());
        row.setBonus(vo.getBonus());
        row.setDeduction(vo.getDeduction());
        row.setActualSalary(vo.getActualSalary());
        row.setPayDate(vo.getPayDate() == null ? null : vo.getPayDate().toString());
        row.setRemark(vo.getRemark());
        return row;
    }

    @Operation(summary = "考勤扣款规则列表")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @GetMapping("/deduct-rules")
    public Result<List<AttendanceDeductRuleVO>> listDeductRules() {
        return Result.success(salaryService.listDeductRules());
    }

    @Operation(summary = "更新考勤扣款规则")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PutMapping("/deduct-rules/{id}")
    public Result<Void> updateDeductRule(
            @PathVariable Long id,
            @Valid @RequestBody AttendanceDeductRuleUpdateDTO dto) {
        salaryService.updateDeductRule(id, dto);
        return Result.success();
    }

    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @GetMapping()
    public Result<PageResult<SalaryVO>> getSalaryAll(@Valid PageQuery page){
        return Result.success(salaryService.getSalaryAll(page));
    }

    @Operation(summary = "按员工+月份预计算底薪与任务奖金")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PostMapping("/preview")
    public Result<SalaryPreviewVO> preview(@Valid @RequestBody SalaryGenerateDTO dto) {
        return Result.success(salaryService.previewGenerate(dto));
    }

    @Operation(summary = "批量按预览逻辑生成薪资（已存在当月则跳过）")
    @OperationLog(module = "薪资管理", value = "批量生成薪资")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PostMapping("/generate-batch")
    public Result<SalaryBatchGenerateVO> generateBatch(@Valid @RequestBody SalaryBatchGenerateDTO dto) {
        return Result.success(salaryService.generateBatch(dto));
    }

    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @GetMapping("/{id}")
    public Result<SalaryVO> getSalaryById(@PathVariable Long id){
        return Result.success(salaryService.getSalaryById(id));
    }

    @OperationLog(module = "薪资管理", value = "创建薪资")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PostMapping()
    public Result<Void> createSalary(@Valid @RequestBody SalaryCreateDTO dto){
        salaryService.createSalary(dto);
        return Result.success();
    }

    @Operation(summary = "本月奖惩是否启用")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @GetMapping("/reward-switch")
    public Result<Map<String, Integer>> rewardSwitch(@RequestParam String salaryMonth) {
        return Result.success(Map.of("enabled", salaryService.getRewardEnabled(salaryMonth)));
    }

    @Operation(summary = "设置本月奖惩开关（人事经理）")
    @OperationLog(module = "薪资管理", value = "奖惩开关")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PutMapping("/reward-switch")
    public Result<Void> setRewardSwitch(@RequestBody Map<String, Object> body) {
        String month = String.valueOf(body.get("salaryMonth"));
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"))
                || "1".equals(String.valueOf(body.get("enabled")))
                || Integer.valueOf(1).equals(body.get("enabled"));
        salaryService.setRewardEnabled(month, enabled);
        return Result.success();
    }

    @Operation(summary = "社保公积金个税参数")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @GetMapping("/statutory-rules")
    public Result<List<SalaryStatutoryRule>> statutoryRules() {
        return Result.success(salaryService.listStatutoryRules());
    }

    @Operation(summary = "修改扣款比例（人事经理）")
    @OperationLog(module = "薪资管理", value = "修改扣款参数")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PutMapping("/statutory-rules/{code}")
    public Result<Void> updateStatutory(@PathVariable String code, @RequestBody Map<String, BigDecimal> body) {
        salaryService.updateStatutoryRate(code, body.get("rate"));
        return Result.success();
    }

    @Operation(summary = "申请按规则重算")
    @OperationLog(module = "薪资管理", value = "申请重算")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PostMapping("/{id}/adjust")
    public Result<Void> requestAdjust(@PathVariable Long id, @Valid @RequestBody SalaryAdjustDTO dto) {
        salaryService.requestRecalculate(id, dto.getReason());
        return Result.success();
    }

    @Operation(summary = "审批通过并生成新版本")
    @OperationLog(module = "薪资管理", value = "同意重算")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PostMapping("/{id}/adjust/approve")
    public Result<Void> approveAdjust(@PathVariable Long id) {
        salaryService.approveRecalculate(id);
        return Result.success();
    }

    @Operation(summary = "驳回重算申请")
    @OperationLog(module = "薪资管理", value = "驳回重算")
    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PostMapping("/{id}/adjust/reject")
    public Result<Void> rejectAdjust(@PathVariable Long id, @Valid @RequestBody SalaryAdjustDTO dto) {
        salaryService.rejectRecalculate(id, dto.getReason());
        return Result.success();
    }

    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PutMapping("/{id}")
    public Result<Void> updateSalary(@PathVariable Long id,@Valid @RequestBody SalaryUpdateDTO dto){
        salaryService.updateSalary(id, dto);
        return Result.success();
    }

    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @PutMapping("/{id}/pay")
    public Result<Void> paySalary(@PathVariable Long id,@Valid @RequestParam(required = false) LocalDate payDate){
        salaryService.paySalary(id, payDate);
        return Result.success();
    }

    @PreAuthorize("hasAuthority('feat.salary.manage')")
    @DeleteMapping("/{id}")
    public Result<Void> deleteSalary(@PathVariable Long id){
        salaryService.deleteSalary(id);
        return Result.success();
    }
}
