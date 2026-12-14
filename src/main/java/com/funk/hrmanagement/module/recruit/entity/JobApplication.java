package com.funk.hrmanagement.module.recruit.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.funk.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_job_application")
public class JobApplication extends BaseEntity {
    private Long jobPostId;
    private Long candidateUserId;
    private String resumeFilePath;
    private String resumeFileName;
    private String resumeText;
    /** 已投递 / 待面试 / 面试中 / 已评分 / 通过 / 淘汰 / 重新开放 */
    private String status;
    private Long inviteId;
    /** 录用通过后生成的员工ID */
    private Long hiredEmployeeId;
}
