package org.example.hrmanagement.module.auth.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.common.mail.MailService;
import org.example.hrmanagement.module.auth.dto.ForgotPasswordResetDTO;
import org.example.hrmanagement.module.auth.dto.ForgotPasswordSendDTO;
import org.example.hrmanagement.module.auth.entity.User;
import org.example.hrmanagement.module.auth.mapper.UserMapper;
import org.example.hrmanagement.module.auth.service.PasswordResetService;
import org.example.hrmanagement.module.employee.entity.Employee;
import org.example.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final long CODE_TTL_SECONDS = 600;
    private static final long RESEND_INTERVAL_SECONDS = 60;

    private final EmployeeMapper employeeMapper;
    private final UserMapper userMapper;
    private final MailService mailService;
    private final PasswordEncoder passwordEncoder;

    private final Map<String, CodeEntry> codeStore = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    @Override
    public void sendCode(ForgotPasswordSendDTO dto) {
        String email = dto.getEmail().trim().toLowerCase();
        User user = findUserByEmail(email);
        if (user == null) {
            throw new BusinessException("该邮箱未绑定系统账号");
        }

        CodeEntry existing = codeStore.get(email);
        long now = Instant.now().getEpochSecond();
        if (existing != null && now - existing.sentAt < RESEND_INTERVAL_SECONDS) {
            throw new BusinessException("发送过于频繁，请稍后再试");
        }

        String code = String.format("%06d", random.nextInt(1_000_000));
        codeStore.put(email, new CodeEntry(code, now, user.getId()));

        mailService.sendText(
                email,
                "【智汇人事】密码重置验证码",
                "您正在重置登录密码，验证码为：" + code + "\n\n"
                        + "有效期 10 分钟。如非本人操作，请忽略本邮件。");
        log.info("密码重置验证码已发送 email={}, userId={}", email, user.getId());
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
        String email = dto.getEmail().trim().toLowerCase();
        CodeEntry entry = codeStore.get(email);
        long now = Instant.now().getEpochSecond();
        if (entry == null || now - entry.sentAt > CODE_TTL_SECONDS) {
            codeStore.remove(email);
            throw new BusinessException("验证码已失效，请重新获取");
        }
        if (!entry.code.equals(dto.getCode().trim())) {
            throw new BusinessException("验证码错误");
        }

        User user = userMapper.selectById(entry.userId);
        if (user == null) {
            throw new BusinessException("账号不存在");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getPassword, passwordEncoder.encode(dto.getNewPassword())));
        codeStore.remove(email);
        log.info("通过邮箱验证码重置密码成功 userId={}", user.getId());
    }

    private User findUserByEmail(String email) {
        Employee employee = employeeMapper.selectOne(
                new LambdaQueryWrapper<Employee>()
                        .eq(Employee::getEmail, email)
                        .last("LIMIT 1"));
        if (employee == null) {
            // 兼容大小写/原始邮箱大小写不一致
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

    private record CodeEntry(String code, long sentAt, Long userId) {
    }
}
