package org.example.hrmanagement.common.util;

import java.time.LocalDate;
import java.time.Period;

/**
 * 司龄 / 有效工龄计算。
 */
public final class SeniorityUtil {

    private SeniorityUtil() {
    }

    /** 入职日至业务日的完整年数，不足一年为 0；入职日为空返回 0 */
    public static int companyYears(LocalDate hireDate, LocalDate asOf) {
        if (hireDate == null || asOf == null || asOf.isBefore(hireDate)) {
            return 0;
        }
        return Period.between(hireDate, asOf).getYears();
    }

    /** 有效工龄 = max(0, 司龄 + 调整年数) */
    public static int effectiveYears(LocalDate hireDate, Integer adjustYears, LocalDate asOf) {
        int adjust = adjustYears == null ? 0 : adjustYears;
        return Math.max(0, companyYears(hireDate, asOf) + adjust);
    }
}
