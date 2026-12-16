package com.funk.hrmanagement.module;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.config.HrDatabaseTest;
import com.funk.hrmanagement.module.attendance.service.AttendanceService;
import com.funk.hrmanagement.module.attendance.vo.AttendanceVO;
import com.funk.hrmanagement.module.document.dto.ContractExpireQueryDTO;
import com.funk.hrmanagement.module.document.service.EmployeeDocumentService;
import com.funk.hrmanagement.module.document.vo.ContractExpireVO;
import com.funk.hrmanagement.module.employee.service.EmployeeService;
import com.funk.hrmanagement.module.employee.vo.EmployeeVO;
import com.funk.hrmanagement.module.salary.service.SalaryService;
import com.funk.hrmanagement.module.salary.vo.SalaryVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

@HrDatabaseTest
@Transactional
class PaginationDatabaseTest {
    @Autowired JdbcTemplate db;
    @Autowired EmployeeService employees;
    @Autowired EmployeeDocumentService documents;
    @Autowired AttendanceService attendance;
    @Autowired SalaryService salaries;

    @BeforeEach
    void setUp() {
        var user = new LoginUser(1L, "test");
        user.setRoles(List.of("HR_ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        db.update("""
                INSERT INTO hr_employee(id,emp_no,name,dept_id,position_id,hire_date,status,created_at)
                WITH RECURSIVE seq AS (SELECT 1 n UNION ALL SELECT n+1 FROM seq WHERE n<237)
                SELECT 80000+n,CONCAT('PAGE-',n),'Test',2,3,'2020-01-01',1,'2026-01-01 12:00:00' FROM seq
                """);
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    private PageQuery page(int number, int size) {
        PageQuery query = new PageQuery();
        query.setPageNum(number);
        query.setPageSize(size);
        return query;
    }

    @Test
    void unfilteredPagesStayDisjointAfterBulkImport() {
        db.update("""
                INSERT INTO hr_employee(id,emp_no,name,dept_id,position_id,hire_date,status,created_at)
                WITH RECURSIVE seq AS (SELECT 1 n UNION ALL SELECT n+1 FROM seq WHERE n<600)
                SELECT 90000+n+k,CONCAT('BULK-PAGE-',n+k),'Batch',2,3,'2020-01-01',1,'2099-01-01 12:00:00'
                FROM seq CROSS JOIN (SELECT 0 k UNION ALL SELECT 600) halves
                """);
        for (int size : List.of(10, 50, 100)) {
            for (int n = 1; n <= 1200 / size; n++) {
                var result = employees.list(page(n, size), null, null, null, null);
                long firstId = 90001 + (n - 1L) * size;
                assertThat(result.getRecords()).extracting(EmployeeVO::getId)
                        .containsExactlyElementsOf(LongStream.range(firstId, firstId + size).boxed().toList());
            }
        }
    }

    @Test
    void tiedEmployeePagesAndExportUseTheSameOrder() {
        var expected = LongStream.rangeClosed(80001, 80237).boxed().toList();
        for (int size : List.of(10, 20)) {
            List<Long> actual = new ArrayList<>();
            for (int n = 1; n <= (237 + size - 1) / size; n++) {
                var result = employees.list(page(n, size), null, null, "PAGE-", null);
                assertThat(result.getTotal()).isEqualTo(237);
                result.getRecords().forEach(row -> actual.add(row.getId()));
            }
            assertThat(actual).containsExactlyElementsOf(expected);
        }
        assertThat(employees.listForExport(null, null, "PAGE-", null))
                .extracting(EmployeeVO::getId).containsExactlyElementsOf(expected);
    }

    @Test
    void sameDayAndSameMonthRemainStableAcrossPages() {
        db.update("""
                INSERT INTO hr_attendance(id,employee_id,attend_date)
                SELECT id,id,'2099-09-01' FROM hr_employee WHERE emp_no LIKE 'PAGE-%'
                """);
        db.update("""
                INSERT INTO hr_salary(id,employee_id,salary_month)
                SELECT id,id,'2099-09' FROM hr_employee WHERE emp_no LIKE 'PAGE-%'
                """);
        for (int n = 1; n <= 3; n++) {
            var expected = LongStream.rangeClosed(80001, 80237).skip((n - 1) * 10L).limit(10).boxed().toList();
            assertThat(attendance.getAll(page(n, 10)).getRecords())
                    .extracting(AttendanceVO::getId).containsExactlyElementsOf(expected);
            assertThat(salaries.getSalaryAll(page(n, 10)).getRecords())
                    .extracting(SalaryVO::getId).containsExactlyElementsOf(expected);
        }
    }

    @Test
    void outOfRangePageKeepsTheFilteredTotalAndPageSize() {
        PageResult<EmployeeVO> result = employees.list(page(13, 20), null, null, "PAGE-", null);
        assertThat(result.getRecords()).isEmpty();
        assertThat(result.getTotal()).isEqualTo(237);
        assertThat(result.getPageNum()).isEqualTo(13);
        assertThat(result.getPageSize()).isEqualTo(20);
        assertThat(result.getPages()).isEqualTo(12);
    }

    @Test
    void expiringContractsFilterInactiveEmployeesBeforeCountingAndPaging() {
        db.update("UPDATE hr_employee SET status=3 WHERE id=80001");
        db.update("UPDATE hr_employee SET status=4 WHERE id=80002");
        db.update("UPDATE hr_employee SET deleted=1 WHERE id=80003");
        db.update("""
                INSERT INTO hr_employee_document(id,employee_id,doc_type,title,object_key,file_name,expire_date)
                SELECT id,id,1,'Contract',emp_no,'a.pdf',CURRENT_DATE FROM hr_employee WHERE id BETWEEN 80001 AND 80037
                """);
        var query = new ContractExpireQueryDTO();
        query.setPageSize(10);
        var result = documents.pageContractExpire(query);
        assertThat(result.getTotal()).isEqualTo(34);
        assertThat(result.getRecords()).extracting(ContractExpireVO::getEmployeeId)
                .containsExactlyElementsOf(LongStream.rangeClosed(80004, 80013).boxed().toList());
        query.setDeptId(2L);
        query.setKeyword("PAGE-");
        query.setPageNum(4);
        assertThat(documents.pageContractExpire(query).getRecords()).extracting(ContractExpireVO::getEmployeeId)
                .containsExactly(80034L, 80035L, 80036L, 80037L);
        query.setDeptId(3L);
        assertThat(documents.pageContractExpire(query).getTotal()).isZero();
    }
}
