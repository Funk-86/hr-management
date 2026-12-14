package com.funk.hrmanagement.module.recruit.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.funk.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_job_post")
public class JobPost extends BaseEntity {
    private String title;
    private String jdText;
    /** 关联组织岗位（录用时取部门） */
    private Long positionId;
    /** 开放 / 关闭 */
    private String status;
}
