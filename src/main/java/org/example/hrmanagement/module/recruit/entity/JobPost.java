package org.example.hrmanagement.module.recruit.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_job_post")
public class JobPost extends BaseEntity {
    private String title;
    private String jdText;
    /** OPEN / CLOSED */
    private String status;
}
