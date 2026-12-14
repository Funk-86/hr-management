package com.funk.hrmanagement.module.attendance.service;

import java.time.LocalDate;

/**
 * 工作日未打卡自动记缺勤。
 */
public interface AttendanceAbsentMarkService {

    /** 按日期标记缺勤；返回影响行数。 */
    int markAbsentForDate(LocalDate date);

    /** 默认：昨天。 */
    int markAbsentForYesterday();
}
