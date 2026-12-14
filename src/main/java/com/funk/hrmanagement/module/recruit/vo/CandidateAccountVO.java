package com.funk.hrmanagement.module.recruit.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CandidateAccountVO {
    private Long id;
    private String username;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime lastLogin;
}