package com.funk.hrmanagement.module.salary;

import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.module.salary.dto.SalaryBatchGenerateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryCreateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryGenerateDTO;
import com.funk.hrmanagement.module.salary.service.SalaryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.funk.hrmanagement.config.HrDatabaseTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.stream.LongStream;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@HrDatabaseTest
class PayrollDatabaseTest {
    @Autowired SalaryService salaries;
    @Autowired JdbcTemplate db;

    @BeforeEach
    void login() {
        var admin = new LoginUser(1L, "test");
        admin.setEmployeeId(1L);
        admin.setRoles(List.of("HR_ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void payrollUsesEmploymentDatesForAutomaticAndExplicitSelections() {
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username='admin'", Integer.class)).isOne();
        db.update("""
                INSERT INTO hr_employee(id, emp_no, name, dept_id, position_id, hire_date, leave_date, status) VALUES
                    (101,'A','new',1,1,'2026-12-01',NULL,1),
                    (102,'B','left',1,1,'2025-01-01','2026-12-05',3),
                    (103,'C','past',1,1,'2025-01-01','2026-10-31',3),
                    (104,'D','retired',1,1,'2025-01-01','2026-11-01',4),
                    (105,'E','probation',1,1,'2026-11-30',NULL,2)
                """);
        var batch = new SalaryBatchGenerateDTO();
        batch.setSalaryMonth("2026-11");
        var result = salaries.generateBatch(batch);
        assertThat(result.getErrors()).isEmpty();
        assertThat(db.queryForList("SELECT employee_id FROM hr_salary WHERE salary_month='2026-11'", Long.class))
                .containsExactlyInAnyOrder(102L, 104L, 105L);
        batch.setEmployeeIds(List.of(101L, 102L, 103L, 999L));
        var repeat = salaries.generateBatch(batch);
        assertThat(repeat.getSuccess()).isZero();
        assertThat(repeat.getFailed()).isEqualTo(4);
        var preview = new SalaryGenerateDTO();
        preview.setEmployeeId(101L);
        preview.setSalaryMonth("2026-11");
        assertThatThrownBy(() -> salaries.previewGenerate(preview)).isInstanceOf(BusinessException.class);
        var create = new SalaryCreateDTO();
        create.setEmployeeId(103L);
        create.setSalaryMonth("2026-11");
        assertThatThrownBy(() -> salaries.createSalary(create)).isInstanceOf(BusinessException.class);
    }

    @Test
    void previewBatchAndApprovedRecalculationAgreeAcrossPageBoundaries() {
        // Keep this fixture outside November 2026, the full-month selection tested above.
        db.update("""
                INSERT INTO hr_employee(id, emp_no, name, dept_id, position_id, hire_date, status)
                WITH RECURSIVE seq AS (SELECT 0 n UNION ALL SELECT n+1 FROM seq WHERE n < 599)
                SELECT 10001+seq.n*2+k, CONCAT('BULK-',seq.n*2+k), 'Bulk', 1, 1, '2027-01-01', 1
                FROM seq CROSS JOIN (SELECT 0 k UNION ALL SELECT 1) halves
                """);
        db.update("""
                INSERT INTO hr_attendance(employee_id, attend_date, check_in, check_out, status)
                SELECT id, '2027-01-02', '09:15', '18:00', 2 FROM hr_employee WHERE id BETWEEN 10001 AND 11200
                """);
        db.update("""
                INSERT INTO hr_task_assignee(task_id,employee_id,status,progress_confirmed,score_bonus,finish_time)
                VALUES (1,10001,2,1,300,'2027-01-01'), (2,10001,2,0,200,'2027-01-01'),
                       (3,10001,2,1,99,'2027-02-01'), (4,10001,2,1,25,'2027-01-31 23:59:59')
                """);
        db.update("""
                INSERT INTO hr_task_hall_deduct(task_id,employee_id,amount,deduct_month)
                VALUES (1,10001,25,'2027-01')
                """);
        var preview = new SalaryGenerateDTO();
        preview.setEmployeeId(10001L);
        preview.setSalaryMonth("2027-01");
        var expected = salaries.previewGenerate(preview);
        assertThat(expected.getTaskBonus()).isEqualByComparingTo("325");
        assertThat(expected.getDeduction()).isEqualByComparingTo("75");
        var batch = new SalaryBatchGenerateDTO();
        batch.setSalaryMonth("2027-01");
        batch.setEmployeeIds(LongStream.rangeClosed(10001, 11200).boxed().toList());
        long started = System.nanoTime();
        var result = salaries.generateBatch(batch);
        System.out.println("Generated " + result.getSuccess() + " salaries in "
                + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) + " ms");
        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getSuccess()).isEqualTo(1200);
        Long id = db.queryForObject("SELECT id FROM hr_salary WHERE employee_id = 10001", Long.class);
        var statement = salaries.getSalaryById(id);
        assertThat(statement.getActualSalary()).isEqualByComparingTo(expected.getActualSalary());
        assertThat(statement.getTaskBonus()).isEqualByComparingTo("325");
        salaries.requestRecalculate(id, "change reward rules");
        salaries.setRewardEnabled("2027-01", false);
        salaries.approveRecalculate(id);
        var revised = salaries.getSalaryById(id);
        assertThat(revised.getTaskBonus()).isZero();
        assertThat(revised.getDeduction()).isEqualByComparingTo("50");
        assertThat(revised.getVersionNo()).isEqualTo(2);
        assertThat(revised.getAdjustPending()).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hr_salary_revision WHERE salary_id=?", Integer.class, id))
                .isOne();
    }

    @Test
    void pendingAdjustmentBlocksPaymentAndDeletionUntilDecision() {
        insertSalary(-301);
        salaries.requestRecalculate(-301L, "review");
        assertThatThrownBy(() -> salaries.paySalary(-301L, null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> salaries.deleteSalary(-301L)).isInstanceOf(BusinessException.class);
        salaries.rejectRecalculate(-301L, "no change");
        salaries.paySalary(-301L, null);
        assertThatThrownBy(() -> salaries.requestRecalculate(-301L, "late")).isInstanceOf(BusinessException.class);
    }

    @Test
    void concurrentRequestsCannotCreateTwoPendingAdjustmentsOrPayWhilePending() throws Exception {
        insertSalary(-402);
        race(() -> salaries.requestRecalculate(-402L, "first"), () -> salaries.requestRecalculate(-402L, "second"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hr_salary_adjust WHERE salary_id=-402 AND status=0",
                Integer.class)).isOne();
        insertSalary(-503);
        race(() -> salaries.requestRecalculate(-503L, "review"), () -> salaries.paySalary(-503L, null));
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM hr_salary s JOIN hr_salary_adjust a ON s.id=a.salary_id
                WHERE s.id=-503 AND s.status=1 AND a.status=0
                """, Integer.class)).isZero();
    }

    private void insertSalary(int id) {
        db.update("INSERT INTO hr_salary(id,employee_id,salary_month,status) VALUES (?,?, '2025-10',0)", id, id);
    }

    private void race(Runnable first, Runnable second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CyclicBarrier(2);
        try {
            var a = pool.submit(atBarrier(ready, first));
            var b = pool.submit(atBarrier(ready, second));
            assertThat(a.get(15, TimeUnit.SECONDS) + b.get(15, TimeUnit.SECONDS)).isOne();
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<Integer> atBarrier(CyclicBarrier ready, Runnable action) {
        return () -> {
            login();
            try {
                ready.await(10, TimeUnit.SECONDS);
                action.run();
                return 1;
            } catch (BusinessException expected) {
                return 0;
            } finally {
                logout();
            }
        };
    }
}
