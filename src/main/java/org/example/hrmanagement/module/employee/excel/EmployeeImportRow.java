package org.example.hrmanagement.module.employee.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

@Data
public class EmployeeImportRow {

    @ExcelProperty("工号")
    private String empNo;

    @ExcelProperty("姓名")
    private String name;

    @ExcelProperty("用户名")
    private String username;

    @ExcelProperty("初始密码")
    private String password;

    @ExcelProperty("部门编码")
    private String deptCode;

    @ExcelProperty("岗位编码")
    private String positionCode;

    @ExcelProperty("性别")
    private String gender;

    @ExcelProperty("手机")
    private String phone;

    @ExcelProperty("邮箱")
    private String email;

    @ExcelProperty("入职日期")
    private String hireDate;

    @ExcelProperty("角色编码")
    private String roleCode;
}
