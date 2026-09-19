package org.example.hrmanagement.module.recruit.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class JobApplicationVO {
    private Long id;
    private Long jobPostId;
    private String jobTitle;
    private Long candidateUserId;
    private String candidateUsername;
    private String resumeFileName;
    private String resumeText;
    private String status;
    private Integer interviewScore;
    private Integer totalScore;
    private Long inviteId;
    private Long interviewSessionId;
    private LocalDateTime createdAt;
}
