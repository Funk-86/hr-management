package com.funk.hrmanagement.module.workflow.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class WfTodoVO {
    private Long taskId;
    private String bizType;
    private Long bizId;
    private Integer nodeSeq;
    private String nodeCode;
    private Integer status;
    private String title;
    private String link;
    private String applicantName;
    private String subjectName;
    private String assigneeHint;
    private Boolean actionableByMe;
    private String effectState;
    private String effectNote;
    private LocalDateTime activatedAt;
    private LocalDateTime createdAt;
    private LocalDateTime actedAt;
    private String remark;
}
