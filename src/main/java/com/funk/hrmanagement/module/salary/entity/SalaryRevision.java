package com.funk.hrmanagement.module.salary.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("hr_salary_revision")
public class SalaryRevision {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long salaryId;
    private Integer versionNo;
    private BigDecimal baseSalary;
    private BigDecimal seniorityPay;
    private BigDecimal taskBonus;
    private BigDecimal bonus;
    private BigDecimal deduction;
    private BigDecimal socialInsurance;
    private BigDecimal housingFund;
    private BigDecimal incomeTax;
    private BigDecimal actualSalary;
    private String traceDetail;
    private String reason;
    private Long operatorEmpId;
    private LocalDateTime createdAt;
}
