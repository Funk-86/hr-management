package org.example.hrmanagement.module.retire.entity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
@Data
@TableName("hr_retire_record")
public class RetireRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long employeeId;
    private LocalDate retireDate;
    private String reason;
    private Integer seniorityYearsAtRetire;
    private BigDecimal monthlyPensionAmount;
    private Integer status;
    private Integer stopPay;
    private String remark;
    private LocalDateTime createdAt;
}
