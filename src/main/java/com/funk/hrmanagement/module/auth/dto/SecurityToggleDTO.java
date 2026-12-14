package com.funk.hrmanagement.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SecurityToggleDTO {
    /**
     * 手机已绑 | 邮箱已绑 | 密保问题 | 多因子认证
     */
    @NotBlank
    private String field;
    @NotNull
    private Boolean enabled;

    /** 关闭 MFA 或密保时，当前密码与 MFA 验证码至少填一项 */
    private String password;

    private String mfaCode;
}
