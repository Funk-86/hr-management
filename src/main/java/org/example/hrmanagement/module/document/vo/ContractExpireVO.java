package org.example.hrmanagement.module.document.vo;

import lombok.Data;

import java.time.LocalDate;

@Data
public class ContractExpireVO {
    private Long documentId;
    private String title;
    private Long employeeId;
    private String employeeName;
    private String empNo;
    private Long deptId;
    private String deptName;
    private LocalDate expireDate;
    private Long daysLeft;
    private String remark;
}