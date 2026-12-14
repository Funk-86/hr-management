package com.funk.hrmanagement.module.auth.service;

import com.funk.hrmanagement.module.auth.dto.ForgotPasswordResetDTO;
import com.funk.hrmanagement.module.auth.dto.ForgotPasswordSendDTO;
import com.funk.hrmanagement.module.auth.vo.ForgotPasswordSendResultVO;

public interface PasswordResetService {
    ForgotPasswordSendResultVO sendCode(ForgotPasswordSendDTO dto);

    void resetPassword(ForgotPasswordResetDTO dto);
}
