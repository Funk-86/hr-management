package org.example.hrmanagement.module.recruit.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class InviteVO {
    private Long id;
    private Long jobPostId;
    private String jobTitle;
    private String token;
    private String path;
    private String invitePath;
    private LocalDateTime expireAt;
}
