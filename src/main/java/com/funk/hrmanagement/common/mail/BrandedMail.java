package com.funk.hrmanagement.common.mail;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class BrandedMail {
    private static final Pattern FIELD = Pattern.compile("\\{\\{([a-z]+)}}");
    private static final Pattern CODE = Pattern.compile("(?<!\\d)\\d{6}(?!\\d)");
    private final String template;

    public BrandedMail() throws IOException {
        template = new ClassPathResource("mail/message.html").getContentAsString(StandardCharsets.UTF_8);
    }

    public String render(String title, String text, String recipient, String event, String link,
                         Map<String, String> details) {
        String[] palette = switch (event) {
            case "APPROVED", "APPLIED" -> new String[]{"#087a55", "#e5f7ef", "办理结果"};
            case "FAILED", "REJECTED" -> new String[]{"#a93039", "#fff0ef", "办理结果"};
            case "REMINDER", "CONTRACT", "TASK" -> new String[]{"#99490b", "#fff2df", "事项提醒"};
            case "PENDING" -> new String[]{"#075e91", "#e5f3fc", "待您审批"};
            case "PASSWORD" -> new String[]{"#075e91", "#e5f3fc", "账号安全"};
            case "WELCOME" -> new String[]{"#006965", "#dcf6f3", "欢迎加入"};
            default -> new String[]{"#075e91", "#e5f3fc", "人事通知"};
        };
        StringBuilder block = new StringBuilder();
        if (!details.isEmpty()) {
            block.append("""
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0"
                      style="background:#f4f8fa;border-radius:10px;margin-top:22px;padding:10px 16px">
                    """);
            details.forEach((key, value) -> block.append("<tr><td width=\"88\" style=\"padding:7px 0;font-size:13px;color:#557282\">")
                    .append(escape(key)).append("</td><td style=\"font-size:14px;color:#193b50;font-weight:600\">")
                    .append(escape(value)).append("</td></tr>"));
            block.append("</table>");
        }
        String body = escape(text).replace("\n", "<br>");
        if ("PASSWORD".equals(event)) {
            body = CODE.matcher(body).replaceFirst("""
                    <strong style="display:block;text-align:center;font-size:30px;letter-spacing:7px;
                        color:#00476d;background:#edf7fb;padding:14px;margin-top:14px;border-radius:10px">$0</strong>""");
        }
        String action = link == null || link.isBlank() ? "" : """
                <div style="margin-top:26px">
                <a class="action" href="%s" style="background:#005a82;display:inline-block;padding:13px 25px;
                  border-radius:8px;color:#fff;text-decoration:none;font-weight:600;font-size:15px">%s</a>
                </div>
                <p style="font-size:12px;color:#607987;line-height:20px;margin:14px 0 0">登录后可查看详情。如按钮无法打开，请从系统内访问相应页面。</p>
                """.formatted(escape(link), link.contains("/hr/todo") ? "前往审批中心" : "进入人和云枢");
        Map<String, String> values = new LinkedHashMap<>();
        values.put("title", escape(title.replace("【人和云枢】", "").replace("【待您审批】", "")));
        values.put("label", palette[2]);
        values.put("accent", palette[0]);
        values.put("soft", palette[1]);
        values.put("greeting", recipient == null || recipient.isBlank() ? "您好！" : escape(recipient) + "，您好！");
        values.put("body", body);
        values.put("details", block.toString());
        values.put("action", action);
        // 单次替换，业务内容里的花括号不再解释为模板字段。
        return FIELD.matcher(template).replaceAll(m -> Matcher.quoteReplacement(values.get(m.group(1))));
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text == null ? "" : text, "UTF-8");
    }
}
