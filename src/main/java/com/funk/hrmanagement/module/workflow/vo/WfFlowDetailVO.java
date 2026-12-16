package com.funk.hrmanagement.module.workflow.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class WfFlowDetailVO {
    private String bizType;
    private Long bizId;
    private String title;
    private String applicantName;
    private String subjectName;
    private String departmentName;
    private String positionName;
    private String effectState;
    private String effectNote;
    private LocalDateTime effectAt;
    private List<String> handovers;
    private Long applicantEmpId;
    private LocalDateTime createdAt;
    /** 申请内容摘要，如请假时间、天数 */
    private String summary;
    /** 申请原因 */
    private String reason;
    /** 当前待处理节点序号，已结束则为 null */
    private Integer currentNodeSeq;
    private Boolean actionableByMe;
    private List<WfFlowNodeVO> nodes;
}
