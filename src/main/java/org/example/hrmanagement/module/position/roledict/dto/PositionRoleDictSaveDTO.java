package org.example.hrmanagement.module.position.roledict.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PositionRoleDictSaveDTO {

    @NotNull(message = "岗位不能为空")
    private Long positionId;

    @NotBlank(message = "角色编码不能为空")
    private String roleCode;

    /** 1-启用 0-停用，默认启用 */
    private Integer status;

    private String remark;
}
