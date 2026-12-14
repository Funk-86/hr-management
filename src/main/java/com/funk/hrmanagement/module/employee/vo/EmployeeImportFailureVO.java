package com.funk.hrmanagement.module.employee.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeImportFailureVO {
    private Integer row;
    private String empNo;
    private String reason;
}
