package com.funk.hrmanagement.module.salary.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SalaryBatchGenerateVO {
    private int success;
    private int failed;
    private List<String> errors = new ArrayList<>();
}
