package org.example.hrmanagement.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PageRouteSaveDTO {

    /** 父节点：0=一级菜单分组 */
    @NotNull(message = "父节点不能为空")
    private Long parentId;

    @NotBlank(message = "名称不能为空")
    private String permName;

    /** 路由路径，如 /dict/position-role */
    @NotBlank(message = "路由路径不能为空")
    private String path;

    private Integer sortOrder;

    /** 1-启用 0-停用 */
    private Integer status;
}
