package org.example.hrmanagement.module.salary.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("hr_seniority_grade")
public class SeniorityGrade {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer minYears;
    private Integer maxYears;
    private BigDecimal seniorityPay;
    private BigDecimal salaryCoeff;
    private Integer status;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
