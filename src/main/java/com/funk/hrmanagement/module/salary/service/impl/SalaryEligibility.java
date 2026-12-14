package com.funk.hrmanagement.module.salary.service.impl;

import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.employee.entity.Employee;

import java.time.LocalDate;
import java.time.YearMonth;

/** Leave and retirement dates are inclusive, as in attendance. */
final class SalaryEligibility {
    private SalaryEligibility() {}

    static void requireEligible(Employee employee, YearMonth month) {
        LocalDate hired = employee.getHireDate();
        LocalDate left = employee.getLeaveDate();
        Integer status = employee.getStatus();
        if (hired == null || status == null || status < 1 || status > 4
                || (status >= 3 && left == null) || (left != null && left.isBefore(hired))) {
            throw new BusinessException("入离职信息不完整或有误，请先核对员工档案");
        }
        if (hired.isAfter(month.atEndOfMonth()) || (left != null && left.isBefore(month.atDay(1)))) {
            throw new BusinessException("该员工在核算月份内没有在职日期");
        }
    }
}
