package com.funk.hrmanagement.module.workflow;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.mail.BrandedMail;
import com.funk.hrmanagement.common.mail.MailService;
import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.module.auth.service.UserSettingService;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import com.funk.hrmanagement.module.workflow.service.WorkflowMailWorker;
import com.funk.hrmanagement.module.workflow.service.WorkflowNotifications;
import jakarta.mail.Multipart;
import org.springframework.test.util.ReflectionTestUtils;
import com.funk.hrmanagement.config.HrDatabaseTest;
import com.funk.hrmanagement.module.contract.dto.ContractRenewDTO;
import com.funk.hrmanagement.module.contract.service.ContractService;
import com.funk.hrmanagement.module.department.dto.DepartmentUpdateDTO;
import com.funk.hrmanagement.module.retire.dto.RetireCreateDTO;
import com.funk.hrmanagement.module.retire.service.RetireService;
import com.funk.hrmanagement.module.department.service.DepartmentService;
import com.funk.hrmanagement.module.employee.service.EmployeeService;
import com.funk.hrmanagement.module.leave.dto.LeaveRequestCreateDTO;
import com.funk.hrmanagement.module.leave.service.LeaveService;
import com.funk.hrmanagement.module.personnel.dto.PersonnelChangeCreateDTO;
import com.funk.hrmanagement.module.personnel.service.PersonnelChangeService;
import com.funk.hrmanagement.module.position.dto.PositionUpdateDTO;
import com.funk.hrmanagement.module.position.service.PositionService;
import com.funk.hrmanagement.module.workflow.service.WorkflowRouting;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import com.funk.hrmanagement.module.workflow.vo.WfTodoVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

@HrDatabaseTest
@Transactional
class WorkflowDatabaseTest {
    @Autowired JdbcTemplate db;
    @Autowired WorkflowService workflow;
    @Autowired WorkflowRouting routing;
    @Autowired EmployeeService employees;
    @Autowired PositionService positions;
    @Autowired DepartmentService departments;
    @Autowired PersonnelChangeService personnel;
    @Autowired LeaveService leave;
    @Autowired ContractService contracts;
    @Autowired RetireService retire;
    @Autowired WfTaskMapper tasks;
    @Autowired WorkflowNotifications notifications;
    @Autowired UserSettingService settings;

    static final long DEV = 93001L, MANAGER = 93002L, DIRECTOR = 93003L, PAYROLL = 93004L,
            ER = 93005L, SSC = 93006L, OTHER = 93007L, REPLACEMENT = 93008L;
    static final String TYPE = "PERSONNEL";

    @BeforeEach
    void setup() {
        db.update("INSERT INTO sys_department(id,parent_id,dept_name,dept_code,leader_id) VALUES (930,2,'开发部','WF_DEV',?)", MANAGER);
        db.update("UPDATE sys_department SET leader_id=? WHERE id=2", DIRECTOR);
        db.update("INSERT INTO sys_position(id,position_name,position_code,dept_id) VALUES (930,'开发工程师','WF_ENGINEER',930)");
        add(DEV, "EMPLOYEE", 930);
        add(MANAGER, "DEPT_MANAGER", 930);
        add(DIRECTOR, "DEPT_MANAGER", 2);
        add(PAYROLL, "HR_COMP", 3);
        add(ER, "HR_ER", 3);
        add(SSC, "HR_SSC", 3);
        add(OTHER, "EMPLOYEE", 3);
        add(REPLACEMENT, "DEPT_MANAGER", 930);
        login(DEV);
    }

    private void add(long id, String role, int dept) {
        db.update("""
                INSERT INTO hr_employee(id,emp_no,name,dept_id,position_id,hire_date,status,manager_employee_id,email)
                VALUES(?,?,?,?,?,'2023-01-01',1,?,?)
                """, id, "WF-" + id, "员工" + id, dept, dept == 930 ? 930 : dept == 2 ? 2 : 1, OTHER, id + "@test.invalid");
        db.update("INSERT INTO sys_user(id,username,password,employee_id) VALUES(?,?,?,?)", id + 100, "wf" + id, "unused", id);
        db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?", id + 100, role);
    }

    private void login(long id) {
        var user = new LoginUser(id + 100, "wf" + id);
        user.setEmployeeId(id);
        user.setDeptId(db.queryForObject("SELECT dept_id FROM hr_employee WHERE id=?", Long.class, id));
        user.setRoles(db.queryForList("SELECT r.role_code FROM sys_user_role a JOIN sys_role r ON r.id=a.role_id WHERE user_id=?",
                String.class, user.getUserId()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private long raiseFor(long subject) {
        var request = new PersonnelChangeCreateDTO();
        request.setEmployeeId(subject);
        request.setChangeType(2);
        request.setNewSalary(new BigDecimal("16400"));
        request.setEffectiveDate(LocalDate.now().plusDays(5));
        request.setReason("汇报绩效");
        return personnel.create(request);
    }

    private List<WfTodoVO> inbox(String scope) {
        return workflow.pageTodos(scope, null, new PageQuery()).getRecords();
    }

    private void pending(int n) {
        assertThat(workflow.pendingCount()).isEqualTo(n);
        assertThat(inbox("pending")).hasSize(n).allMatch(WfTodoVO::getActionableByMe);
    }

    private List<Long> recipients(String event) {
        return db.queryForList("SELECT user_id-100 FROM wf_delivery WHERE event_code=? ORDER BY id", Long.class, event);
    }

    @Test
    void payrollOnlyBecomesActionableAfterDepartmentManager() {
        long id = raiseFor(DEV);
        assertThat(recipients("PENDING")).containsExactly(MANAGER);
        assertThat(inbox("mine")).singleElement().extracting(WfTodoVO::getAssigneeHint).isEqualTo("员工" + MANAGER);
        login(PAYROLL);
        pending(0);
        assertThat(personnel.getDetail(id).getActionableByMe()).isFalse();
        assertThat(personnel.getDetail(id).getCancellableByMe()).isFalse();
        login(MANAGER);
        pending(1);
        var task = inbox("pending").get(0);
        workflow.approveTask(TYPE, id, task.getTaskId(), true, "同意");
        pending(0);
        assertThat(inbox("done")).hasSize(1);
        assertThat(recipients("PENDING")).containsExactly(MANAGER, PAYROLL);
        login(SSC);
        pending(0);
        assertThat(inbox("all")).hasSize(1);
        var masked = personnel.getDetail(id);
        assertThat(masked.getNewSalary()).isNull();
        assertThat(masked.getOldSalary()).isNull();
        assertThat(masked.getReason()).isNull();
        assertThat(masked.getCancellableByMe()).isFalse();
        assertThat(workflow.getFlowDetail(TYPE,id).getSummary()).doesNotContain("16400");
        login(PAYROLL);
        pending(1);
        workflow.approveCurrent(TYPE, id, true, "已核对");
        pending(0);
        assertThat(personnel.getDetail(id).getEffectiveByMe()).isTrue();
        assertThat(recipients("APPROVED")).containsExactly(DEV);
        login(ER);
        assertThat(personnel.getDetail(id).getEffectiveByMe()).isFalse();
        login(PAYROLL);
        personnel.effect(id);
        assertThat(recipients("APPLIED")).containsExactly(DEV);
        login(DEV);
        assertThat(inbox("mine")).singleElement().extracting(WfTodoVO::getEffectState).isEqualTo("APPLIED");
        assertThat(db.queryForObject("SELECT base_salary FROM hr_employee WHERE id=?", BigDecimal.class, DEV))
                .isEqualByComparingTo("16400");
    }

    @Test
    void correctionRoutesDelegatedRequestToSubjectDepartmentAndCopiesOnlySubject() {
        login(ER);
        assertThatThrownBy(() -> raiseFor(DEV)).isInstanceOf(BusinessException.class);
        login(PAYROLL);
        long id = raiseFor(DEV);
        assertThat(inbox("mine")).hasSize(1);
        assertThat(recipients("PENDING")).containsExactly(MANAGER);
        assertThat(recipients("CC")).containsExactly(DEV);
        login(DEV);
        assertThat(inbox("mine")).isEmpty();
        assertThat(inbox("cc")).hasSize(1);
        assertThat(workflow.getFlowDetail(TYPE,id).getApplicantName()).isEqualTo("员工" + PAYROLL);
        login(OTHER);
        assertThat(inbox("cc")).isEmpty();
        assertThatThrownBy(() -> workflow.getFlowDetail(TYPE,id)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> inbox("all")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> inbox("x")).isInstanceOf(BusinessException.class);
    }

    @Test
    void managerEscalationAndInactiveManagerIgnoreStaleEmployeeOverride() {
        login(MANAGER);
        raiseFor(MANAGER);
        assertThat(recipients("PENDING")).containsExactly(DIRECTOR);
        db.update("UPDATE sys_user SET status=0 WHERE employee_id=?", MANAGER);
        login(DEV);
        assertThat(employees.findById(DEV).getManagerEmployeeId()).isEqualTo(DIRECTOR);
        raiseFor(DEV);
        login(DIRECTOR);
        pending(2);
        assertThat(employees.list(new PageQuery(), null, null, null, null).getRecords())
                .anyMatch(e -> DEV == e.getId());
        raiseFor(DIRECTOR);
        pending(2);
        login(PAYROLL);
        pending(1);
    }

    @Test
    void handoverOnlyMovesActiveFirstLevelAndInvalidatesOldReminders() {
        long id = raiseFor(DEV);
        login(SSC);
        var dept = new DepartmentUpdateDTO();
        dept.setDeptName("开发部");
        dept.setLeaderId(REPLACEMENT);
        departments.updateDepartment(930L, dept);
        assertThat(recipients("PENDING")).containsExactly(MANAGER, REPLACEMENT);
        assertThat(routing.reconcile()).isZero();
        login(MANAGER);
        pending(0);
        login(REPLACEMENT);
        pending(1);
        assertThat(workflow.getFlowDetail(TYPE,id).getHandovers()).hasSize(1);
        db.update("UPDATE wf_task SET activated_at=DATE_SUB(NOW(),INTERVAL 3 DAY) WHERE node_seq=1");
        routing.remindOverdue();
        routing.remindOverdue();
        assertThat(recipients("REMINDER")).containsExactly(REPLACEMENT);
        workflow.approveCurrent(TYPE,id,false,"资料不全");
        assertThat(recipients("REJECTED")).containsExactly(DEV);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sys_notification WHERE biz_type IN ('WF_REMINDER','WF_PENDING') AND is_read=0",Integer.class)).isZero();
        login(PAYROLL);
        pending(0);
        login(DEV);
        assertThat(inbox("mine")).singleElement().extracting(WfTodoVO::getStatus).isEqualTo(2);
    }

    @Test
    void unrelatedHrCannotActOrWithdrawEvenUsingDirectServiceCalls() {
        long id = raiseFor(DEV);
        login(ER);
        assertThatThrownBy(() -> personnel.cancel(id)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> workflow.approveCurrent(TYPE,id,true,null)).isInstanceOf(BusinessException.class);
        login(MANAGER);
        long clicked = inbox("pending").get(0).getTaskId();
        workflow.approveCurrent(TYPE,id,true,null);
        login(PAYROLL);
        assertThatThrownBy(() -> workflow.approveTask(TYPE,id,clicked,true,null)).isInstanceOf(BusinessException.class);
        workflow.approveCurrent(TYPE,id,true,null);
        login(ER);
        assertThatThrownBy(() -> personnel.effect(id)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> personnel.cancel(id)).isInstanceOf(BusinessException.class);
    }

    @Test
    void leaveWithdrawalClearsInboxAndCancelsUnsentEmail() {
        var day = LocalDate.now().plusDays(10);
        var request = new LeaveRequestCreateDTO();
        request.setLeaveTypeId(2L);
        request.setStartTime(day.atTime(9, 0));
        request.setEndTime(day.atTime(18, 0));
        request.setDays(BigDecimal.ONE);
        request.setReason("请假测试");
        leave.requestLeave(request);
        var row = leave.getLeaveRequest(new PageQuery()).getRecords().get(0);
        assertThat(row.getCancellableByMe()).isTrue();
        assertThat(recipients("PENDING")).containsExactly(MANAGER);
        assertThat(db.queryForObject("SELECT link FROM sys_notification WHERE biz_type='WF_PENDING'",String.class))
                .isEqualTo("/hr/todo?bizType=LEAVE&bizId=" + row.getId());
        leave.cancelLeave(row.getId(), "取消");
        login(MANAGER);
        pending(0);
        assertThat(recipients("CANCELLED")).contains(MANAGER, DEV);
        assertThat(db.queryForObject("SELECT mail_state FROM wf_delivery WHERE event_code='PENDING'",String.class)).isEqualTo("OBSOLETE");
    }

    @Test
    void cannotMakeDepartmentItsOwnAncestor() {
        login(SSC);
        DepartmentUpdateDTO change = new DepartmentUpdateDTO();
        change.setDeptName("技术部");
        change.setParentId(930L);
        assertThatThrownBy(() -> departments.updateDepartment(2L,change)).isInstanceOf(BusinessException.class);
    }

    @Test
    void smtpRetriesOnceAndDeliversOnlyToSupervisorWithInlineLogo() throws Exception {
        db.update("UPDATE hr_employee SET name='王文博' WHERE id=?", DEV);
        db.update("UPDATE hr_employee SET name='黄晓晨',email='supervisor@example.test' WHERE id=?", MANAGER);
        long id = raiseFor(DEV);
        try (var server = new LocalSmtp()) {
            var mail = new MailService(server.sender(), new BrandedMail());
            ReflectionTestUtils.setField(mail, "from", "hr@example.test");
            ReflectionTestUtils.setField(mail, "webUrl", "https://hr.example.test/#");
            var worker = new WorkflowMailWorker(db, mail, tasks, notifications, settings);
            ReflectionTestUtils.setField(worker, "enabled", true);
            worker.drain();
            String state = "SELECT CONCAT(mail_state, attempts) FROM wf_delivery WHERE event_code='PENDING'";
            assertThat(db.queryForObject(state, String.class)).isEqualTo("RETRY1");
            login(MANAGER);
            pending(1);
            db.update("UPDATE wf_delivery SET next_attempt=NOW() WHERE mail_state='RETRY'");
            worker.drain();
            worker.drain();
            assertThat(db.queryForObject(state, String.class)).isEqualTo("SENT2");
            var received = server.message();
            assertThat(received.getAllRecipients()).hasSize(1);
            assertThat(received.getAllRecipients()[0].toString()).isEqualTo("supervisor@example.test");
            assertThat(received.getSubject()).isEqualTo("【人和云枢】【待您审批】调薪申请 #" + id);
            Multipart related = (Multipart) received.getContent();
            Multipart body = (Multipart) related.getBodyPart(0).getContent();
            String html = body.getBodyPart(1).getContent().toString();
            assertThat(html).contains("cid:hr-logo", "黄晓晨", "王文博", "直属上级初审",
                    "https://hr.example.test/#/hr/todo?bizType=PERSONNEL&amp;bizId=" + id)
                    .doesNotContain("16400", "汇报绩效");
            assertThat(related.getBodyPart(1).getHeader("Content-ID")).containsExactly("<hr-logo>");
        }
    }

    @Test
    void supervisorWithoutEmailStillGetsInboxAndNotification() throws Exception {
        db.update("UPDATE hr_employee SET email=NULL WHERE id=?", MANAGER);
        raiseFor(DEV);
        var worker = new WorkflowMailWorker(db, org.mockito.Mockito.mock(MailService.class), tasks, notifications, settings);
        ReflectionTestUtils.setField(worker, "enabled", true);
        worker.drain();
        assertThat(db.queryForObject("SELECT mail_state FROM wf_delivery WHERE event_code='PENDING'", String.class))
                .isEqualTo("SKIPPED");
        assertThat(db.queryForObject("SELECT user_id FROM sys_notification WHERE biz_type='WF_PENDING'", Long.class))
                .isEqualTo(MANAGER + 100);
        login(MANAGER);
        pending(1);
    }

    @Test
    void firstReviewerCannotAlsoHandleHrEvenWithASecondRole() {
        db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='HR_COMP'", MANAGER+100);
        long id = raiseFor(DEV);
        login(MANAGER);
        workflow.approveCurrent(TYPE, id, true, "建议按 16400 核定");
        pending(0);
        assertThat(recipients("PENDING")).containsExactly(MANAGER, PAYROLL);
        assertThat(workflow.getFlowDetail(TYPE, id).getActionableByMe()).isFalse();
        assertThatThrownBy(() -> workflow.approveCurrent(TYPE, id, true, null)).isInstanceOf(BusinessException.class);
        login(PAYROLL);
        pending(1);
        workflow.approveCurrent(TYPE, id, false, "16400 超出预算");
        login(SSC);
        assertThat(inbox("all")).singleElement().extracting(WfTodoVO::getRemark).isNull();
        assertThat(workflow.getFlowDetail(TYPE, id).getNodes()).allMatch(n -> n.getRemark() == null);
        login(DEV);
        assertThat(workflow.getFlowDetail(TYPE, id).getNodes().get(1).getRemark()).contains("16400");
    }

    @Test
    void upgradesDoNotMailOldRequestsButLaterHandoverSendsNewTodo() {
        long id = raiseFor(DEV);
        db.update("UPDATE wf_task SET route_version=0,assignee_emp_id=? WHERE node_seq=1", DIRECTOR);
        db.update("DELETE FROM wf_delivery WHERE user_id=?", MANAGER+100);
        routing.initialize();
        assertThat(recipients("PENDING")).isEmpty();
        login(MANAGER);
        pending(1);
        db.update("UPDATE sys_department SET leader_id=? WHERE id=930", REPLACEMENT);
        assertThat(routing.reconcile()).isOne();
        assertThat(recipients("PENDING")).containsExactly(REPLACEMENT);
        login(REPLACEMENT);
        workflow.approveCurrent(TYPE, id, true, null);
        db.update("UPDATE sys_department SET leader_id=? WHERE id=930", MANAGER);
        assertThat(routing.reconcile()).isZero();
        login(PAYROLL);
        pending(1);
    }

    @Test
    void transferReassignsOnlyStillOpenManagerTasks() {
        long raise = raiseFor(DEV);
        var request = new PersonnelChangeCreateDTO();
        request.setEmployeeId(DEV);
        request.setChangeType(1);
        request.setToDeptId(2L);
        request.setToPositionId(3L);
        request.setEffectiveDate(LocalDate.now());
        long transfer = personnel.create(request);
        login(MANAGER);
        pending(2);
        workflow.approveCurrent(TYPE, transfer, true, "同意调岗");
        login(ER);
        workflow.approveCurrent(TYPE, transfer, true, "已确认接收部门");
        assertThat(employees.findById(DEV).getManagerEmployeeId()).isEqualTo(DIRECTOR);
        assertThat(personnel.getDetail(transfer).getStatus()).isEqualTo(4);
        login(MANAGER);
        pending(0);
        login(DIRECTOR);
        pending(1);
        assertThat(inbox("pending").get(0).getBizId()).isEqualTo(raise);
        assertThat(workflow.getFlowDetail(TYPE, raise).getHandovers()).hasSize(1);
    }

    @Test
    void renewalCreatorCanWithdrawButNeedsADifferentFinalReviewer() {
        final long otherSsc = 93009L;
        add(otherSsc, "HR_SSC", 3);
        login(SSC);
        db.update("""
                INSERT INTO hr_contract(id,contract_no,employee_id,start_date,end_date)
                VALUES (93001,'WF-RENEW',?,'2023-01-01',?)
                """, DEV, LocalDate.now().plusDays(4));
        var renewal = new ContractRenewDTO();
        renewal.setEffectiveDate(LocalDate.now().plusDays(5));
        renewal.setNewEndDate(LocalDate.now().plusYears(1));
        long id = contracts.startRenew(93001L, renewal);
        assertThat(contracts.listRenews(93001L).get(0).getWorkflow().cancellableByMe()).isTrue();
        login(otherSsc);
        assertThat(contracts.listRenews(93001L).get(0).getWorkflow().cancellableByMe()).isFalse();
        assertThatThrownBy(() -> contracts.cancelRenew(id)).isInstanceOf(BusinessException.class);
        login(MANAGER);
        workflow.approveCurrent("CONTRACT_RENEW", id, true, null);
        assertThat(recipients("PENDING")).containsExactly(MANAGER, otherSsc);
        login(SSC);
        pending(0);
        login(otherSsc);
        pending(1);
        workflow.approveCurrent("CONTRACT_RENEW", id, true, null);
        assertThat(contracts.listRenews(93001L).get(0).getWorkflow().effectiveByMe()).isTrue();
        login(ER);
        assertThat(contracts.listRenews(93001L).get(0).getWorkflow().effectiveByMe()).isFalse();
        assertThatThrownBy(() -> contracts.effectRenewNow(id)).isInstanceOf(BusinessException.class);
        login(otherSsc);
        contracts.effectRenewNow(id);
        assertThat(contracts.listRenews(93001L).get(0).getStatus()).isEqualTo(4);
    }

    @Test
    void retirementSubmittedOnBehalfOfWorkerCannotBeWithdrawnByArbitraryHr() {
        final long otherEr = 93009L;
        add(otherEr, "HR_ER", 3);
        login(ER);
        var retirement = new RetireCreateDTO();
        retirement.setEmployeeId(DEV);
        retirement.setRetireDate(LocalDate.now().plusDays(10));
        long id = retire.create(retirement);
        assertThat(recipients("PENDING")).containsExactly(MANAGER);
        assertThat(recipients("CC")).containsExactly(DEV);
        login(otherEr);
        assertThat(retire.list(DEV).get(0).getWorkflow().cancellableByMe()).isFalse();
        assertThatThrownBy(() -> retire.cancel(id)).isInstanceOf(BusinessException.class);
        login(ER);
        assertThat(retire.list(DEV).get(0).getWorkflow().cancellableByMe()).isTrue();
        retire.cancel(id);
        login(MANAGER);
        pending(0);
    }

    @Test
    void departmentAndPostCannotDivergeAfterReassignment() {
        login(SSC);
        var post = new PositionUpdateDTO();
        post.setPositionName("开发工程师");
        post.setDeptId(2L);
        assertThatThrownBy(() -> positions.update(930L,post)).isInstanceOf(BusinessException.class);
        login(DEV);
        var transfer = new PersonnelChangeCreateDTO();
        transfer.setEmployeeId(DEV);
        transfer.setChangeType(1);
        transfer.setToDeptId(2L);
        transfer.setToPositionId(930L);
        assertThatThrownBy(() -> personnel.create(transfer)).isInstanceOf(BusinessException.class);
        transfer.setToPositionId(3L);
        db.update("UPDATE sys_position SET status=0 WHERE id=3");
        assertThatThrownBy(() -> personnel.create(transfer)).isInstanceOf(BusinessException.class);
        assertThat(inbox("mine")).isEmpty();
    }

    @Test
    void renamingPreservesLeaderAndExplicitClearEscalatesThePendingRequest() {
        raiseFor(DEV);
        login(SSC);
        var update = new DepartmentUpdateDTO();
        update.setDeptName("软件开发部");
        departments.updateDepartment(930L, update);
        assertThat(employees.findById(DEV).getManagerEmployeeId()).isEqualTo(MANAGER);
        update.setLeaderId(null);
        departments.updateDepartment(930L, update);
        assertThat(employees.findById(DEV).getManagerEmployeeId()).isEqualTo(DIRECTOR);
        assertThat(recipients("PENDING")).containsExactly(MANAGER, DIRECTOR);
        login(MANAGER);
        pending(0);
        login(DIRECTOR);
        pending(1);
    }

    @Test
    void emptyRejectionOrOversizedCommentKeepsPendingTaskIntact() {
        long id = raiseFor(DEV);
        login(MANAGER);
        assertThatThrownBy(() -> workflow.approveCurrent(TYPE, id, false, "  "))
                .isInstanceOf(BusinessException.class).hasMessageContaining("驳回原因");
        assertThatThrownBy(() -> workflow.approveCurrent(TYPE, id, true, "同".repeat(256)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("255");
        pending(1);
        assertThat(recipients("REJECTED")).isEmpty();
    }

    @Test
    void leaveByManagerGoesToDirectorThenEmployeeRelations() {
        login(MANAGER);
        LocalDate day = LocalDate.now().plusDays(8);
        var request = new LeaveRequestCreateDTO();
        request.setLeaveTypeId(2L);
        request.setStartTime(day.atTime(9, 0));
        request.setEndTime(day.atTime(18, 0));
        request.setDays(BigDecimal.ONE);
        request.setReason("交接完毕");
        leave.requestLeave(request);
        long id = inbox("mine").get(0).getBizId();
        pending(0);
        login(DIRECTOR);
        pending(1);
        workflow.approveCurrent("LEAVE", id, true, "安排妥当");
        login(SSC);
        pending(0);
        login(ER);
        pending(1);
        assertThat(recipients("PENDING")).containsExactly(DIRECTOR, ER);
        workflow.approveCurrent("LEAVE", id, true, "已核对");
        assertThat(recipients("APPROVED")).containsExactly(MANAGER);
        login(MANAGER);
        assertThat(inbox("mine")).singleElement().extracting(WfTodoVO::getStatus).isEqualTo(1);
        assertThat(db.queryForObject("SELECT status FROM hr_leave_request WHERE id=?", Integer.class,id)).isOne();
    }
}
