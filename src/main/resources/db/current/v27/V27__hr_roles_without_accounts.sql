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

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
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

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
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

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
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
