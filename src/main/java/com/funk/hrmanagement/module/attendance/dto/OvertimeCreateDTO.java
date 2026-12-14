package com.funk.hrmanagement.module.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
public class OvertimeCreateDTO {
    /** 加班起始日（单日时即当天） */
    @NotNull
    private LocalDate workDate;
    /** 加班结束日（含），为空则仅 workDate 一天 */
    private LocalDate workDateEnd;
    @NotNull
    private LocalTime startTime;
    @NotNull
    private LocalTime endTime;
    /** 可空：后端按起止时间自动计算 */
    private BigDecimal hours;
    /** 发薪 / 请假 */
    private String compensateType;
    @NotBlank
    private String reason;
}
