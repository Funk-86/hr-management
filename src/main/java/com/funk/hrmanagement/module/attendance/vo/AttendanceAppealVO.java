package com.funk.hrmanagement.module.attendance.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
public class AttendanceAppealVO {
    private Long id;
    private Long employeeId;
    private String employeeName;
    private LocalDate attendDate;
    private Long attendanceId;
    private Integer fromStatus;
    private Integer toStatus;
    private LocalTime checkIn;
    private LocalTime checkOut;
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
