package org.example.hrmanagement.module.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("hr_contract")
public class HrContract {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String contractNo;
    private Long employeeId;
    private Integer contractType;
    private LocalDate startDate;
    private LocalDate endDate;
    private LocalDate signDate;
    private String status;
    private Long documentId;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
