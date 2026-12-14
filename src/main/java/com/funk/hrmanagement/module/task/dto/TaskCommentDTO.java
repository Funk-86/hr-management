package com.funk.hrmanagement.module.task.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TaskCommentDTO {

    @NotBlank(message = "请填写意见")
    private String comment;
}
