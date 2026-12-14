package com.funk.hrmanagement.module.recruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class JobPostCreateDTO {
    @NotBlank
    private String title;
    private String jdText;
    @NotNull(message = "请选择关联组织岗位")
    private Long positionId;
    private String status;
}
