package com.funk.hrmanagement.module.salary.service.impl;

import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.employee.entity.Employee;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SalaryEligibilityTest {
    @ParameterizedTest
    @CsvSource({
            "2024-02-29, ,2,true",
            "2024-03-01, ,1,false",
            "2023-02-01,2024-02-01,3,true",
            "2023-02-01,2024-01-31,3,false",
            "2023-02-01,2024-02-15,4,true",
            "2023-02-01, ,4,false",
            "2024-02-17,2024-02-05,3,false",
            ", ,1,false"
    })
    void monthOverlapIsInclusive(LocalDate hire, LocalDate leave, int status, boolean eligible) {
        Employee employee = new Employee();
        employee.setHireDate(hire);
        employee.setLeaveDate(leave);
        employee.setStatus(status);
        var february = YearMonth.of(2024, 2);
        if (eligible) {
            assertThatCode(() -> SalaryEligibility.requireEligible(employee, february)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> SalaryEligibility.requireEligible(employee, february))
                    .isInstanceOf(BusinessException.class);
        }
    }
}
