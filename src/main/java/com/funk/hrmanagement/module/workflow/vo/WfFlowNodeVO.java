package com.funk.hrmanagement.module.workflow.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class WfFlowNodeVO {
    private Long taskId;
    private Integer nodeSeq;
    private String nodeCode;
    private String nodeLabel;
    private Integer status;
    private String statusLabel;
    private String assigneeHint;
    private String actionEmpName;
    private String remark;
    private LocalDateTime activatedAt;
    private LocalDateTime actedAt;
    private LocalDateTime createdAt;
    /** 完成 / 处理中 / 等待 / 异常 */
    private String stepStatus;
}
