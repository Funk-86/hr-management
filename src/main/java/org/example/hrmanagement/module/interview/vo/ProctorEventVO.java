package org.example.hrmanagement.module.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ProctorEventVO {
    private Long id;
    private String eventType;
    private String detail;
    private LocalDateTime occurredAt;
}
