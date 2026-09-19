package org.example.hrmanagement.module.recruit.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_job_application")
public class JobApplication extends BaseEntity {
    private Long jobPostId;
    private Long candidateUserId;
    private String resumeFilePath;
    private String resumeFileName;
    private String resumeText;
    /** APPLIED / PENDING_INTERVIEW / IN_INTERVIEW / SCORED / PASSED / REJECTED / REOPEN */
    private String status;
    private Long inviteId;
}
