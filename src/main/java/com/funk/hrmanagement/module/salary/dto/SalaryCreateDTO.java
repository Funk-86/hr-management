package com.funk.hrmanagement.module.salary.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SalaryCreateDTO {
    @NotNull(message = "员工id不为空")
    private Long employeeId;
    @NotBlank(message = "薪资月份不为空")
    private String salaryMonth;
    @NotNull(message = "基础工资不为空")
    private BigDecimal baseSalary;
    /** 工龄津贴（可选，默认 0） */
    private BigDecimal seniorityPay;
    /** 有效工龄快照 */
    private Integer seniorityYears;
    /** 任务评分奖金汇总（可选，默认 0） */
    private BigDecimal taskBonus;
    private BigDecimal bonus;
    private BigDecimal deduction;
    /** 个人社保（可选，缺省按规则计算） */
    private BigDecimal socialInsurance;
    /** 住房公积金（可选，缺省按规则计算） */
    private BigDecimal housingFund;
    /** 个人所得税（可选，缺省按规则计算） */
    private BigDecimal incomeTax;
    private Long positionId;
    private String remark;
}
