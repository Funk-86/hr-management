package com.funk.hrmanagement.module.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.annotation.RateLimit;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.auth.dto.ForgotPasswordResetDTO;
import com.funk.hrmanagement.module.auth.dto.ForgotPasswordSendDTO;
import com.funk.hrmanagement.module.auth.service.PasswordResetService;
import com.funk.hrmanagement.module.auth.vo.ForgotPasswordSendResultVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "忘记密码")
@RestController
@RequestMapping("/auth/forgot-password")
@RequiredArgsConstructor
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    @Operation(summary = "发送邮箱验证码")
    @RateLimit(value = 5, time = 60)
    @PostMapping("/send-code")
    public Result<ForgotPasswordSendResultVO> sendCode(@Valid @RequestBody ForgotPasswordSendDTO dto) {
        return Result.success(passwordResetService.sendCode(dto));
    }

    @Operation(summary = "验证码重置密码")
    @RateLimit(value = 10, time = 60)
    @PostMapping("/reset")
    public Result<Void> reset(@Valid @RequestBody ForgotPasswordResetDTO dto) {
        passwordResetService.resetPassword(dto);
        return Result.success();
    }
}
