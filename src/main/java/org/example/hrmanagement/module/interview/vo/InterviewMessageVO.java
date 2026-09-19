package org.example.hrmanagement.module.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class InterviewMessageVO {
    private Long id;
    private Long sessionId;
    private String role;
    private String content;
    private Integer roundNo;
    private LocalDateTime createdAt;
}
