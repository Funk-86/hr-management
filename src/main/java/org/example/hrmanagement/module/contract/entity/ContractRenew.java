package org.example.hrmanagement.module.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("hr_contract_renew")
public class ContractRenew {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long contractId;
    private Long employeeId;
    private LocalDate newEndDate;
    private LocalDate effectiveDate;
    private Integer status;
    private String remark;
    private LocalDateTime createdAt;
}
