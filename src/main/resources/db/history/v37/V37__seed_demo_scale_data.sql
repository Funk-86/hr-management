-- ============================================================
-- V37: 演示/压测规模数据（完整业务周期，可重复执行）
-- 规模：员工/账号 >= 1200；考勤/薪资/请假/审批/项目任务等配套
-- 幂等：DEMO* / DEMOU* / democand* / 演示* 前缀
-- 默认密码 Emp@2024
-- ============================================================

SET SESSION cte_max_recursion_depth = 5000;

SET @pwd := '$2a$10$WSXiv68JniwFaDjW6CsfKenXbcOKVHBqDCOpgHAAKbmR7zRoHhYNm';
SET @emp_role := (SELECT id FROM sys_role WHERE role_code = 'EMPLOYEE' AND deleted = 0 LIMIT 1);
SET @cand_role := (SELECT id FROM sys_role WHERE role_code = 'CANDIDATE' AND deleted = 0 LIMIT 1);
SET @year := YEAR(CURDATE());

-- ------------------------------------------------------------
-- 0) 演示考勤组（成员挂靠用）
-- ------------------------------------------------------------
INSERT INTO hr_attendance_group (group_name, default_shift_id, dept_id, status, remark)
SELECT '演示标准考勤组', 1, NULL, 1, 'V37 demo group'
WHERE NOT EXISTS (SELECT 1 FROM hr_attendance_group WHERE group_name = '演示标准考勤组');

-- ------------------------------------------------------------
-- 1) 1200 名演示员工
-- ------------------------------------------------------------
INSERT INTO hr_employee (
    emp_no, name, gender, phone, email, dept_id, position_id,
    hire_date, probation_end, employment_type, status, base_salary, remark, deleted
)
WITH RECURSIVE seq AS (
    SELECT 1 AS n
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 1200
)
SELECT
    CONCAT('DEMO', LPAD(n, 4, '0')),
    CONCAT('演示员工', LPAD(n, 4, '0')),
    IF(MOD(n, 2) = 0, 2, 1),
    CONCAT('139', LPAD(n, 8, '0')),
    CONCAT('demo', LPAD(n, 4, '0'), '@example.com'),
    ELT(MOD(n - 1, 5) + 1, 2, 3, 4, 5, 6),
    CASE MOD(n - 1, 5)
        WHEN 0 THEN ELT(MOD(n - 1, 3) + 1, 2, 3, 4)
        WHEN 1 THEN ELT(MOD(n - 1, 2) + 1, 1, 10)
        WHEN 2 THEN ELT(MOD(n - 1, 2) + 1, 5, 6)
        WHEN 3 THEN ELT(MOD(n - 1, 2) + 1, 7, 8)
        ELSE 9
    END,
    DATE_SUB(CURDATE(), INTERVAL (90 + MOD(n, 800)) DAY),
    IF(MOD(n, 11) = 0, DATE_ADD(CURDATE(), INTERVAL 30 DAY), NULL),
    1,
    IF(MOD(n, 11) = 0, 2, IF(MOD(n, 97) = 0, 3, 1)),
    ROUND(7000 + MOD(n, 50) * 120, 2),
    'V37 demo scale seed',
    0
FROM seq
WHERE NOT EXISTS (
    SELECT 1 FROM hr_employee e
    WHERE e.emp_no = CONCAT('DEMO', LPAD(seq.n, 4, '0')) AND e.deleted = 0
);

-- 直属上级：按部门挂部门负责人，便于两级审批演示
UPDATE hr_employee e
JOIN sys_department d ON d.id = e.dept_id
SET e.manager_employee_id = COALESCE(d.leader_id, 2)
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.manager_employee_id IS NULL;

-- ------------------------------------------------------------
-- 2) 登录账号 + 员工角色
-- ------------------------------------------------------------
INSERT INTO sys_user (username, password, employee_id, status, deleted)
SELECT
    CONCAT('DEMOU', LPAD(CAST(SUBSTRING(e.emp_no, 5) AS UNSIGNED), 4, '0')),
    @pwd,
    e.id,
    1,
    0
FROM hr_employee e
WHERE e.emp_no LIKE 'DEMO%'
  AND e.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_user u
      WHERE u.username = CONCAT('DEMOU', LPAD(CAST(SUBSTRING(e.emp_no, 5) AS UNSIGNED), 4, '0'))
        AND u.deleted = 0
  );

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, @emp_role
FROM sys_user u
JOIN hr_employee e ON e.id = u.employee_id AND e.emp_no LIKE 'DEMO%'
WHERE u.username LIKE 'DEMOU%'
  AND u.deleted = 0
  AND @emp_role IS NOT NULL;

-- ------------------------------------------------------------
-- 3) 假期余额
-- ------------------------------------------------------------
INSERT INTO hr_leave_balance (employee_id, leave_type_id, year, quota_days, used_days, pending_days)
SELECT e.id, 1, @year, 10.0, MOD(e.id, 3), 0
FROM hr_employee e
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.status IN (1, 2)
  AND NOT EXISTS (
      SELECT 1 FROM hr_leave_balance b
      WHERE b.employee_id = e.id AND b.leave_type_id = 1 AND b.year = @year
  );

-- ------------------------------------------------------------
-- 4) 近 60 天工作日考勤（前 400 名员工）
-- ------------------------------------------------------------
INSERT INTO hr_attendance (employee_id, attend_date, check_in, check_out, status, work_hours, remark)
WITH RECURSIVE dseq AS (
    SELECT 0 AS n
    UNION ALL
    SELECT n + 1 FROM dseq WHERE n < 59
),
days AS (
    SELECT DATE_SUB(CURDATE(), INTERVAL n DAY) AS d
    FROM dseq
    WHERE WEEKDAY(DATE_SUB(CURDATE(), INTERVAL n DAY)) < 5
),
emps AS (
    SELECT id,
           ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_employee
    WHERE emp_no LIKE 'DEMO%' AND deleted = 0 AND status IN (1, 2)
)
SELECT
    e.id,
    d.d,
    CASE
        WHEN MOD(e.id + DAY(d.d), 17) = 0 THEN '09:25:00'
        WHEN MOD(e.id + DAY(d.d), 23) = 0 THEN NULL
        ELSE '09:00:00'
    END,
    CASE
        WHEN MOD(e.id + DAY(d.d), 23) = 0 THEN NULL
        WHEN MOD(e.id + DAY(d.d), 19) = 0 THEN '17:30:00'
        ELSE '18:00:00'
    END,
    CASE
        WHEN MOD(e.id + DAY(d.d), 23) = 0 THEN 4
        WHEN MOD(e.id + DAY(d.d), 17) = 0 THEN 2
        WHEN MOD(e.id + DAY(d.d), 19) = 0 THEN 3
        ELSE 1
    END,
    CASE
        WHEN MOD(e.id + DAY(d.d), 23) = 0 THEN NULL
        WHEN MOD(e.id + DAY(d.d), 19) = 0 THEN 7.5
        WHEN MOD(e.id + DAY(d.d), 17) = 0 THEN 7.6
        ELSE 8.0
    END,
    'V37 demo attendance'
FROM emps e
CROSS JOIN days d
WHERE e.rn <= 400
  AND NOT EXISTS (
      SELECT 1 FROM hr_attendance a WHERE a.employee_id = e.id AND a.attend_date = d.d
  );

-- ------------------------------------------------------------
-- 5) 请假 + 两级审批流
-- ------------------------------------------------------------
INSERT INTO hr_leave_request (
    employee_id, leave_type_id, start_time, end_time, days, reason, status,
    approver_id, approve_time, approve_remark
)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 600
),
emps AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_employee WHERE emp_no LIKE 'DEMO%' AND deleted = 0 AND status IN (1, 2)
),
cnt AS (SELECT COUNT(*) AS c FROM emps)
SELECT
    e.id,
    ELT(MOD(n, 3) + 1, 1, 2, 3),
    TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL (MOD(n, 20) - 10) DAY), '09:00:00'),
    TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL (MOD(n, 20) - 10) DAY), '18:00:00'),
    1.0,
    CONCAT('演示请假#', n),
    ELT(MOD(n, 4) + 1, 0, 1, 2, 3),
    IF(MOD(n, 4) IN (1, 2), 2, NULL),
    IF(MOD(n, 4) IN (1, 2), NOW(), NULL),
    IF(MOD(n, 4) = 1, '同意', IF(MOD(n, 4) = 2, '驳回演示', NULL))
FROM seq
CROSS JOIN cnt
JOIN emps e ON e.rn = MOD(n - 1, cnt.c) + 1
WHERE NOT EXISTS (
    SELECT 1 FROM hr_leave_request r WHERE r.reason = CONCAT('演示请假#', seq.n)
);

INSERT INTO wf_task (
    biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role,
    status, applicant_emp_id, created_at
)
SELECT
    'LEAVE', r.id, 1, 'MANAGER',
    COALESCE(e.manager_employee_id, d.leader_id, 2), NULL,
    0, r.employee_id, r.created_at
FROM hr_leave_request r
JOIN hr_employee e ON e.id = r.employee_id
LEFT JOIN sys_department d ON d.id = e.dept_id
WHERE r.reason LIKE '演示请假#%' AND r.status = 0
  AND NOT EXISTS (
      SELECT 1 FROM wf_task t WHERE t.biz_type = 'LEAVE' AND t.biz_id = r.id AND t.node_seq = 1
  );

INSERT INTO wf_task (
    biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role,
    status, applicant_emp_id, created_at
)
SELECT
    'LEAVE', r.id, 2, 'HR',
    NULL, 'HR_ER',
    0, r.employee_id, r.created_at
FROM hr_leave_request r
WHERE r.reason LIKE '演示请假#%' AND r.status = 0
  AND NOT EXISTS (
      SELECT 1 FROM wf_task t WHERE t.biz_type = 'LEAVE' AND t.biz_id = r.id AND t.node_seq = 2
  );

-- ------------------------------------------------------------
-- 6) 加班 / 补卡 / 外勤 + 审批流
-- ------------------------------------------------------------
INSERT INTO hr_overtime_request (
    employee_id, work_date, start_time, end_time, hours, compensate_type, pay_rate, reason, status
)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 400
),
emps AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_employee WHERE emp_no LIKE 'DEMO%' AND deleted = 0 AND status IN (1, 2)
),
cnt AS (SELECT COUNT(*) AS c FROM emps)
SELECT
    e.id,
    DATE_SUB(CURDATE(), INTERVAL MOD(n, 30) DAY),
    '19:00:00', '21:00:00', 2.0, 'PAY', 1.5,
    CONCAT('演示加班#', n),
    ELT(MOD(n, 3) + 1, 0, 1, 2)
FROM seq
CROSS JOIN cnt
JOIN emps e ON e.rn = MOD(n - 1, cnt.c) + 1
WHERE NOT EXISTS (
    SELECT 1 FROM hr_overtime_request o WHERE o.reason = CONCAT('演示加班#', seq.n)
);

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'OVERTIME', o.id, 1, 'MANAGER', COALESCE(e.manager_employee_id, d.leader_id, 2), NULL, 0, o.employee_id
FROM hr_overtime_request o
JOIN hr_employee e ON e.id = o.employee_id
LEFT JOIN sys_department d ON d.id = e.dept_id
WHERE o.reason LIKE '演示加班#%' AND o.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='OVERTIME' AND t.biz_id=o.id AND t.node_seq=1);

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'OVERTIME', o.id, 2, 'HR', NULL, 'HR_ER', 0, o.employee_id
FROM hr_overtime_request o
WHERE o.reason LIKE '演示加班#%' AND o.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='OVERTIME' AND t.biz_id=o.id AND t.node_seq=2);

INSERT INTO hr_attendance_appeal (
    employee_id, attend_date, from_status, to_status, check_in, check_out, reason, status
)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 200
),
emps AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_employee WHERE emp_no LIKE 'DEMO%' AND deleted = 0 AND status IN (1, 2)
),
cnt AS (SELECT COUNT(*) AS c FROM emps)
SELECT
    e.id,
    DATE_SUB(CURDATE(), INTERVAL (MOD(n, 25) + 1) DAY),
    4, 1, '09:00:00', '18:00:00',
    CONCAT('演示补卡#', n),
    ELT(MOD(n, 3) + 1, 0, 1, 2)
FROM seq
CROSS JOIN cnt
JOIN emps e ON e.rn = MOD(n - 1, cnt.c) + 1
WHERE NOT EXISTS (SELECT 1 FROM hr_attendance_appeal a WHERE a.reason = CONCAT('演示补卡#', seq.n));

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'MAKEUP', a.id, 1, 'MANAGER', COALESCE(e.manager_employee_id, 2), NULL, 0, a.employee_id
FROM hr_attendance_appeal a
JOIN hr_employee e ON e.id = a.employee_id
WHERE a.reason LIKE '演示补卡#%' AND a.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='MAKEUP' AND t.biz_id=a.id AND t.node_seq=1);

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'MAKEUP', a.id, 2, 'HR', NULL, 'HR_ER', 0, a.employee_id
FROM hr_attendance_appeal a
WHERE a.reason LIKE '演示补卡#%' AND a.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='MAKEUP' AND t.biz_id=a.id AND t.node_seq=2);

INSERT INTO hr_field_work_request (employee_id, work_date, location, reason, status)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 200
),
emps AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_employee WHERE emp_no LIKE 'DEMO%' AND deleted = 0 AND status IN (1, 2)
),
cnt AS (SELECT COUNT(*) AS c FROM emps)
SELECT
    e.id,
    DATE_ADD(CURDATE(), INTERVAL MOD(n, 15) DAY),
    CONCAT('客户现场-', MOD(n, 20)),
    CONCAT('演示外勤#', n),
    ELT(MOD(n, 3) + 1, 0, 1, 2)
FROM seq
CROSS JOIN cnt
JOIN emps e ON e.rn = MOD(n - 1, cnt.c) + 1
WHERE NOT EXISTS (SELECT 1 FROM hr_field_work_request f WHERE f.reason = CONCAT('演示外勤#', seq.n));

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'FIELD', f.id, 1, 'MANAGER', COALESCE(e.manager_employee_id, 2), NULL, 0, f.employee_id
FROM hr_field_work_request f
JOIN hr_employee e ON e.id = f.employee_id
WHERE f.reason LIKE '演示外勤#%' AND f.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='FIELD' AND t.biz_id=f.id AND t.node_seq=1);

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'FIELD', f.id, 2, 'HR', NULL, 'HR_ER', 0, f.employee_id
FROM hr_field_work_request f
WHERE f.reason LIKE '演示外勤#%' AND f.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='FIELD' AND t.biz_id=f.id AND t.node_seq=2);

-- ------------------------------------------------------------
-- 7) 近 3 个月薪资
-- ------------------------------------------------------------
INSERT INTO hr_salary (
    employee_id, salary_month, base_salary, bonus, deduction, actual_salary, status, pay_date, remark
)
SELECT
    e.id,
    DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL m MONTH), '%Y-%m'),
    COALESCE(e.base_salary, 8000),
    ROUND(MOD(e.id + m, 7) * 200, 2),
    ROUND(MOD(e.id + m, 5) * 50, 2),
    ROUND(COALESCE(e.base_salary, 8000) + MOD(e.id + m, 7) * 200 - MOD(e.id + m, 5) * 50, 2),
    IF(m = 0, 0, 1),
    IF(m = 0, NULL, LAST_DAY(DATE_SUB(CURDATE(), INTERVAL m MONTH))),
    'V37 demo salary'
FROM hr_employee e
CROSS JOIN (SELECT 0 AS m UNION ALL SELECT 1 UNION ALL SELECT 2) months
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.status IN (1, 2)
  AND NOT EXISTS (
      SELECT 1 FROM hr_salary s
      WHERE s.employee_id = e.id
        AND s.salary_month = DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL months.m MONTH), '%Y-%m')
  );

-- ------------------------------------------------------------
-- 8) 劳动合同 + 续签单
-- ------------------------------------------------------------
INSERT INTO hr_contract (
    contract_no, employee_id, contract_type, start_date, end_date, sign_date, status, remark
)
SELECT
    CONCAT('CT-DEMO-', LPAD(CAST(SUBSTRING(e.emp_no, 5) AS UNSIGNED), 4, '0')),
    e.id,
    1,
    e.hire_date,
    DATE_ADD(e.hire_date, INTERVAL 3 YEAR),
    e.hire_date,
    IF(e.status = 3, 'TERMINATED', 'ACTIVE'),
    'V37 demo contract'
FROM hr_employee e
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM hr_contract c
      WHERE c.contract_no = CONCAT('CT-DEMO-', LPAD(CAST(SUBSTRING(e.emp_no, 5) AS UNSIGNED), 4, '0'))
  );

INSERT INTO hr_contract_renew (contract_id, employee_id, new_end_date, effective_date, status, remark)
SELECT
    c.id, c.employee_id,
    DATE_ADD(COALESCE(c.end_date, CURDATE()), INTERVAL 1 YEAR),
    DATE_ADD(CURDATE(), INTERVAL 15 DAY),
    ELT(MOD(c.id, 4) + 1, 0, 1, 2, 4),
    'V37 demo renew'
FROM hr_contract c
WHERE c.contract_no LIKE 'CT-DEMO-%'
  AND MOD(CAST(SUBSTRING(c.contract_no, 9) AS UNSIGNED), 20) = 0
  AND NOT EXISTS (
      SELECT 1 FROM hr_contract_renew r WHERE r.contract_id = c.id AND r.remark = 'V37 demo renew'
  );

-- ------------------------------------------------------------
-- 9) 项目 / 成员 / 任务
-- ------------------------------------------------------------
INSERT INTO hr_project (name, description, owner_id, dept_id, status, progress, start_date, end_date, created_by, deleted)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 30
),
owners AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_employee WHERE emp_no LIKE 'DEMO%' AND deleted = 0 AND status IN (1, 2)
),
ocnt AS (SELECT COUNT(*) AS c FROM owners)
SELECT
    CONCAT('演示项目-', LPAD(n, 2, '0')),
    CONCAT('压测演示项目说明 #', n),
    o.id,
    ELT(MOD(n - 1, 5) + 1, 2, 3, 4, 5, 6),
    ELT(MOD(n, 4) + 1, 0, 1, 1, 2),
    LEAST(100, MOD(n * 13, 101)),
    DATE_SUB(CURDATE(), INTERVAL 60 DAY),
    DATE_ADD(CURDATE(), INTERVAL 90 DAY),
    1,
    0
FROM seq
CROSS JOIN ocnt
JOIN owners o ON o.rn = MOD(n - 1, LEAST(ocnt.c, 50)) + 1
WHERE NOT EXISTS (
    SELECT 1 FROM hr_project p WHERE p.name = CONCAT('演示项目-', LPAD(seq.n, 2, '0')) AND p.deleted = 0
);

INSERT IGNORE INTO hr_project_member (project_id, employee_id, deleted)
SELECT p.id, e.id, 0
FROM hr_project p
JOIN hr_employee e ON e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.status IN (1, 2)
WHERE p.name LIKE '演示项目-%' AND p.deleted = 0
  AND MOD(e.id + p.id, 17) = 0;

INSERT INTO hr_task (
    title, content, parent_id, project_id, creator_id, dept_id, priority, claim_mode,
    status, start_time, due_time, deleted
)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 200
),
projs AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_project WHERE name LIKE '演示项目-%' AND deleted = 0
),
pcnt AS (SELECT COUNT(*) AS c FROM projs),
creator AS (
    SELECT id FROM hr_employee WHERE emp_no = 'DEMO0001' AND deleted = 0 LIMIT 1
)
SELECT
    CONCAT('演示任务-', LPAD(n, 3, '0')),
    CONCAT('任务内容演示 #', n),
    0,
    p.id,
    COALESCE((SELECT id FROM creator), 2),
    ELT(MOD(n - 1, 5) + 1, 2, 3, 4, 5, 6),
    ELT(MOD(n, 3) + 1, 1, 2, 3),
    IF(MOD(n, 5) = 0, 'OPEN', 'ASSIGNED'),
    ELT(MOD(n, 4) + 1, 0, 1, 2, 1),
    DATE_SUB(NOW(), INTERVAL 10 DAY),
    DATE_ADD(NOW(), INTERVAL (7 + MOD(n, 20)) DAY),
    0
FROM seq
CROSS JOIN pcnt
JOIN projs p ON p.rn = MOD(n - 1, GREATEST(pcnt.c, 1)) + 1
WHERE pcnt.c > 0
  AND NOT EXISTS (
      SELECT 1 FROM hr_task t WHERE t.title = CONCAT('演示任务-', LPAD(seq.n, 3, '0')) AND t.deleted = 0
  );

INSERT IGNORE INTO hr_task_assignee (task_id, employee_id, source, status, progress)
SELECT t.id, e.id, 'ASSIGN', ELT(MOD(t.id, 3) + 1, 0, 1, 2), LEAST(100, MOD(t.id * 7, 101))
FROM hr_task t
JOIN hr_employee e ON e.emp_no LIKE 'DEMO%' AND e.deleted = 0
WHERE t.title LIKE '演示任务-%' AND t.deleted = 0
  AND MOD(e.id + t.id, 29) = 0;

-- ------------------------------------------------------------
-- 10) 绩效 / 人事异动
-- ------------------------------------------------------------
INSERT INTO hr_performance_review (
    employee_id, period_type, period_key, score_grade, comment_text,
    task_done_count, task_total_count, reviewer_id, status, deleted
)
SELECT
    e.id, 1, DATE_FORMAT(CURDATE(), '%Y-%m'),
    ELT(MOD(e.id, 5) + 1, 1, 2, 3, 4, 5),
    'V37 演示绩效评语',
    MOD(e.id, 8), MOD(e.id, 8) + 2,
    COALESCE((SELECT id FROM hr_employee WHERE emp_no = 'DEMO0002' AND deleted = 0 LIMIT 1), 2),
    ELT(MOD(e.id, 3) + 1, 0, 1, 2),
    0
FROM hr_employee e
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.status IN (1, 2)
  AND MOD(e.id, 3) = 0
  AND NOT EXISTS (
      SELECT 1 FROM hr_performance_review r
      WHERE r.employee_id = e.id AND r.period_type = 1
        AND r.period_key = DATE_FORMAT(CURDATE(), '%Y-%m') AND r.deleted = 0
  );

INSERT INTO hr_personnel_change (
    change_type, employee_id, from_dept_id, to_dept_id, from_position_id, to_position_id,
    old_salary, new_salary, effective_date, reason, status, applicant_id, deleted
)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 120
),
emps AS (
    SELECT id, dept_id, position_id, base_salary, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM hr_employee WHERE emp_no LIKE 'DEMO%' AND deleted = 0 AND status = 1
),
cnt AS (SELECT COUNT(*) AS c FROM emps)
SELECT
    ELT(MOD(n, 3) + 1, 1, 2, 3),
    e.id,
    e.dept_id,
    ELT(MOD(n, 5) + 1, 2, 3, 4, 5, 6),
    e.position_id,
    e.position_id,
    e.base_salary,
    ROUND(COALESCE(e.base_salary, 8000) + 500, 2),
    DATE_ADD(CURDATE(), INTERVAL MOD(n, 40) DAY),
    CONCAT('演示异动#', n),
    ELT(MOD(n, 5) + 1, 0, 1, 2, 4, 1),
    e.id,
    0
FROM seq
CROSS JOIN cnt
JOIN emps e ON e.rn = MOD(n - 1, cnt.c) + 1
WHERE NOT EXISTS (
    SELECT 1 FROM hr_personnel_change c WHERE c.reason = CONCAT('演示异动#', seq.n) AND c.deleted = 0
);

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'PERSONNEL', c.id, 1, 'MANAGER', COALESCE(e.manager_employee_id, 2), NULL, 0, c.employee_id
FROM hr_personnel_change c
JOIN hr_employee e ON e.id = c.employee_id
WHERE c.reason LIKE '演示异动#%' AND c.status = 0 AND c.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='PERSONNEL' AND t.biz_id=c.id AND t.node_seq=1);

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'PERSONNEL', c.id, 2, 'HR', NULL, 'HR_SSC', 0, c.employee_id
FROM hr_personnel_change c
WHERE c.reason LIKE '演示异动#%' AND c.status = 0 AND c.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='PERSONNEL' AND t.biz_id=c.id AND t.node_seq=2);

-- ------------------------------------------------------------
-- 11) 招聘候选人 + 岗位 + 申请
-- ------------------------------------------------------------
INSERT INTO sys_user (username, password, employee_id, status, deleted)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 200
)
SELECT CONCAT('democand', LPAD(n, 4, '0')), @pwd, NULL, 1, 0
FROM seq
WHERE @cand_role IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM sys_user u WHERE u.username = CONCAT('democand', LPAD(seq.n, 4, '0')) AND u.deleted = 0
  );

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, @cand_role
FROM sys_user u
WHERE u.username LIKE 'democand%' AND u.deleted = 0 AND @cand_role IS NOT NULL;

INSERT INTO hr_job_post (title, jd_text, position_id, status, created_by, deleted)
SELECT t, j, p, s, c, d FROM (
    SELECT '演示岗-Java工程师' AS t, '负责后端开发与维护' AS j,
           (SELECT id FROM sys_position WHERE position_code='DEV' AND deleted=0 LIMIT 1) AS p,
           'OPEN' AS s, 1 AS c, 0 AS d
    UNION ALL
    SELECT '演示岗-前端工程师', '负责 Web 前端',
           (SELECT id FROM sys_position WHERE position_code='DEV_JR' AND deleted=0 LIMIT 1), 'OPEN', 1, 0
    UNION ALL
    SELECT '演示岗-测试工程师', '负责质量保障',
           (SELECT id FROM sys_position WHERE position_code='QA' AND deleted=0 LIMIT 1), 'OPEN', 1, 0
    UNION ALL
    SELECT '演示岗-产品经理', '负责需求分析',
           (SELECT id FROM sys_position WHERE position_code='PM' AND deleted=0 LIMIT 1), 'OPEN', 1, 0
    UNION ALL
    SELECT '演示岗-HR专员', '负责招聘与入职',
           (SELECT id FROM sys_position WHERE position_code='HR_SPEC' AND deleted=0 LIMIT 1), 'CLOSED', 1, 0
) x
WHERE NOT EXISTS (SELECT 1 FROM hr_job_post jp WHERE jp.title = x.t AND jp.deleted = 0);

INSERT INTO hr_job_application (job_post_id, candidate_user_id, resume_text, status, deleted)
SELECT
    jp.id,
    u.id,
    CONCAT('演示简历：', u.username),
    ELT(MOD(u.id, 5) + 1, 'APPLIED', 'SCORED', 'PASSED', 'REJECTED', 'APPLIED'),
    0
FROM sys_user u
JOIN hr_job_post jp ON jp.title LIKE '演示岗-%' AND jp.deleted = 0 AND jp.status = 'OPEN'
WHERE u.username LIKE 'democand%' AND u.deleted = 0
  AND MOD(u.id + jp.id, 3) = 0
  AND NOT EXISTS (
      SELECT 1 FROM hr_job_application a
      WHERE a.job_post_id = jp.id AND a.candidate_user_id = u.id AND a.deleted = 0
  );

-- ------------------------------------------------------------
-- 12) 入职/离职清单
-- ------------------------------------------------------------
INSERT INTO hr_checklist_instance (employee_id, scene, template_id, item_name, required_flag, assignee_role, status)
SELECT
    e.id, t.scene, t.id, t.item_name, t.required_flag, t.assignee_role,
    IF(MOD(e.id + t.id, 3) = 0, 1, 0)
FROM hr_employee e
JOIN hr_checklist_template t ON t.scene = 'ONBOARD' AND t.status = 1
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.status = 2
  AND NOT EXISTS (
      SELECT 1 FROM hr_checklist_instance i
      WHERE i.employee_id = e.id AND i.scene = 'ONBOARD' AND i.template_id = t.id
  );

INSERT INTO hr_checklist_instance (employee_id, scene, template_id, item_name, required_flag, assignee_role, status)
SELECT
    e.id, t.scene, t.id, t.item_name, t.required_flag, t.assignee_role,
    IF(MOD(e.id + t.id, 4) = 0, 1, 0)
FROM hr_employee e
JOIN hr_checklist_template t ON t.scene = 'OFFBOARD' AND t.status = 1
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.status = 3
  AND NOT EXISTS (
      SELECT 1 FROM hr_checklist_instance i
      WHERE i.employee_id = e.id AND i.scene = 'OFFBOARD' AND i.template_id = t.id
  );

-- ------------------------------------------------------------
-- 13) 考勤组成员 + 简易排班
-- ------------------------------------------------------------
INSERT IGNORE INTO hr_attendance_group_member (group_id, employee_id)
SELECT g.id, e.id
FROM hr_attendance_group g
JOIN hr_employee e ON e.emp_no LIKE 'DEMO%' AND e.deleted = 0 AND e.status IN (1, 2)
WHERE g.group_name = '演示标准考勤组'
  AND MOD(e.id, 2) = 0;

INSERT IGNORE INTO hr_schedule (group_id, work_date, day_type, shift_id)
WITH RECURSIVE dseq AS (
    SELECT 0 AS n UNION ALL SELECT n + 1 FROM dseq WHERE n < 29
)
SELECT
    (SELECT id FROM hr_attendance_group WHERE group_name = '演示标准考勤组' LIMIT 1),
    DATE_ADD(CURDATE(), INTERVAL n DAY),
    IF(WEEKDAY(DATE_ADD(CURDATE(), INTERVAL n DAY)) < 5, 'WORK', 'OFF'),
    IF(WEEKDAY(DATE_ADD(CURDATE(), INTERVAL n DAY)) < 5, 1, NULL)
FROM dseq
WHERE EXISTS (SELECT 1 FROM hr_attendance_group WHERE group_name = '演示标准考勤组');

-- ------------------------------------------------------------
-- 14) 通知 / 文档 / 节假日 / 操作日志
-- ------------------------------------------------------------
INSERT INTO sys_notification (user_id, title, content, biz_type, biz_id, link, is_read, deleted)
SELECT
    u.id,
    CONCAT('演示通知-', u.username),
    '系统压测演示消息',
    'TASK_ASSIGN',
    NULL,
    '/hr/task',
    MOD(u.id, 2),
    0
FROM sys_user u
WHERE u.username LIKE 'DEMOU%' AND u.deleted = 0
  AND MOD(u.id, 4) = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_notification n
      WHERE n.user_id = u.id AND n.title = CONCAT('演示通知-', u.username) AND n.deleted = 0
  );

INSERT INTO hr_employee_document (
    employee_id, doc_type, title, object_key, file_name, content_type, file_size, effective_date, deleted
)
SELECT
    e.id, 1,
    CONCAT(e.name, '-劳动合同'),
    CONCAT('demo/contracts/', e.emp_no, '.pdf'),
    CONCAT(e.emp_no, '-contract.pdf'),
    'application/pdf',
    102400,
    e.hire_date,
    0
FROM hr_employee e
WHERE e.emp_no LIKE 'DEMO%' AND e.deleted = 0
  AND MOD(CAST(SUBSTRING(e.emp_no, 5) AS UNSIGNED), 5) = 0
  AND NOT EXISTS (
      SELECT 1 FROM hr_employee_document d
      WHERE d.employee_id = e.id AND d.object_key = CONCAT('demo/contracts/', e.emp_no, '.pdf') AND d.deleted = 0
  );

INSERT INTO hr_holiday (holiday_date, name, holiday_type, year, remark)
SELECT d, n, t, YEAR(d), 'V37 demo holiday' FROM (
    SELECT CONCAT(@year, '-01-01') AS d, '元旦' AS n, 'PUBLIC' AS t UNION ALL
    SELECT CONCAT(@year, '-05-01'), '劳动节', 'PUBLIC' UNION ALL
    SELECT CONCAT(@year, '-10-01'), '国庆节', 'PUBLIC' UNION ALL
    SELECT CONCAT(@year, '-10-02'), '国庆调休', 'PUBLIC' UNION ALL
    SELECT CONCAT(@year, '-10-03'), '国庆调休', 'PUBLIC'
) x
WHERE NOT EXISTS (SELECT 1 FROM hr_holiday h WHERE h.holiday_date = x.d);

INSERT INTO sys_operation_log (user_id, module, operation, method, params, ip, status, duration, created_at)
WITH RECURSIVE seq AS (
    SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 300
)
SELECT
    1,
    ELT(MOD(n, 5) + 1, '员工管理', '考勤管理', '薪资管理', '招聘管理', '审批工作流'),
    ELT(MOD(n, 4) + 1, '查询', '新增', '更新', '审批'),
    'GET',
    CONCAT('{"demoSeed":', n, '}'),
    '127.0.0.1',
    1,
    20 + MOD(n, 80),
    DATE_SUB(NOW(), INTERVAL MOD(n, 72) HOUR)
FROM seq
WHERE NOT EXISTS (
    SELECT 1 FROM sys_operation_log l WHERE l.params = CONCAT('{"demoSeed":', seq.n, '}')
);

-- ------------------------------------------------------------
-- 15) 退休演示
-- ------------------------------------------------------------
INSERT INTO hr_pension_grade (min_years, max_years, monthly_amount, status)
SELECT * FROM (
    SELECT 0 AS min_years, 10 AS max_years, 1500.00 AS monthly_amount, 1 AS status UNION ALL
    SELECT 10, 20, 2200.00, 1 UNION ALL
    SELECT 20, 40, 3000.00, 1
) x
WHERE NOT EXISTS (
    SELECT 1 FROM hr_pension_grade g WHERE g.min_years = x.min_years AND g.max_years = x.max_years
);

INSERT INTO hr_retire_record (
    employee_id, retire_date, seniority_years_at_retire, monthly_pension_amount, status, reason
)
SELECT e.id, DATE_ADD(CURDATE(), INTERVAL 60 DAY), 25, 3000.00, 0, '演示退休申请'
FROM hr_employee e
WHERE e.emp_no IN ('DEMO0100', 'DEMO0200', 'DEMO0300')
  AND NOT EXISTS (
      SELECT 1 FROM hr_retire_record r WHERE r.employee_id = e.id AND r.reason = '演示退休申请'
  );

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'RETIRE', r.id, 1, 'MANAGER', COALESCE(e.manager_employee_id, 2), NULL, 0, r.employee_id
FROM hr_retire_record r
JOIN hr_employee e ON e.id = r.employee_id
WHERE r.reason = '演示退休申请' AND r.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='RETIRE' AND t.biz_id=r.id AND t.node_seq=1);

INSERT INTO wf_task (biz_type, biz_id, node_seq, node_code, assignee_emp_id, assignee_role, status, applicant_emp_id)
SELECT 'RETIRE', r.id, 2, 'HR', NULL, 'HR_ER', 0, r.employee_id
FROM hr_retire_record r
WHERE r.reason = '演示退休申请' AND r.status = 0
  AND NOT EXISTS (SELECT 1 FROM wf_task t WHERE t.biz_type='RETIRE' AND t.biz_id=r.id AND t.node_seq=2);

-- ------------------------------------------------------------
-- 汇总（Flyway 日志可见）
-- ------------------------------------------------------------
SELECT
    (SELECT COUNT(*) FROM hr_employee WHERE emp_no LIKE 'DEMO%' AND deleted = 0) AS demo_employees,
    (SELECT COUNT(*) FROM sys_user WHERE username LIKE 'DEMOU%' AND deleted = 0) AS demo_users,
    (SELECT COUNT(*) FROM hr_attendance a JOIN hr_employee e ON e.id = a.employee_id WHERE e.emp_no LIKE 'DEMO%') AS demo_attendance,
    (SELECT COUNT(*) FROM hr_salary s JOIN hr_employee e ON e.id = s.employee_id WHERE e.emp_no LIKE 'DEMO%') AS demo_salary,
    (SELECT COUNT(*) FROM hr_leave_request WHERE reason LIKE '演示请假#%') AS demo_leave,
    (SELECT COUNT(*) FROM hr_overtime_request WHERE reason LIKE '演示加班#%') AS demo_overtime,
    (SELECT COUNT(*) FROM hr_contract WHERE contract_no LIKE 'CT-DEMO-%') AS demo_contracts,
    (SELECT COUNT(*) FROM hr_task WHERE title LIKE '演示任务-%' AND deleted = 0) AS demo_tasks,
    (SELECT COUNT(*) FROM sys_user WHERE username LIKE 'democand%' AND deleted = 0) AS demo_candidates,
    (SELECT COUNT(*) FROM wf_task WHERE applicant_emp_id IN (SELECT id FROM hr_employee WHERE emp_no LIKE 'DEMO%')) AS demo_wf;
