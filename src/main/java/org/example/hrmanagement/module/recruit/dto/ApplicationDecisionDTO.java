package org.example.hrmanagement.module.recruit.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ApplicationDecisionDTO {
    /** PASSED / REJECTED */
    @NotBlank
    private String decision;
}
