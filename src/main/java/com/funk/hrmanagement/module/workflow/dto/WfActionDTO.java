package com.funk.hrmanagement.module.workflow.dto;

import lombok.Data;

@Data
public class WfActionDTO {
    @jakarta.validation.constraints.NotNull
    private Boolean approved;
    private Long taskId;
    @jakarta.validation.constraints.Size(max = 255, message = "审批意见不能超过255字")
    private String remark;
}
