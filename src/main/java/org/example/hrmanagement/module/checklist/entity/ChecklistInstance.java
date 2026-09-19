package org.example.hrmanagement.module.checklist.entity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
@Data
@TableName("hr_checklist_instance")
public class ChecklistInstance {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long employeeId;
    private String scene;
    private Long templateId;
    private String itemName;
    private Integer requiredFlag;
    private String assigneeRole;
    private Integer status;
    private Long doneBy;
    private LocalDateTime doneAt;
    private String bizRefType;
    private Long bizRefId;
}
