package org.example.hrmanagement.module.contract.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;
@Data
public class ContractSaveDTO {
    @NotBlank private String contractNo;
    @NotNull private Long employeeId;
    private Integer contractType;
    @NotNull private LocalDate startDate;
    private LocalDate endDate;
    private LocalDate signDate;
    private Long documentId;
    private String remark;
}
