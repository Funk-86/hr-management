package org.example.hrmanagement.module.checklist.entity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
@Data
@TableName("hr_checklist_template")
public class ChecklistTemplate {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String scene;
    private String itemName;
    private Integer requiredFlag;
    private String assigneeRole;
    private Integer sortOrder;
    private Integer status;
}
