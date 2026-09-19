package org.example.hrmanagement.module.contract.dto;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;
@Data
public class ContractRenewDTO {
    @NotNull private LocalDate newEndDate;
    private LocalDate effectiveDate;
    private String remark;
}
