package com.funk.hrmanagement.module.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_task")
public class WfTask {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String bizType;
    private Long bizId;
    private Integer nodeSeq;
    private String nodeCode;
    private Long assigneeEmpId;
    private String assigneeRole;
    /** 业务申请人（员工ID），用于 scope=mine */
    private Long applicantEmpId;
    private Long applicantUserId;
    private Long subjectEmpId;
    /** 激活终审时记录需要回避的初审人，账号和员工两个维度都不能重复审批。 */
    private Long previousUserId;
    private Long previousEmpId;
    private LocalDateTime activatedAt;
    private Integer routeVersion;
    private String effectState;
    private LocalDateTime effectAt;
    private String effectNote;
    private Integer status;
    private Long actionEmpId;
    private Long actionUserId;
    private String remark;
    private LocalDateTime actedAt;
    private LocalDateTime createdAt;
}
