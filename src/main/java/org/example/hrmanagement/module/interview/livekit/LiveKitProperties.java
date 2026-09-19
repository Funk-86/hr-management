package org.example.hrmanagement.module.interview.livekit;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "livekit")
public class LiveKitProperties {
    private String url = "";
    private String apiKey = "";
    private String apiSecret = "";
    private String recordingDir = "./data/interview-recordings";
}
