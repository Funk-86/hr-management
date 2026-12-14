package com.funk.hrmanagement.module.salary.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hr_salary_adjust")
public class SalaryAdjust {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long salaryId;
    private String reason;
    /** 0待审 1通过 2驳回 */
    private Integer status;
    private Long applicantEmpId;
    private Long approverEmpId;
    private LocalDateTime createdAt;
    private LocalDateTime decidedAt;
}
