package com.funk.hrmanagement.module.auth.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.annotation.RateLimit;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.auth.dto.LoginDTO;
import com.funk.hrmanagement.module.auth.dto.ProfileUpdateDTO;
import com.funk.hrmanagement.module.auth.dto.RegisLoginDTO;
import com.funk.hrmanagement.module.auth.dto.VerifyPasswordDTO;
import com.funk.hrmanagement.module.auth.service.AuthService;
import com.funk.hrmanagement.module.auth.vo.LoginVO;
import com.funk.hrmanagement.module.auth.vo.ProfileUpdateVO;
import com.funk.hrmanagement.module.auth.vo.ProfileVO;
import com.funk.hrmanagement.module.auth.vo.UserInfoVO;
import org.springframework.web.bind.annotation.*;

@Tag(name = "认证")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class LoginController {
    private final AuthService authService;

    @RateLimit(value = 5, time = 60)
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto){
        return Result.success(authService.login(dto));
    }

    @GetMapping("/userinfo")
    public Result<UserInfoVO> userinfo(){
        return Result.success(authService.userinfo());
    }

    @GetMapping("/profile")
    public Result<ProfileVO> profile() {
        return Result.success(authService.profile());
    }

    @PutMapping("/profile")
    public Result<ProfileUpdateVO> updateProfile(@Valid @RequestBody ProfileUpdateDTO dto) {
        return Result.success(authService.updateProfile(dto));
    }

    @PostMapping("/regis")
    public Result<Void> regisLogin(@Valid @RequestBody RegisLoginDTO dto){
        authService.regisLogin(dto);
        return Result.success();
    }

    @RateLimit(value = 10, time = 60)
    @PostMapping("/verify-password")
    public Result<Void> verifyPassword(@Valid @RequestBody VerifyPasswordDTO dto) {
        authService.verifyPassword(dto.getPassword());
        return Result.success();
    }
}
