package org.example.hrmanagement.module.auth.service;

import org.example.hrmanagement.module.auth.dto.ForgotPasswordResetDTO;
import org.example.hrmanagement.module.auth.dto.ForgotPasswordSendDTO;

public interface PasswordResetService {
    void sendCode(ForgotPasswordSendDTO dto);

    void resetPassword(ForgotPasswordResetDTO dto);
}
