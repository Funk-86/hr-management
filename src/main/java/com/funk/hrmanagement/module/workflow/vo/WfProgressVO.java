package com.funk.hrmanagement.module.workflow.vo;

import lombok.Data;

@Data
public class WfProgressVO {
    private Long taskId;
    /** 经理 / 人事 */
    private String nodeCode;
    /** 直属上级 / 人事审批 */
    private String nodeLabel;
    /** 例如：待 张三 审批 / 待员工关系审批 */
    private String assigneeHint;
    /** 当前登录人是否可审本节点 */
    private Boolean actionableByMe;
}
