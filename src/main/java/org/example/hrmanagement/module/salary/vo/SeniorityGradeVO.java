package org.example.hrmanagement.module.salary.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SeniorityGradeVO {
    private Long id;
    private Integer minYears;
    private Integer maxYears;
    private BigDecimal seniorityPay;
    private BigDecimal salaryCoeff;
    private Integer status;
    private String remark;
}
