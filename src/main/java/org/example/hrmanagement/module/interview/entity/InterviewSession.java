package org.example.hrmanagement.module.interview.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_interview_session")
public class InterviewSession extends BaseEntity {
    private Long applicationId;
    private String roomName;
    private String difficulty;
    private Integer maxRounds;
    private Integer currentRound;
    /** CREATED / IN_PROGRESS / COMPLETED */
    private String status;
    private Integer totalScore;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
}
