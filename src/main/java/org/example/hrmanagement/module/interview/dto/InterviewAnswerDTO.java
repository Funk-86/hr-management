package org.example.hrmanagement.module.interview.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class InterviewAnswerDTO {
    @NotBlank
    private String content;
}
