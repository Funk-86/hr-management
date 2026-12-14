package com.funk.hrmanagement.module.auth.vo;

import lombok.Data;

@Data
public class ForgotPasswordSendResultVO {
    /** 该账号是否已设置密保问题（重置时必须答对） */
    private boolean requireSecurityQuestion;
    /** 密保问题原文；未设置时为 null */
    private String securityQuestion;
}