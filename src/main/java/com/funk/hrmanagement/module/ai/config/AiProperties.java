package com.funk.hrmanagement.module.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "ai")
public class AiProperties {

    /** 是否启用 AI 能力 */
    private boolean enabled = true;

    /** DeepSeek OpenAI 兼容根路径，如 https://api.deepseek.com */
    private String baseUrl = "https://api.deepseek.com";

    /** DeepSeek API Key（与 deepseek.api-key / DEEPSEEK_KEY 同源） */
    private String apiKey = "";

    /** 模型名，默认 deepseek-chat */
    private String model = "deepseek-chat";

    /** 调用超时（秒） */
    private int timeoutSeconds = 120;
}
