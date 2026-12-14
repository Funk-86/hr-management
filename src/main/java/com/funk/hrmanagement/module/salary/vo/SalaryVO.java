package com.funk.hrmanagement.module.salary.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class SalaryVO {
    private Long id;
    private Long employeeId;
    private String empNo;
    private String employeeName;
    private String salaryMonth;
    private Long positionId;
    private String positionName;
    private BigDecimal baseSalary;
    /** 工龄津贴 */
    private BigDecimal seniorityPay;
    /** 发薪时有效工龄 */
    private Integer seniorityYears;
    /** 任务评分奖金汇总 */
    private BigDecimal taskBonus;
    private BigDecimal bonus;
    private BigDecimal deduction;
    private BigDecimal socialInsurance;
    private BigDecimal housingFund;
    private BigDecimal incomeTax;
    private BigDecimal actualSalary;
    private Integer status;
    private LocalDate payDate;
    private String remark;
    private Integer versionNo;
    private Integer locked;
    private String traceDetail;
    /** 1 表示有待审批的重算申请 */
    private Integer adjustPending;
}
