package com.funk.hrmanagement.module.interview.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.funk.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_interview_alert")
public class InterviewAlert extends BaseEntity {
    private Long sessionId;
    private String content;
}