package com.funk.hrmanagement.module.department.vo;

import lombok.Data;

import java.util.List;

@Data
public class DepartmentTreeVO {
    private Long id;
    private Long parentId;
    private String deptName;
    private String deptCode;
    private Integer sortOrder;
    private Integer status;
    /** 部门负责人（员工ID） */
    private Long leaderId;
    /** 部门负责人姓名 */
    private String leaderName;
    private Boolean leaderActive;
    private List<DepartmentTreeVO> children;
}