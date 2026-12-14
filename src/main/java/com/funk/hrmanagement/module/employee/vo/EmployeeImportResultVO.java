package com.funk.hrmanagement.module.employee.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class EmployeeImportResultVO {
    private int successCount;
    private int failCount;
    private List<EmployeeImportFailureVO> failures = new ArrayList<>();
}
