package com.funk.hrmanagement.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.LocalTime;

@Data
@Component
@ConfigurationProperties(prefix = "app.attendance")
public class AttendanceProperties {
    /** 上班时间 */
    private LocalTime workStartTime = LocalTime.of(9, 0);
    /** 下班时间 */
    private LocalTime workEndTime = LocalTime.of(18, 0);

}
