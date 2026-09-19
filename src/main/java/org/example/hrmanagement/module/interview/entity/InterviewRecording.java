package org.example.hrmanagement.module.interview.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_interview_recording")
public class InterviewRecording extends BaseEntity {
    private Long sessionId;
    private String egressId;
    private String filePath;
    private String fileUrl;
    private String contentType;
    private Integer durationSec;
    /** CLIENT / EGRESS */
    private String source;
}
