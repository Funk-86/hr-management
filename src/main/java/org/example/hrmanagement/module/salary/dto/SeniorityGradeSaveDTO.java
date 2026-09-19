package org.example.hrmanagement.module.salary.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SeniorityGradeSaveDTO {
    @NotNull
    private Integer minYears;
    @NotNull
    private Integer maxYears;
    @NotNull
    @DecimalMin("0")
    private BigDecimal seniorityPay;
    @NotNull
    @DecimalMin("0")
    private BigDecimal salaryCoeff;
    private Integer status = 1;
    private String remark;
}
