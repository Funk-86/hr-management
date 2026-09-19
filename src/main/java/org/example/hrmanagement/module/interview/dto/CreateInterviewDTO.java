package org.example.hrmanagement.module.interview.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateInterviewDTO {
    @NotNull
    private Long applicationId;
    private String difficulty;
    private Integer maxRounds;
}
