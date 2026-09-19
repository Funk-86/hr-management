package org.example.hrmanagement.module.interview.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_interview_proctor_event")
public class InterviewProctorEvent extends BaseEntity {
    private Long sessionId;
    private String eventType;
    private String detail;
    private LocalDateTime occurredAt;
}
