package com.funk.hrmanagement.module.interview.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class InterviewAlertDTO {
    @NotBlank(message = "提醒内容不能为空")
    @Size(max = 500, message = "提醒内容不能超过500字")
    private String content;
}