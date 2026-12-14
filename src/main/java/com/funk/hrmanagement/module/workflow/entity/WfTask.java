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
    private Integer status;
    private Long actionEmpId;
    private Long actionUserId;
    private String remark;
    private LocalDateTime actedAt;
    private LocalDateTime createdAt;
}
