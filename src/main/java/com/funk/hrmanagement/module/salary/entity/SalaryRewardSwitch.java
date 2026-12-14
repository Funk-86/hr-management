package com.funk.hrmanagement.module.salary.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hr_salary_reward_switch")
public class SalaryRewardSwitch {

    @TableId(type = IdType.INPUT)
    private String salaryMonth;
    /** 1 本月启用奖惩 */
    private Integer enabled;
    private Long updatedBy;
    private LocalDateTime updatedAt;
}
