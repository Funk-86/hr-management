package com.funk.hrmanagement.module.interview.livekit;

import com.funk.hrmanagement.module.recruit.config.RecruitProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({LiveKitProperties.class, RecruitProperties.class})
public class LiveKitConfig {
}
