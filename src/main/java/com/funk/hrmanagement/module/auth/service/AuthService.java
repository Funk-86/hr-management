package com.funk.hrmanagement.module.auth.service;

import com.funk.hrmanagement.module.auth.dto.LoginDTO;
import com.funk.hrmanagement.module.auth.dto.ProfileUpdateDTO;
import com.funk.hrmanagement.module.auth.dto.RegisLoginDTO;
import com.funk.hrmanagement.module.auth.vo.LoginVO;
import com.funk.hrmanagement.module.auth.vo.ProfileUpdateVO;
import com.funk.hrmanagement.module.auth.vo.ProfileVO;
import com.funk.hrmanagement.module.auth.vo.UserInfoVO;

public interface AuthService {
    LoginVO login(LoginDTO dto);
    UserInfoVO userinfo();
    ProfileVO profile();
    ProfileUpdateVO updateProfile(ProfileUpdateDTO dto);
    void regisLogin(RegisLoginDTO dto);

    /** 校验当前登录用户密码（锁屏解锁等） */
    void verifyPassword(String password);
}
