package com.funk.hrmanagement.module.salary.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SalaryAdjustDTO {

    @NotBlank(message = "请填写调整原因")
    private String reason;
}
