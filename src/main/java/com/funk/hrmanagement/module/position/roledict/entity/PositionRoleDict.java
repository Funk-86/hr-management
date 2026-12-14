package com.funk.hrmanagement.module.position.roledict.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.funk.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_position_role_dict")
public class PositionRoleDict extends BaseEntity {

    private Long positionId;
    /** 人事管理员 / 共享服务 / 薪酬 / 员工关系 / 部门经理 / 员工 */
    private String roleCode;
    /** 1-启用 0-停用 */
    private Integer status;
    private String remark;
}
