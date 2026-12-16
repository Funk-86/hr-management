package com.funk.hrmanagement.common.mail;

import com.funk.hrmanagement.common.exception.BusinessException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {
    private final JavaMailSender mailSender;
    private final BrandedMail template;

    @Value("${spring.mail.username:}")
    private String from;

    @Value("${hr.workflow.web-url:}")
    private String webUrl;

    @Value("${spring.mail.properties.mail.smtp.auth:false}")
    private boolean smtpAuth;

    @Value("${spring.mail.password:}")
    private String smtpPassword;

    public void sendText(String to, String subject, String text) {
        String event = subject.contains("验证码") ? "PASSWORD" : subject.contains("合同") ? "CONTRACT" : "NOTICE";
        send(to, null, subject, text, event, null, Map.of());
    }

    public void send(String to, String recipient, String subject, String text, String event, String path,
                     Map<String, String> details) {
        if (!StringUtils.hasText(from)) throw new BusinessException("邮件发件人未配置");
        if (!StringUtils.hasText(to)) throw new BusinessException("收件邮箱不能为空");
        if (smtpAuth && !StringUtils.hasText(smtpPassword)) throw new BusinessException("邮件授权码未配置");
        try {
            String link = trustedLink(path);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_RELATED, "UTF-8");
            helper.setValidateAddresses(true);
            helper.setFrom(from, "人和云枢");
            helper.setTo(to.trim());
            helper.setSubject((subject.startsWith("【人和云枢】") ? subject : "【人和云枢】" + subject)
                    .replace('\r', ' ').replace('\n', ' '));
            helper.setText(text + (link == null ? "" : "\n\n" + link),
                    template.render(subject, text, recipient, event, link, details));
            helper.addInline("hr-logo", new ClassPathResource("mail/logo.png"), "image/png");
            mailSender.send(message);
        } catch (Exception e) {
            log.warn("邮件投递失败，类型={}，异常={}", event, e.getClass().getSimpleName());
            throw new BusinessException("邮件发送失败，请稍后重试或检查邮箱配置");
        }
    }

    private String trustedLink(String path) {
        if (!StringUtils.hasText(webUrl) || !StringUtils.hasText(path) || !path.startsWith("/hr/")) return null;
        URI base = URI.create(webUrl.trim());
        if (base.getHost() == null || base.getUserInfo() != null
                || !("http".equals(base.getScheme()) || "https".equals(base.getScheme()))) return null;
        return webUrl.trim().replaceAll("/+$", "") + path;
    }
}
