package com.funk.hrmanagement.module.recruit.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ApplicationDecisionDTO {
    /** 通过 / 淘汰 */
    @NotBlank
    private String decision;
}
