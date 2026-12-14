package com.funk.hrmanagement.module.salary.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SalaryPreviewVO {
    private Long employeeId;
    private String empNo;
    private String employeeName;
    private String salaryMonth;
    private Long positionId;
    private String positionName;
    private BigDecimal baseSalary;
    private BigDecimal seniorityPay;
    private Integer seniorityYears;
    private Integer companySeniorityYears;
    private BigDecimal salaryCoeff;
    private BigDecimal taskBonus;
    private BigDecimal bonus;
    private BigDecimal deduction;
    private BigDecimal socialInsurance;
    private BigDecimal housingFund;
    private BigDecimal incomeTax;
    private BigDecimal actualSalary;
    /** 提示：如未配置底薪字典 */
    private String tip;
    /** 自动扣款明细说明 */
    private String deductDetail;
    /** 工资条金额来源 */
    private String traceDetail;
}
