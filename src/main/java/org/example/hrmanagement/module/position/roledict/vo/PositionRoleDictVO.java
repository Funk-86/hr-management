package org.example.hrmanagement.module.position.roledict.vo;

import lombok.Data;

@Data
public class PositionRoleDictVO {
    private Long id;
    private Long positionId;
    private String positionName;
    private String positionCode;
    private String roleCode;
    private Integer status;
    private String remark;
}
