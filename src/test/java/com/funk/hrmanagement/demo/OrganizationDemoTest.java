package com.funk.hrmanagement.demo;

import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.module.attendance.dto.AttendanceAppealCreateDTO;
import com.funk.hrmanagement.module.attendance.dto.FieldWorkCreateDTO;
import com.funk.hrmanagement.module.attendance.dto.OvertimeCreateDTO;
import com.funk.hrmanagement.module.attendance.service.AttendanceAdvanceService;
import com.funk.hrmanagement.module.contract.dto.ContractRenewDTO;
import com.funk.hrmanagement.module.contract.service.ContractService;
import com.funk.hrmanagement.module.leave.dto.LeaveRequestCreateDTO;
import com.funk.hrmanagement.module.leave.service.LeaveService;
import com.funk.hrmanagement.module.personnel.dto.PersonnelChangeCreateDTO;
import com.funk.hrmanagement.module.personnel.service.PersonnelChangeService;
import com.funk.hrmanagement.module.salary.dto.SalaryBatchGenerateDTO;
import com.funk.hrmanagement.module.salary.service.SalaryService;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 仅显式选择此测试并指定专用空库时才写入演示数据；不进入应用包或 Flyway 迁移。 */
@SpringBootTest(properties = {
        "spring.datasource.url=${HR_DEMO_URL}", "spring.datasource.username=${HR_DEMO_USER:root}",
        "spring.datasource.password=${HR_DEMO_DB_PASSWORD}", "spring.flyway.enabled=true",
        "HR_BOOTSTRAP_ADMIN_PASSWORD=", "hr.workflow.mail-enabled=false", "hr.workflow.reconcile-delay-ms=3600000",
        "spring.mail.host=127.0.0.1", "spring.mail.port=1", "spring.mail.username=",
        "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl"
})
@EnabledIfEnvironmentVariable(named = "HR_DEMO_URL",
        matches = "jdbc:mysql://(localhost|127[.]0[.]0[.]1):[0-9]+/hr_demo[0-9]*([?].*)?")
@EnabledIfEnvironmentVariable(named = "HR_DEMO_PASSWORD", matches = ".{12,}")
class OrganizationDemoTest {
    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;
    @Autowired WorkflowService workflow;
    @Autowired PersonnelChangeService personnel;
    @Autowired AttendanceAdvanceService attendance;
    @Autowired ContractService contracts;
    @Autowired LeaveService leave;
    @Autowired SalaryService salary;

    record Staff(long user, long id, long dept, String role, int base) {}
    private final Map<String, Staff> staff = new LinkedHashMap<>();
    private final Map<Long, Staff> people = new HashMap<>();
    private final Map<String, Long> depts = new HashMap<>();
    private final List<Staff> workers = new ArrayList<>();
    private final LocalDate today = LocalDate.now();
    private String hash;

    /** 在 Spring 启动和 Flyway 升级之前拒绝非空目标。 */
    @BeforeAll
    static void requireFreshSchema() {
        var source = new DriverManagerDataSource(System.getenv("HR_DEMO_URL"),
                System.getenv().getOrDefault("HR_DEMO_USER", "root"), System.getenv("HR_DEMO_DB_PASSWORD"));
        var check = new JdbcTemplate(source);
        assertThat(check.queryForObject("SELECT DATABASE()", String.class)).matches("hr_demo[0-9]*");
        assertThat(check.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()", Long.class))
                .as("演示库必须为空，请使用新的 hr_demo 库名").isZero();
    }

    @Test
    void populateEmptyDemoDatabase() {
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).matches("hr_demo[0-9]*");
        hash = passwords.encode(System.getenv("HR_DEMO_PASSWORD"));
        try {
            new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                for (String table : List.of("sys_user", "hr_employee", "wf_task", "hr_project", "hr_salary",
                        "hr_attendance", "hr_task", "hr_personnel_change", "hr_leave_request")) {
                    assertThat(count("SELECT COUNT(*) FROM " + table)).as("必须使用新的演示库 " + table).isZero();
                }
                assertThat(count("SELECT COUNT(*) FROM sys_department")).isEqualTo(6);
                account("admin", null, "SUPER_ADMIN");
                organization();
                records();
                requests();
                alignHistory();
                login(staff.get("payroll"));
                var batch = new SalaryBatchGenerateDTO();
                batch.setSalaryMonth(YearMonth.now().minusMonths(1).toString());
                var result = salary.generateBatch(batch);
                assertThat(result.getErrors()).isEmpty();
                assertThat(result.getSuccess()).isEqualTo(staff.size());
                // 演示历史不在之后启动应用时补发邮件或触发超时提醒。
                db.update("UPDATE wf_delivery SET mail_state='SKIPPED' WHERE mail_state='QUEUED'");
                db.update("UPDATE wf_task SET route_version=0");
                verify();
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void organization() {
        department(null, "ROOT", "公司总部", "总经理", "chief");
        department("ROOT", "TECH", "技术部", "技术总监", "tech");
        team("TECH", "DEV_TEAM", "开发部", "开发部经理", "devlead", "客户协同平台",
                "Java开发工程师", "前端开发工程师", "高级开发工程师", "初级开发工程师", "Python开发工程师");
        team("TECH", "TEST_TEAM", "测试部", "测试部经理", "testlead", "自动化回归体系",
                "测试工程师", "自动化测试工程师", "性能测试工程师");
        team("TECH", "OPS", "运维部", "运维部经理", "opslead", "监控告警治理",
                "运维工程师", "平台工程师", "数据库工程师");
        team("TECH", "DATA", "数据部", "数据部经理", "datalead", "经营分析数据集市",
                "数据分析师", "数据开发工程师", "算法工程师");
        department("ROOT", "PROD", "产品部", "产品总监", "product");
        team("PROD", "PLAN", "产品规划组", "产品负责人", "planlead", "移动工作台改版",
                "产品经理", "产品助理", "需求分析师");
        team("PROD", "DESIGN", "用户体验组", "设计主管", "designlead", "设计规范升级",
                "UI设计师", "交互设计师", "用户研究员");
        department("ROOT", "HR", "人力资源部", "人力资源总监", "hr");
        team("HR", "HIRING", "招聘组", "招聘主管", "hiringlead", "校园招聘", "招聘专员");
        team("HR", "COMP", "薪酬绩效组", "薪酬主管", "complead", "季度调薪核对", "薪酬专员");
        team("HR", "ER", "员工关系组", "员工关系主管", "erlead", "员工体验调研", "员工关系专员");
        team("HR", "SSC", "人事共享服务组", "共享服务主管", "ssclead", "入职材料数字化", "HR共享专员");
        department("ROOT", "FIN", "财务部", "财务总监", "finance");
        team("FIN", "ACCT", "核算组", "核算主管", "acctlead", "月度关账优化",
                "会计", "出纳", "税务专员");
        team("FIN", "BUDGET", "预算组", "预算主管", "budgetlead", "年度预算编制",
                "财务分析师", "预算专员");
        department("ROOT", "MKT", "市场部", "市场总监", "marketing");
        team("MKT", "BRAND", "品牌组", "品牌主管", "brandlead", "品牌形象升级", "品牌策划", "视觉设计师", "活动策划");
        team("MKT", "GROWTH", "增长组", "增长主管", "growthlead", "渠道转化提升", "投放专员", "新媒体运营", "内容编辑");
        department("ROOT", "SALES", "销售部", "销售总监", "sales");
        team("SALES", "EAST", "华东销售组", "华东区域经理", "eastlead", "华东客户拓展", "大客户代表", "销售顾问", "销售助理");
        team("SALES", "SOUTH", "华南销售组", "华南区域经理", "southlead", "华南渠道建设", "渠道专员", "商务顾问", "销售代表");
        department("ROOT", "ADMIN", "行政部", "行政总监", "adminlead");
        team("ADMIN", "OFFICE", "综合事务组", "行政主管", "officelead", "办公空间改造", "行政专员", "采购专员");
        team("ADMIN", "SUPPLY", "资产管理组", "资产主管", "supplylead", "固定资产盘点", "资产专员", "仓储专员");
        department("ROOT", "SERV", "客户服务部", "客服总监", "service");
        team("SERV", "CARE", "客户成功组", "客户成功主管", "carelead", "客户满意度提升", "客户成功顾问", "续费专员");
        team("SERV", "SUPPORT", "服务支持组", "服务支持主管", "supportlead", "工单响应提速", "技术支持工程师", "客服专员");
    }

    private void department(String parent, String code, String name, String job, String account) {
        long parentId = parent == null ? 0 : depts.get(parent);
        db.update("""
                INSERT INTO sys_department(parent_id,dept_code,dept_name,sort_order)
                VALUES (?,?,?,?) ON DUPLICATE KEY UPDATE parent_id=?,dept_name=?
                """, parentId, code, name, depts.size(), parentId, name);
        long id = count("SELECT id FROM sys_department WHERE dept_code=?", code);
        depts.put(code, id);
        String role = code.equals("HR") ? "HR_ADMIN" : "DEPT_MANAGER";
        int base = parent == null ? 40000 : parent.equals("ROOT") ? 28000 : 19000;
        long position = position(code, 0, id, job, role, base);
        Staff manager = employee(account, id, position, role, base);
        db.update("UPDATE sys_department SET leader_id=? WHERE id=?", manager.id, id);
    }

    private void team(String parent, String code, String name, String job, String account, String project, String... jobs) {
        department(parent, code, name, job, account);
        Staff leader = staff.get(account);
        String role = switch (code) {
            case "SSC" -> "HR_SSC";
            case "ER" -> "HR_ER";
            case "COMP" -> "HR_COMP";
            case "HIRING" -> "INTERVIEWER";
            default -> "EMPLOYEE";
        };
        int members = parent.equals("HR") ? 2 : 14;
        List<Staff> team = new ArrayList<>();
        for (int i = 0; i < jobs.length; i++) {
            int base = (parent.equals("TECH") ? 13000 : 9000) + (i % 3) * 1200;
            long post = position(code, i + 1, leader.dept, jobs[i], role, base);
            for (int j = i; j < members; j += jobs.length) {
                String username = code.toLowerCase(java.util.Locale.ROOT) + (j + 1);
                if (j == 0) username = switch (code) {
                    case "DEV_TEAM" -> "developer";
                    case "TEST_TEAM" -> "tester";
                    case "COMP" -> "payroll";
                    case "ER" -> "relations";
                    case "SSC" -> "shared";
                    case "HIRING" -> "recruiter";
                    default -> username;
                };
                Staff person = employee(username, leader.dept, post, role, base);
                team.add(person);
                if (role.equals("EMPLOYEE")) workers.add(person);
            }
        }
        project(leader, team, project);
    }

    private long position(String code, int index, long dept, String title, String role, int salary) {
        String oldCode = switch (title) {
            case "人力资源总监" -> "HR_MGR";
            case "技术总监" -> "TECH_MGR";
            case "高级开发工程师" -> "DEV";
            case "初级开发工程师" -> "DEV_JR";
            case "财务总监" -> "FIN_MGR";
            case "会计" -> "ACCNT";
            case "产品经理" -> "PM";
            case "产品助理" -> "PM_ASST";
            case "市场总监" -> "MKT_MGR";
            case "招聘专员" -> "HR_SPEC";
            case "测试工程师" -> "QA";
            case "HR共享专员" -> "HR_SSC";
            case "薪酬专员" -> "HR_COMP_P";
            case "员工关系专员" -> "HR_ER_P";
            default -> "DEMO_" + code + "_" + index;
        };
        db.update("""
                INSERT INTO sys_position(position_code,position_name,dept_id,level) VALUES(?,?,?,?)
                ON DUPLICATE KEY UPDATE position_name=?,dept_id=?,level=?
                """, oldCode,title,dept,index == 0 ? 3 : 1,title,dept,index == 0 ? 3 : 1);
        long id = count("SELECT id FROM sys_position WHERE position_code=?", oldCode);
        db.update("""
                INSERT INTO hr_position_role_dict(position_id,role_code,status,remark) VALUES(?,?,1,?)
                ON DUPLICATE KEY UPDATE role_code=?,remark=?
                """,id,role,title,role,title);
        db.update("""
                INSERT INTO hr_salary_base_dict(position_id,base_salary,status,remark) VALUES(?,?,1,?)
                ON DUPLICATE KEY UPDATE base_salary=?,remark=?
                """,id,salary,title,salary,title);
        return id;
    }

    private Staff employee(String username, long dept, long post, String role, int base) {
        int i = staff.size();
        String[] first = {"明远","若溪","晓晨","梓涵","文博","欣然","嘉宁","云舒","思源","清越","书言","雨桐","景行","语嫣","嘉树","锦言"};
        String surname = "陈林黄赵王李周吴徐孙杨张郑许何刘方蒋韩唐".substring(i % 20, i % 20 + 1);
        String name = surname + first[(i / 20 + i % 20) % first.length];
        String no = "D%04d".formatted(i + 1);
        LocalDate hire = today.minusMonths(8L + (i * 7L % 80));
        db.update("""
                INSERT INTO hr_employee(emp_no,name,gender,dept_id,position_id,email,hire_date,status,probation_end)
                VALUES(?,?,?,?,?,?,?,1,?)
                """, no,name,1+i%2,dept,post,username + "@demo.invalid",hire,hire.plusMonths(3));
        long emp = count("SELECT id FROM hr_employee WHERE emp_no=?",no);
        Staff person = new Staff(account(username, emp, role), emp, dept, role, base);
        staff.put(username, person);
        people.put(emp, person);
        db.update("""
                INSERT INTO hr_contract(contract_no,employee_id,contract_type,start_date,end_date,sign_date,status)
                VALUES(?,?,1,?,?,?,'ACTIVE')
                ""","HT-" + no,emp,hire,today.plusDays(50L + i),hire);
        return person;
    }

    private long account(String username, Long emp, String role) {
        db.update("INSERT INTO sys_user(username,password,employee_id) VALUES(?,?,?)",username,hash,emp);
        long user = count("SELECT id FROM sys_user WHERE username=?",username);
        db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",user,role);
        return user;
    }

    private void project(Staff leader, List<Staff> team, String name) {
        db.update("""
                INSERT INTO hr_project(name,owner_id,dept_id,status,progress,start_date,end_date)
                VALUES(?,?,?,1,50,?,?)
                """,name,leader.id,leader.dept,today.minusDays(28),today.plusDays(28));
        long id = count("SELECT id FROM hr_project WHERE name=?",name);
        db.update("INSERT INTO hr_project_member(project_id,employee_id) VALUES(?,?)",id,leader.id);
        for (Staff member : team) db.update("INSERT INTO hr_project_member(project_id,employee_id) VALUES(?,?)",id,member.id);
        String[] phases = {"调研","策划","实施","验收"};
        String[] steps = {"整理需求","核对资料","阶段评审","提交阶段报告"};
        for (int j = 0; j < 16; j++) {
            int status = j < 6 ? 2 : j < 10 ? 1 : 0;
            int progress = status == 2 ? 100 : status == 1 ? 50 : 0;
            String title = name + " · " + phases[j/4] + " · " + steps[j%4];
            LocalDate start = today.plusDays(j < 10 ? -28 + 3L * j : 1 + 3L * (j - 10));
            db.update("""
                    INSERT INTO hr_task(title,project_id,creator_id,dept_id,priority,status,start_time,due_time)
                    VALUES(?,?,?,?,?,?,?,?)
                    """,title,id,leader.id,leader.dept,1+j%3,status,start.atTime(9,0),start.plusDays(9).atTime(18,0));
            db.update("""
                    INSERT INTO hr_task_assignee(task_id,employee_id,status,progress,accept_time,finish_time,progress_confirmed)
                    SELECT id,?,?,?,?,?,? FROM hr_task WHERE project_id=? AND title=?
                    """,team.get(j%team.size()).id,status,progress,status == 0 ? null : start.atTime(9,30),
                    status == 2 ? start.plusDays(3).atTime(17,0) : null,status == 2 ? 1 : 0,id,title);
        }
    }

    private void records() {
        db.update("""
                INSERT INTO hr_leave_balance(employee_id,leave_type_id,year,quota_days,used_days,pending_days)
                SELECT e.id,t.id,YEAR(CURRENT_DATE),t.max_days,0,0 FROM hr_employee e
                CROSS JOIN hr_leave_type t WHERE t.status=1 AND t.max_days IS NOT NULL
                """);
        for (var day = today.minusMonths(1).withDayOfMonth(1); day.isBefore(today); day = day.plusDays(1)) {
            if (day.getDayOfWeek().getValue() > 5) continue;
            db.update("""
                    INSERT INTO hr_attendance(employee_id,attend_date,check_in,check_out,status,work_hours)
                    SELECT id,?,IF(MOD(id + DAYOFYEAR(?),47)=0,'09:12:00','09:00:00'),'18:00:00',
                    IF(MOD(id + DAYOFYEAR(?),47)=0,2,1),IF(MOD(id + DAYOFYEAR(?),47)=0,8.8,9)
                    FROM hr_employee
                    """,day,day,day,day);
        }
    }

    private void requests() {
        for (int i = 0; i < workers.size(); i++) {
            Staff employee = workers.get(i);
            login(employee);
            int kind = i % 7;
            String type;
            int stage = i % 10;
            LocalDate submitted = weekday(today.minusDays(1L + ((i * 11 + 3) % 13)), -1);
            LocalDate next = weekday(today.plusDays(2L + i % 19), 1);
            if (stage >= 7 && (kind == 2 || kind == 3)) {
                submitted = weekday(today.minusDays(8L + i % 10), -1);
                next = weekday(submitted.plusDays(2), 1);
            }
            if (kind == 0) {
                type = "LEAVE";
                var dto = new LeaveRequestCreateDTO();
                dto.setLeaveTypeId(count("SELECT id FROM hr_leave_type WHERE type_name='年假' LIMIT 1"));
                dto.setDays(BigDecimal.ONE);
                dto.setStartTime(next.atTime(9,0));
                dto.setEndTime(next.atTime(18,0));
                dto.setReason(i % 2 == 0 ? "家庭事务，已安排同事代班" : "个人休假，工作已交接");
                leave.requestLeave(dto);
            } else if (kind == 1 || kind == 6) {
                type = "PERSONNEL";
                var dto = new PersonnelChangeCreateDTO();
                dto.setEmployeeId(employee.id);
                dto.setChangeType(kind == 1 ? 2 : 1);
                dto.setEffectiveDate(next);
                if (kind == 1) {
                    dto.setNewSalary(BigDecimal.valueOf(employee.base+800L));
                    dto.setReason("季度考核优秀，申请调整岗位薪资");
                } else {
                    Staff target = workers.get((i+15)%workers.size());
                    dto.setToDeptId(target.dept);
                    dto.setToPositionId(count("SELECT position_id FROM hr_employee WHERE id=?",target.id));
                    dto.setReason("内部岗位轮换，已与接收团队沟通");
                }
                personnel.create(dto);
            } else if (kind == 2) {
                type = "OVERTIME";
                var dto = new OvertimeCreateDTO();
                dto.setWorkDate(next);
                dto.setStartTime(LocalTime.of(18,30));
                dto.setEndTime(LocalTime.of(20,30));
                dto.setCompensateType("LEAVE");
                dto.setReason("阶段成果验收及交付");
                attendance.createOvertime(dto);
            } else if (kind == 3) {
                type = "FIELD";
                var dto = new FieldWorkCreateDTO();
                dto.setWorkDate(next);
                dto.setLocation(i%2 == 0 ? "总部会议中心" : "客户办公园区");
                dto.setReason("跨部门业务交流");
                attendance.createFieldWork(dto);
            } else if (kind == 4) {
                type = "MAKEUP";
                LocalDate day = weekday(submitted.minusDays(1), -1);
                db.update("UPDATE hr_attendance SET check_out=NULL,work_hours=NULL WHERE employee_id=? AND attend_date=?",employee.id,day);
                var dto = new AttendanceAppealCreateDTO();
                dto.setAttendDate(day);
                dto.setCheckOut(LocalTime.of(18,0));
                dto.setToStatus(1);
                dto.setReason("外出开会，返回后忘记签退");
                attendance.createAppeal(dto);
            } else {
                type = "CONTRACT_RENEW";
                login(staff.get(i % 2 == 0 ? "shared" : "ssc2"));
                var dto = new ContractRenewDTO();
                dto.setNewEndDate(today.plusYears(3));
                dto.setEffectiveDate(next);
                dto.setRemark("原合同即将到期，申请续签");
                contracts.startRenew(count("SELECT id FROM hr_contract WHERE employee_id=?", employee.id), dto);
            }
            long id = count("SELECT biz_id FROM wf_task WHERE subject_emp_id=? AND biz_type=? AND node_seq=1",employee.id,type);
            long manager = count("SELECT leader_id FROM sys_department WHERE id=?",employee.dept);
            if (stage >= 2) {
                login(people.get(manager));
                workflow.approveCurrent(type,id,stage != 2,stage == 2 ? "请补充业务安排后重新提交" : "已核实，同意");
            }
            if (stage >= 6) {
                login(staff.get(switch (kind) {
                    case 1 -> "payroll";
                    case 5 -> i % 2 == 0 ? "ssc2" : "shared";
                    default -> "relations";
                }));
                workflow.approveCurrent(type,id,stage != 6,stage == 6 ? "请补齐相关材料" : "核对通过");
            }
            LocalDateTime created = submitted.atTime(9 + i % 5, (i * 13) % 60);
            LocalDateTime reviewed = created.plusMinutes(15L + i % 45);
            LocalDateTime closed = stage == 2 ? reviewed : reviewed.plusMinutes(22L + i % 73);
            db.update("""
                    UPDATE wf_task SET created_at=?,
                    activated_at=IF(activated_at IS NULL,NULL,IF(node_seq=1,?,?)),
                    acted_at=IF(acted_at IS NULL,NULL,IF(node_seq=1,?,?))
                    WHERE biz_type=? AND biz_id=?
                    """,created,created,reviewed,reviewed,closed,type,id);
        }
    }

    /** 用相同的模拟时钟对齐业务单、流程和通知。未到的加班不产生已用工时。 */
    private void alignHistory() {
        for (var entry : Map.of("LEAVE","hr_leave_request", "FIELD","hr_field_work_request",
                "MAKEUP","hr_attendance_appeal", "OVERTIME","hr_overtime_request",
                "PERSONNEL","hr_personnel_change", "CONTRACT_RENEW","hr_contract_renew").entrySet()) {
            String approved = switch (entry.getKey()) {
                case "PERSONNEL" -> ", b.approved_at=IF(b.status=0,NULL,t.acted_at)";
                case "CONTRACT_RENEW" -> "";
                default -> ", b.approve_time=IF(b.status=0,NULL,t.acted_at)";
            };
            db.update("UPDATE " + entry.getValue() + " b JOIN wf_task t ON t.biz_type=? AND t.biz_id=b.id "
                    + "AND t.node_seq=2 SET b.created_at=t.created_at" + approved,entry.getKey());
        }
        db.update("""
                UPDATE wf_delivery d JOIN wf_task t ON d.task_id=t.id SET d.created_at=CASE d.event_code
                  WHEN 'PENDING' THEN t.activated_at WHEN 'CC' THEN t.created_at ELSE t.acted_at END
                """);
        db.update("""
                UPDATE sys_notification n JOIN wf_delivery d ON n.biz_id=d.task_id AND n.user_id=d.user_id
                AND n.biz_type=CONCAT('WF_',d.event_code) SET n.created_at=d.created_at
                """);
    }

    private static LocalDate weekday(LocalDate day, int step) {
        while (day.getDayOfWeek().getValue() > 5) day=day.plusDays(step);
        return day;
    }

    private void login(Staff who) {
        var login = new LoginUser(who.user, "demo");
        login.setEmployeeId(who.id);
        login.setDeptId(who.dept);
        login.setRoles(List.of(who.role));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(login,null,login.getAuthorities()));
    }

    private long count(String sql, Object... args) {
        return db.queryForObject(sql, Long.class, args);
    }

    private void verify() {
        assertThat(count("SELECT COUNT(*) FROM hr_employee")).isBetween(200L,300L);
        assertThat(count("SELECT COUNT(*) FROM hr_task")).isBetween(300L,500L);
        assertThat(count("SELECT COUNT(*) FROM wf_task WHERE node_seq=1")).isBetween(200L,500L);
        assertThat(count("SELECT COUNT(*) FROM sys_department WHERE leader_id IS NULL")).isZero();
        assertThat(count("SELECT COUNT(DISTINCT created_at) FROM wf_task")).isGreaterThan(100);
        assertThat(count("SELECT COUNT(*) FROM wf_task WHERE created_at>acted_at OR activated_at>acted_at OR acted_at>NOW()")).isZero();
        assertThat(count("SELECT COUNT(*) FROM hr_overtime_request WHERE status=1 AND work_date>=CURRENT_DATE")).isZero();
        assertThat(count("SELECT COUNT(*) FROM hr_task_assignee WHERE accept_time>NOW() OR finish_time>NOW()")).isZero();
        assertThat(count("""
                SELECT COUNT(*) FROM sys_department d LEFT JOIN hr_employee e ON d.leader_id=e.id AND e.dept_id=d.id
                LEFT JOIN sys_user u ON u.employee_id=e.id AND u.status=1
                WHERE u.id IS NULL OR e.status<>1
                """)).isZero();
        assertThat(count("""
                SELECT COUNT(*) FROM hr_employee e JOIN sys_position p ON e.position_id=p.id
                WHERE p.dept_id<>e.dept_id
                """)).isZero();
        assertThat(count("""
                SELECT COUNT(*) FROM wf_task t JOIN hr_employee e ON e.id=t.subject_emp_id
                JOIN sys_department d ON d.id=e.dept_id
                WHERE t.node_seq=1 AND (t.assignee_emp_id<>d.leader_id OR t.assignee_emp_id=e.id)
                """)).isZero();
        assertThat(count("""
                SELECT COUNT(*) FROM (SELECT biz_type,biz_id FROM wf_task
                WHERE status=0 GROUP BY biz_type,biz_id HAVING COUNT(activated_at)<>1) a
                """)).isZero();
        assertThat(count("SELECT COUNT(*) FROM wf_delivery WHERE mail_state='QUEUED'")).isZero();
        for (String name : List.of("devlead","payroll","shared","relations")) {
            login(staff.get(name));
            assertThat(workflow.pendingCount()).as(name).isPositive();
        }
    }
}
