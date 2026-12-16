package com.funk.hrmanagement.common.mail;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class MailServiceTest {
    @Test
    void mimeHasPlainFallbackEscapedHtmlAndInlineWebsiteLogo() throws Exception {
        var smtp = mock(JavaMailSender.class);
        var session = Session.getInstance(new Properties());
        var message = new MimeMessage(session);
        when(smtp.createMimeMessage()).thenReturn(message);
        var service = new MailService(smtp, new BrandedMail());
        ReflectionTestUtils.setField(service, "from", "hr@example.invalid");
        ReflectionTestUtils.setField(service, "webUrl", "https://hr.example.invalid/#");
        service.send("lead@example.invalid","<王经理>","【待您审批】调薪申请 #8",
                "申请 <img src=x> {{action}}", "PENDING","/hr/todo?bizType=PERSONNEL&bizId=8",Map.of("环节","直属上级"));
        verify(smtp).send(message);

        var bytes = new ByteArrayOutputStream();
        message.writeTo(bytes);
        MimeMessage received = new MimeMessage(session, new ByteArrayInputStream(bytes.toByteArray()));
        assertThat(received.getSubject()).isEqualTo("【人和云枢】【待您审批】调薪申请 #8");
        Multipart parts = (Multipart) received.getContent();
        Multipart body = (Multipart) parts.getBodyPart(0).getContent();
        assertThat(body.getBodyPart(0).getContent().toString()).contains("https://hr.example.invalid/#/hr/todo?bizType=PERSONNEL&bizId=8");
        assertThat(body.getBodyPart(1).getContent().toString())
                .contains("cid:hr-logo","&lt;王经理&gt;","&lt;img","{{action}}","&amp;bizId=8","直属上级","前往审批中心")
                .doesNotContain("<img src=x>");
        BodyPart logo = parts.getBodyPart(1);
        assertThat(logo.getHeader("Content-ID")).containsExactly("<hr-logo>");
        assertThat(logo.getInputStream().readAllBytes()).hasSizeGreaterThan(1000);
    }

    @Test
    void passwordTemplateShowsCodeOnceAndHasNoApprovalButton() throws Exception {
        assertThat(new BrandedMail().render("密码重置验证码","验证码为：123456\n有效期 10 分钟。",
                null,"PASSWORD",null,Map.of()))
                .containsOnlyOnce("123456").contains("账号安全","cid:hr-logo","有效期").doesNotContain("前往审批中心");
    }
}
