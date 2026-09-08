package org.example.hrmanagement.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisLoginDTO {
    @NotBlank(message = "用户名不能为空")
    private String oldPassword;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度需为 6-64 位")
    private String newPassword;

    @NotBlank(message = "再次输入密码不能为空")
    private String confirmPassword;
}
