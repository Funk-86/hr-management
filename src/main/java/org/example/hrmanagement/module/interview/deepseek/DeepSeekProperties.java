package org.example.hrmanagement.module.interview.deepseek;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "deepseek")
public class DeepSeekProperties {
    private String apiKey = "";
    private String baseUrl = "https://api.deepseek.com";
    private String model = "deepseek-chat";
    private long connectTimeoutSeconds = 10;
    private long readTimeoutSeconds = 120;
}
