package com.funk.hrmanagement.module.recruit.vo;

import lombok.Data;

import java.time.LocalDate;

@Data
public class ApplicationDecisionResultVO {
    private String decision;
    private Long employeeId;
    private String empNo;
    private String username;
    private Long deptId;
    private String deptName;
    private Long positionId;
    private String positionName;
    private LocalDate hireDate;
    private LocalDate probationEnd;
    private Integer employeeStatus;
}
