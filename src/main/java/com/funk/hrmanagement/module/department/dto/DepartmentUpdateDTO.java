package com.funk.hrmanagement.module.department.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DepartmentUpdateDTO {
    @NotBlank
    private String deptName;

    private Long leaderId;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean leaderProvided;

    /** 未提交保留原负责人，显式 null 表示清空。 */
    public void setLeaderId(Long leaderId) {
        this.leaderId = leaderId;
        this.leaderProvided = true;
    }
    private Integer sortOrder;
    private Integer status;
    private Long parentId;
}