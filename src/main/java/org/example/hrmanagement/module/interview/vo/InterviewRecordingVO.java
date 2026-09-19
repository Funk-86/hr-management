package org.example.hrmanagement.module.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class InterviewRecordingVO {
    private Long id;
    private Long sessionId;
    private String filePath;
    private String fileUrl;
    private String contentType;
    private Integer durationSec;
    private String source;
    private LocalDateTime createdAt;
}
