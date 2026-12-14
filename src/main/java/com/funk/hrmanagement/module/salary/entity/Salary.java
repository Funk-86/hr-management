package com.funk.hrmanagement.module.salary.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.funk.hrmanagement.common.entity.AuditableEntity;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_salary")
public class Salary extends AuditableEntity {

    /** 员工ID */
    private Long employeeId;

    /** 薪资月份，如 2026-06 */
    private String salaryMonth;

    /** 岗位快照 */
    private Long positionId;

    /** 基本工资（含工龄系数后） */
    private BigDecimal baseSalary;

    /** 工龄津贴 */
    private BigDecimal seniorityPay;

    /** 发薪时有效工龄（年） */
    private Integer seniorityYears;

    /** 任务评分奖金汇总 */
    private BigDecimal taskBonus;

    /** 最终奖金 */
    private BigDecimal bonus;

    /** 扣款 */
    private BigDecimal deduction;

    /** 个人社保 */
    private BigDecimal socialInsurance;

    /** 住房公积金 */
    private BigDecimal housingFund;

    /** 个人所得税 */
    private BigDecimal incomeTax;

    /** 实发工资 */
    private BigDecimal actualSalary;

    /** 状态：0-待发放 1-已发放 */
    private Integer status;

    /** 核算版本，从 1 开始 */
    private Integer versionNo;

    /** 1 已锁定，不能直接改金额 */
    private Integer locked;

    /** 岗位标准、考勤、已确认评分、参数扣款的来源说明 */
    private String traceDetail;

    /** 发放日期 */
    private LocalDate payDate;

    /** 备注 */
    private String remark;
}
