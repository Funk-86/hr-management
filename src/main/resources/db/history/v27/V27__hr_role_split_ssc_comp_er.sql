-- V27: HR role split HR_SSC / HR_COMP / HR_ER (keep HR_ADMIN)
-- demo password Hr@2024 (same bcrypt as user hr)
-- NOTE: do NOT reuse position/employee/user ids 1-13 (occupied by V10 seed)

INSERT INTO sys_role (id, role_name, role_code, description)
SELECT 5, 'HR共享服务', 'HR_SSC', '花名册/合同/假勤配置与入离职事务'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 5 OR role_code = 'HR_SSC');

INSERT INTO sys_role (id, role_name, role_code, description)
SELECT 6, '薪酬专员', 'HR_COMP', '工龄薪档/算发薪/社保个税/退休金发放'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 6 OR role_code = 'HR_COMP');

INSERT INTO sys_role (id, role_name, role_code, description)
SELECT 7, '员工关系', 'HR_ER', '异动终审/退休办理/假勤例外与审计'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 7 OR role_code = 'HR_ER');

-- positions 21-23 (11 is QA in seed data)
INSERT INTO sys_position (id, position_name, position_code, dept_id, level)
SELECT 21, 'HR共享专员', 'HR_SSC', 3, 2
WHERE NOT EXISTS (SELECT 1 FROM sys_position WHERE id = 21 OR position_code = 'HR_SSC');

INSERT INTO sys_position (id, position_name, position_code, dept_id, level)
SELECT 22, '薪酬专员岗', 'HR_COMP_P', 3, 2
WHERE NOT EXISTS (SELECT 1 FROM sys_position WHERE id = 22 OR position_code = 'HR_COMP_P');

INSERT INTO sys_position (id, position_name, position_code, dept_id, level)
SELECT 23, '员工关系专员', 'HR_ER_P', 3, 2
WHERE NOT EXISTS (SELECT 1 FROM sys_position WHERE id = 23 OR position_code = 'HR_ER_P');

INSERT INTO hr_employee (id, emp_no, name, gender, phone, email, dept_id, position_id, hire_date, status)
SELECT 21, 'HR002', '陈共享', 2, '13800000021', 'hr_ssc@example.com', 3, 21, '2024-03-01', 1
WHERE NOT EXISTS (SELECT 1 FROM hr_employee WHERE id = 21 OR emp_no = 'HR002');

INSERT INTO hr_employee (id, emp_no, name, gender, phone, email, dept_id, position_id, hire_date, status)
SELECT 22, 'HR003', '刘薪酬', 1, '13800000022', 'hr_comp@example.com', 3, 22, '2024-04-01', 1
WHERE NOT EXISTS (SELECT 1 FROM hr_employee WHERE id = 22 OR emp_no = 'HR003');

INSERT INTO hr_employee (id, emp_no, name, gender, phone, email, dept_id, position_id, hire_date, status)
SELECT 23, 'HR004', '周关系', 2, '13800000023', 'hr_er@example.com', 3, 23, '2024-05-01', 1
WHERE NOT EXISTS (SELECT 1 FROM hr_employee WHERE id = 23 OR emp_no = 'HR004');

INSERT INTO sys_user (id, username, password, employee_id, status)
SELECT 21, 'hr_ssc', '$2a$10$BC4jmJLwF1pCzhA9puK6buySp5Z3JdMbkorxNG2Gk1KzaCooH8n06', 21, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 21 OR username = 'hr_ssc');

INSERT INTO sys_user (id, username, password, employee_id, status)
SELECT 22, 'hr_comp', '$2a$10$BC4jmJLwF1pCzhA9puK6buySp5Z3JdMbkorxNG2Gk1KzaCooH8n06', 22, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 22 OR username = 'hr_comp');

INSERT INTO sys_user (id, username, password, employee_id, status)
SELECT 23, 'hr_er', '$2a$10$BC4jmJLwF1pCzhA9puK6buySp5Z3JdMbkorxNG2Gk1KzaCooH8n06', 23, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 23 OR username = 'hr_er');

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id
FROM sys_user u
JOIN sys_role r ON r.role_code = 'HR_SSC'
WHERE u.username = 'hr_ssc';

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id
FROM sys_user u
JOIN sys_role r ON r.role_code = 'HR_COMP'
WHERE u.username = 'hr_comp';

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id
FROM sys_user u
JOIN sys_role r ON r.role_code = 'HR_ER'
WHERE u.username = 'hr_er';

DELETE FROM sys_role_permission WHERE role_id IN (
  SELECT id FROM (SELECT id FROM sys_role WHERE role_code IN ('HR_SSC','HR_COMP','HR_ER')) t
);

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
    'menu.workspace', 'page:/workspace',
    'menu.org', 'page:/hr/department', 'page:/hr/position', 'page:/hr/employee',
    'page:/hr/document', 'page:/hr/contract-expire',
    'menu.attendance', 'page:/hr/attendance', 'page:/hr/leave',
    'menu.collaboration', 'page:/hr/project', 'page:/hr/task', 'page:/hr/task-hall',
    'feat.group.employee',
    'feat.attendance.self', 'feat.leave.apply', 'feat.task.execute', 'feat.document.self',
    'feat.performance.view', 'feat.personnel.apply', 'feat.project.join', 'feat.salary.self',
    'feat.group.manager',
    'feat.employee.manage', 'feat.leave.approve', 'feat.attendance.approve',
    'feat.task.create', 'feat.project.manage', 'feat.personnel.approve',
    'feat.group.hr',
    'feat.org.manage', 'feat.leave.balance.manage'
)
WHERE r.role_code = 'HR_SSC';

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
    'menu.workspace', 'page:/workspace',
    'menu.comp', 'page:/hr/salary', 'page:/hr/salary-mine', 'page:/hr/performance',
    'menu.analytics', 'page:/hr/stats',
    'feat.group.employee',
    'feat.attendance.self', 'feat.leave.apply', 'feat.task.execute', 'feat.document.self',
    'feat.performance.view', 'feat.personnel.apply', 'feat.project.join', 'feat.salary.self',
    'feat.group.manager',
    'feat.performance.score',
    'feat.group.hr',
    'feat.salary.manage', 'feat.stats.view'
)
WHERE r.role_code = 'HR_COMP';

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
    'menu.workspace', 'page:/workspace',
    'menu.org', 'page:/hr/personnel', 'page:/hr/employee',
    'menu.attendance', 'page:/hr/attendance', 'page:/hr/leave',
    'menu.audit', 'page:/hr/operation-log',
    'feat.group.employee',
    'feat.attendance.self', 'feat.leave.apply', 'feat.task.execute', 'feat.document.self',
    'feat.performance.view', 'feat.personnel.apply', 'feat.project.join', 'feat.salary.self',
    'feat.group.manager',
    'feat.employee.manage', 'feat.leave.approve', 'feat.attendance.approve',
    'feat.personnel.approve', 'feat.performance.score',
    'feat.group.hr',
    'feat.personnel.effect', 'feat.audit.view', 'feat.leave.balance.manage'
)
WHERE r.role_code = 'HR_ER';

-- uk_position: one row per position_id -> upsert by position
INSERT INTO hr_position_role_dict (position_id, role_code, status, remark)
SELECT sp.id, 'HR_SSC', 1, 'HR_SSC'
FROM sys_position sp
WHERE sp.position_code = 'HR_SSC'
ON DUPLICATE KEY UPDATE
    role_code = VALUES(role_code),
    status = VALUES(status),
    remark = VALUES(remark);

INSERT INTO hr_position_role_dict (position_id, role_code, status, remark)
SELECT sp.id, 'HR_COMP', 1, 'HR_COMP'
FROM sys_position sp
WHERE sp.position_code = 'HR_COMP_P'
ON DUPLICATE KEY UPDATE
    role_code = VALUES(role_code),
    status = VALUES(status),
    remark = VALUES(remark);

INSERT INTO hr_position_role_dict (position_id, role_code, status, remark)
SELECT sp.id, 'HR_ER', 1, 'HR_ER'
FROM sys_position sp
WHERE sp.position_code = 'HR_ER_P'
ON DUPLICATE KEY UPDATE
    role_code = VALUES(role_code),
    status = VALUES(status),
    remark = VALUES(remark);
