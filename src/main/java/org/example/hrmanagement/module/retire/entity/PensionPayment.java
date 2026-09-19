package org.example.hrmanagement.module.retire.entity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
@Data
@TableName("hr_pension_payment")
public class PensionPayment {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long employeeId;
    private Long retireRecordId;
    private String payMonth;
    private BigDecimal amount;
    private Integer status;
    private LocalDate payDate;
    private String remark;
}
