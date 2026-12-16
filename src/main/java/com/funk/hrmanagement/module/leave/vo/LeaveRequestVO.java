package com.funk.hrmanagement.module.leave.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class LeaveRequestVO {
    private Long id;
    /** 申请人 */
    private String employeeName;

    /** 假期类型 */
    private String leaveType;

    /** 开始时间 */
    private LocalDateTime startTime;

    /** 结束时间 */
    private LocalDateTime endTime;

    /** 请假天数 */
    private BigDecimal days;

    /** 请假原因 */
    private String reason;

    /** 状态：0-待审批 1-已通过 2-已拒绝 3-已撤销 */
    private Integer status;

//    /** 审批人ID */
//    private Long approverId;
//
//    /** 审批时间 */
//    private LocalDateTime approveTime;
//
//    /** 审批备注 */
//    private String approveRemark;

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
