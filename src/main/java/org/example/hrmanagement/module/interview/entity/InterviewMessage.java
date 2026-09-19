package org.example.hrmanagement.module.interview.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_interview_message")
public class InterviewMessage extends BaseEntity {
    private Long sessionId;
    private String role;
    private String content;
    private Integer roundNo;
}
