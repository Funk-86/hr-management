package org.example.hrmanagement.module.position.roledict.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.entity.BaseEntity;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("hr_position_role_dict")
public class PositionRoleDict extends BaseEntity {

    private Long positionId;
    /** HR_ADMIN / HR_SSC / HR_COMP / HR_ER / DEPT_MANAGER / EMPLOYEE */
    private String roleCode;
    /** 1-启用 0-停用 */
    private Integer status;
    private String remark;
}
