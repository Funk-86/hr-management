package org.example.hrmanagement.module.retire.entity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
@Data
@TableName("hr_pension_grade")
public class PensionGrade {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer minYears;
    private Integer maxYears;
    private BigDecimal monthlyAmount;
    private Integer status;
    private String remark;
}
