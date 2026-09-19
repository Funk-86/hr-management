package org.example.hrmanagement.module.recruit.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "recruit")
public class RecruitProperties {
    private String resumeDir = "./data/recruit-resumes";
}
