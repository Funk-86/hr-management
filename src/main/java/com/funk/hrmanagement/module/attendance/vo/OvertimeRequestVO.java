package com.funk.hrmanagement.module.attendance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
public class OvertimeRequestVO {
    private Long id;
    private Long employeeId;
    private String employeeName;
    private LocalDate workDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private BigDecimal hours;
    private String compensateType;
    private BigDecimal payRate;
    private String reason;
    private Integer status;
    private LocalDateTime approveTime;
    private String approveRemark;

    /** 当前节点：直属上级 / 人事审批 */
    private String currentNodeLabel;
    /** 待谁审批的提示文案 */
    private String currentAssigneeHint;
    /** 当前登录人是否可在本页审批 */
    private Boolean actionableByMe;
    private Long currentTaskId;

    /** 是否本人可撤销 */
    private Boolean cancellableByMe;
}
