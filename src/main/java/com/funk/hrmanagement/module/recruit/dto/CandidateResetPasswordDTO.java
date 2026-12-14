package com.funk.hrmanagement.module.recruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CandidateResetPasswordDTO {
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度至少 6 位")
    private String password;
}