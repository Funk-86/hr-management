package com.funk.hrmanagement.module.salary.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

@Data
public class SalaryBatchGenerateDTO {

    /** 月份格式：yyyy-MM */
    @NotBlank(message = "salary month required")
    private String salaryMonth;

    /** 空=核算月内有在职日期的员工（含已离职、已退休） */
    private List<Long> employeeIds;
}
