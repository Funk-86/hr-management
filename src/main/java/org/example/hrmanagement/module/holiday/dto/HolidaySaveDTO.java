package org.example.hrmanagement.module.holiday.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;
@Data
public class HolidaySaveDTO {
    @NotNull private LocalDate holidayDate;
    @NotBlank private String name;
    @NotBlank private String holidayType;
    private String remark;
}
