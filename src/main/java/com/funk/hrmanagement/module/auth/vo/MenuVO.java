package com.funk.hrmanagement.module.auth.vo;

import lombok.Data;

import java.util.List;

@Data
public class MenuVO {
    private Long id;
    private String name;      // 权限名称
    private String code;      // 权限编码
    private String path;      // 前端路由
    private Integer sortOrder;
    private List<MenuVO> children;
}
