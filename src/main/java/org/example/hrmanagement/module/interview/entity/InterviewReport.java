package org.example.hrmanagement.module.interview.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_interview_report")
public class InterviewReport extends BaseEntity {
    private Long sessionId;
    private Integer totalScore;
    private String dimensionsJson;
    private String strengthsJson;
    private String weaknessesJson;
    private String suggestionsJson;
    private String highlightsJson;
    private String rawJson;
}
