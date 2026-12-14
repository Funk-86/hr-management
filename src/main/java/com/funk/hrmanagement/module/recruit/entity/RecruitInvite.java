package com.funk.hrmanagement.module.recruit.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.funk.hrmanagement.common.entity.BaseEntity;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_recruit_invite")
public class RecruitInvite extends BaseEntity {
    private Long jobPostId;
    private String token;
    private LocalDateTime expireAt;
    private LocalDateTime usedAt;
    private Long usedByUserId;
}
