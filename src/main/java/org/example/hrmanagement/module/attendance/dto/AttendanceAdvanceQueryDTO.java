package org.example.hrmanagement.module.attendance.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.example.hrmanagement.common.dto.PageQuery;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
public class AttendanceAdvanceQueryDTO extends PageQuery {

    private Integer status;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateTo;
}