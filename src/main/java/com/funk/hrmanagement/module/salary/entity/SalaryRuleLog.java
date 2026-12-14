package com.funk.hrmanagement.module.salary.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hr_salary_rule_log")
public class SalaryRuleLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String bizType;
    private String bizKey;
    private String beforeText;
    private String afterText;
    private Long operatorEmpId;
    private LocalDateTime createdAt;
}
