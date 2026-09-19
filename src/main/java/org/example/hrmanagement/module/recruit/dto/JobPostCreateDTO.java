package org.example.hrmanagement.module.recruit.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class JobPostCreateDTO {
    @NotBlank
    private String title;
    private String jdText;
    private String status;
}
