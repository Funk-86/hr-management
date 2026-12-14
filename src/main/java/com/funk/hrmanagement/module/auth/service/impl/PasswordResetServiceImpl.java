package com.funk.hrmanagement.module.auth.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.mail.MailService;
import com.funk.hrmanagement.module.auth.dto.ForgotPasswordResetDTO;
import com.funk.hrmanagement.module.auth.dto.ForgotPasswordSendDTO;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.entity.UserSetting;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.auth.mapper.UserSettingMapper;
import com.funk.hrmanagement.module.auth.service.PasswordResetService;
import com.funk.hrmanagement.module.auth.vo.ForgotPasswordSendResultVO;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final long CODE_TTL_SECONDS = 600;
    private static final long RESEND_INTERVAL_SECONDS = 60;
    private static final int MAX_CODE_FAILURES = 5;

    private final EmployeeMapper employeeMapper;
    private final UserMapper userMapper;
    private final UserSettingMapper userSettingMapper;
    private final MailService mailService;
    private final PasswordEncoder passwordEncoder;

    private final Cache<String, CodeEntry> codeStore = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofSeconds(CODE_TTL_SECONDS))
            .build();
    private final SecureRandom random = new SecureRandom();

    @Override
    public ForgotPasswordSendResultVO sendCode(ForgotPasswordSendDTO dto) {
        String email = dto.getEmail().trim().toLowerCase(Locale.ROOT);
        User user = findUserByEmail(email);
        if (user == null) {
            throw new BusinessException("该邮箱未绑定系统账号");
        }

        CodeEntry existing = codeStore.getIfPresent(email);
        long now = Instant.now().getEpochSecond();
        if (existing != null && now - existing.sentAt < RESEND_INTERVAL_SECONDS) {
            throw new BusinessException("发送过于频繁，请稍后再试");
        }

        String code = String.format("%06d", random.nextInt(1_000_000));
        codeStore.put(email, new CodeEntry(code, now, user.getId()));

        mailService.sendText(
                email,
                "【人和云枢】密码重置验证码",
                "您正在重置登录密码，验证码为：" + code + "\n\n"
                        + "有效期 10 分钟。如非本人操作，请忽略本邮件。");
        log.info("密码重置验证码已发送 email={}, userId={}", email, user.getId());

        ForgotPasswordSendResultVO vo = new ForgotPasswordSendResultVO();
        UserSetting setting = loadSetting(user.getId());
        if (hasSecurityQuestion(setting)) {
            vo.setRequireSecurityQuestion(true);
            vo.setSecurityQuestion(setting.getSecurityQuestion());
        } else {
            vo.setRequireSecurityQuestion(false);
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(ForgotPasswordResetDTO dto) {
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new BusinessException("两次密码不一致");
        }
        if (dto.getNewPassword().length() < 6) {
            throw new BusinessException("密码长度不能少于 6 位");
        }
        String email = dto.getEmail().trim().toLowerCase(Locale.ROOT);
        CodeEntry entry = codeStore.getIfPresent(email);
        long now = Instant.now().getEpochSecond();
        if (entry == null || now - entry.sentAt > CODE_TTL_SECONDS) {
            codeStore.invalidate(email);
            throw new BusinessException("验证码已失效，请重新获取");
        }
        if (!entry.code.equals(dto.getCode().trim())) {
            entry.failures++;
            if (entry.failures >= MAX_CODE_FAILURES) {
                codeStore.invalidate(email);
                throw new BusinessException("验证码错误次数过多，请重新获取");
            }
            throw new BusinessException("验证码错误");
        }

        User user = userMapper.selectById(entry.userId);
        if (user == null) {
            throw new BusinessException("账号不存在");
        }

        UserSetting setting = loadSetting(user.getId());
        if (hasSecurityQuestion(setting)) {
            if (!StringUtils.hasText(dto.getSecurityAnswer())) {
                throw new BusinessException("该账号已开启密保问题，请填写密保答案");
            }
            String answer = normalizeAnswer(dto.getSecurityAnswer());
            if (!passwordEncoder.matches(answer, setting.getSecurityAnswerHash())
                    && !passwordEncoder.matches(dto.getSecurityAnswer().trim(), setting.getSecurityAnswerHash())) {
                throw new BusinessException("密保答案错误");
            }
        }

        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getPassword, passwordEncoder.encode(dto.getNewPassword())));
        codeStore.invalidate(email);
        log.info("通过邮箱验证码重置密码成功 userId={}", user.getId());
    }

    private UserSetting loadSetting(Long userId) {
        return userSettingMapper.selectOne(
                new LambdaQueryWrapper<UserSetting>()
                        .eq(UserSetting::getUserId, userId)
                        .last("LIMIT 1"));
    }

    private static boolean hasSecurityQuestion(UserSetting setting) {
        return setting != null
                && StringUtils.hasText(setting.getSecurityQuestion())
                && StringUtils.hasText(setting.getSecurityAnswerHash());
    }

    /** 与设置时保持一致：去首尾空格并转小写，降低大小写误判 */
    static String normalizeAnswer(String answer) {
        return answer.trim().toLowerCase(Locale.ROOT);
    }

    private User findUserByEmail(String email) {
        Employee employee = employeeMapper.selectOne(
                new LambdaQueryWrapper<Employee>()
                        .eq(Employee::getEmail, email)
                        .last("LIMIT 1"));
        if (employee == null) {
            employee = employeeMapper.selectOne(
                    new LambdaQueryWrapper<Employee>()
                            .apply("LOWER(email) = {0}", email)
                            .last("LIMIT 1"));
        }
        if (employee == null) {
            return null;
        }
        return userMapper.selectOne(
                new LambdaQueryWrapper<User>()
                        .eq(User::getEmployeeId, employee.getId())
                        .last("LIMIT 1"));
    }

    private static final class CodeEntry {
        private final String code;
        private final long sentAt;
        private final Long userId;
        private int failures;

        private CodeEntry(String code, long sentAt, Long userId) {
            this.code = code;
            this.sentAt = sentAt;
            this.userId = userId;
        }
    }
}
