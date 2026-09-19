package org.example.hrmanagement.module.retire.dto;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;
@Data
public class RetireCreateDTO {
    @NotNull private Long employeeId;
    @NotNull private LocalDate retireDate;
    private String reason;
    private String remark;
}
