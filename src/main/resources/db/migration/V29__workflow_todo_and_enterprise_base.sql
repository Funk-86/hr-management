-- V29: 两级审批工作流 + 待办 + 企业流程底座（假勤/入离职合同/退休）

-- ========== B: employee manager + personnel effective_date ==========
SET @exist := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='hr_employee' AND COLUMN_NAME='manager_employee_id');
SET @sql := IF(@exist=0,
  'ALTER TABLE hr_employee ADD COLUMN manager_employee_id BIGINT NULL COMMENT ''直属上级员工ID'' AFTER dept_id',
  'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @exist := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='hr_personnel_change' AND COLUMN_NAME='effective_date');
SET @sql := IF(@exist=0,
  'ALTER TABLE hr_personnel_change ADD COLUMN effective_date DATE NULL COMMENT ''生效日'' AFTER status',
  'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

CREATE TABLE IF NOT EXISTS wf_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  biz_type VARCHAR(32) NOT NULL COMMENT 'LEAVE/OVERTIME/MAKEUP/FIELD/PERSONNEL/CONTRACT_RENEW/RETIRE',
  biz_id BIGINT NOT NULL,
  node_seq TINYINT NOT NULL COMMENT '1上级 2HR',
  node_code VARCHAR(32) NOT NULL COMMENT 'MANAGER/HR',
  assignee_emp_id BIGINT NULL,
  assignee_role VARCHAR(32) NULL COMMENT 'HR_SSC/HR_COMP/HR_ER 等',
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待办 1通过 2拒绝 3跳过 4取消',
  action_emp_id BIGINT NULL,
  action_user_id BIGINT NULL,
  remark VARCHAR(500) NULL,
  acted_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_biz_node (biz_type, biz_id, node_seq),
  KEY idx_assignee_status (assignee_emp_id, status),
  KEY idx_role_status (assignee_role, status),
  KEY idx_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批节点';

-- ========== A: holiday / shift / attendance group / schedule / overtime compensate ==========
CREATE TABLE IF NOT EXISTS hr_holiday (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  holiday_date DATE NOT NULL,
  name VARCHAR(64) NOT NULL,
  holiday_type VARCHAR(16) NOT NULL COMMENT 'PUBLIC/COMPANY/WORKDAY',
  year INT NOT NULL,
  remark VARCHAR(255) NULL,
  UNIQUE KEY uk_date (holiday_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_work_shift (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  shift_name VARCHAR(64) NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_attendance_group (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  group_name VARCHAR(64) NOT NULL,
  default_shift_id BIGINT NULL,
  dept_id BIGINT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_attendance_group_member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  group_id BIGINT NOT NULL,
  employee_id BIGINT NOT NULL,
  UNIQUE KEY uk_emp (employee_id),
  KEY idx_group (group_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_schedule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  group_id BIGINT NOT NULL,
  work_date DATE NOT NULL,
  day_type VARCHAR(8) NOT NULL COMMENT 'WORK/OFF',
  shift_id BIGINT NULL,
  UNIQUE KEY uk_group_date (group_id, work_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_comp_leave_balance (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  employee_id BIGINT NOT NULL,
  hours DECIMAL(8,2) NOT NULL DEFAULT 0,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_emp (employee_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @exist := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='hr_overtime_request' AND COLUMN_NAME='compensate_type');
SET @sql := IF(@exist=0,
  'ALTER TABLE hr_overtime_request ADD COLUMN compensate_type VARCHAR(8) NULL DEFAULT ''PAY'' COMMENT ''PAY/LEAVE'' AFTER hours, ADD COLUMN pay_rate DECIMAL(4,2) NULL COMMENT ''加班倍率'' AFTER compensate_type',
  'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

INSERT INTO hr_work_shift (id, shift_name, start_time, end_time, status, remark)
SELECT 1, '标准班', '09:00:00', '18:00:00', 1, '默认'
WHERE NOT EXISTS (SELECT 1 FROM hr_work_shift WHERE id=1);

INSERT INTO hr_holiday (holiday_date, name, holiday_type, year)
SELECT d, n, t, 2026 FROM (
  SELECT DATE('2026-01-01') d, '元旦' n, 'PUBLIC' t UNION ALL
  SELECT DATE('2026-01-02'), '元旦调休', 'PUBLIC' UNION ALL
  SELECT DATE('2026-01-03'), '元旦调休', 'PUBLIC' UNION ALL
  SELECT DATE('2026-05-01'), '劳动节', 'PUBLIC' UNION ALL
  SELECT DATE('2026-05-02'), '劳动节', 'PUBLIC' UNION ALL
  SELECT DATE('2026-05-03'), '劳动节', 'PUBLIC' UNION ALL
  SELECT DATE('2026-10-01'), '国庆', 'PUBLIC' UNION ALL
  SELECT DATE('2026-10-02'), '国庆', 'PUBLIC' UNION ALL
  SELECT DATE('2026-10-03'), '国庆', 'PUBLIC' UNION ALL
  SELECT DATE('2026-10-04'), '国庆', 'PUBLIC' UNION ALL
  SELECT DATE('2026-10-05'), '国庆', 'PUBLIC' UNION ALL
  SELECT DATE('2026-10-06'), '国庆', 'PUBLIC' UNION ALL
  SELECT DATE('2026-10-07'), '国庆', 'PUBLIC'
) x
WHERE NOT EXISTS (SELECT 1 FROM hr_holiday h WHERE h.holiday_date=x.d);

-- ========== D: onboarding / offboarding / contract ==========
CREATE TABLE IF NOT EXISTS hr_checklist_template (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  scene VARCHAR(16) NOT NULL COMMENT 'ONBOARD/OFFBOARD',
  item_name VARCHAR(128) NOT NULL,
  required_flag TINYINT NOT NULL DEFAULT 1,
  assignee_role VARCHAR(32) NOT NULL DEFAULT 'HR_SSC' COMMENT 'EMPLOYEE/DEPT_MANAGER/HR_SSC/HR_COMP/HR_ER',
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_checklist_instance (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  employee_id BIGINT NOT NULL,
  scene VARCHAR(16) NOT NULL,
  template_id BIGINT NULL,
  item_name VARCHAR(128) NOT NULL,
  required_flag TINYINT NOT NULL DEFAULT 1,
  assignee_role VARCHAR(32) NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待办 1完成 2跳过',
  done_by BIGINT NULL,
  done_at DATETIME NULL,
  biz_ref_type VARCHAR(32) NULL,
  biz_ref_id BIGINT NULL,
  KEY idx_emp_scene (employee_id, scene, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_contract (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_no VARCHAR(64) NOT NULL,
  employee_id BIGINT NOT NULL,
  contract_type TINYINT NOT NULL DEFAULT 1 COMMENT '1劳动 2劳务 3实习',
  start_date DATE NOT NULL,
  end_date DATE NULL,
  sign_date DATE NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'DRAFT/ACTIVE/EXPIRED/TERMINATED/RENEWED',
  document_id BIGINT NULL,
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_no (contract_no),
  KEY idx_emp (employee_id),
  KEY idx_end (end_date, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_contract_renew (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id BIGINT NOT NULL,
  employee_id BIGINT NOT NULL,
  new_end_date DATE NOT NULL,
  effective_date DATE NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待审 1通过待生效 2拒绝 3撤销 4已生效',
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_status_eff (status, effective_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO hr_checklist_template (scene, item_name, required_flag, assignee_role, sort_order, status)
SELECT * FROM (
  SELECT 'ONBOARD' s, '采集身份证' n, 1 r, 'HR_SSC' a, 1 o, 1 st UNION ALL
  SELECT 'ONBOARD', '签劳动合同', 1, 'HR_SSC', 2, 1 UNION ALL
  SELECT 'ONBOARD', '开通账号', 1, 'HR_SSC', 3, 1 UNION ALL
  SELECT 'ONBOARD', '领用办公设备', 0, 'DEPT_MANAGER', 4, 1 UNION ALL
  SELECT 'ONBOARD', '入职培训', 0, 'EMPLOYEE', 5, 1 UNION ALL
  SELECT 'OFFBOARD', '工作交接', 1, 'DEPT_MANAGER', 1, 1 UNION ALL
  SELECT 'OFFBOARD', '资产归还', 1, 'HR_SSC', 2, 1 UNION ALL
  SELECT 'OFFBOARD', '权限回收', 1, 'HR_SSC', 3, 1 UNION ALL
  SELECT 'OFFBOARD', '薪资结算确认', 1, 'HR_COMP', 4, 1
) t
WHERE NOT EXISTS (SELECT 1 FROM hr_checklist_template LIMIT 1);

-- ========== E: retire + pension ==========
CREATE TABLE IF NOT EXISTS hr_retire_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  employee_id BIGINT NOT NULL,
  retire_date DATE NOT NULL,
  reason VARCHAR(255) NULL,
  seniority_years_at_retire INT NOT NULL DEFAULT 0,
  monthly_pension_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待审 1通过待生效 2拒绝 3撤销 4已生效',
  stop_pay TINYINT NOT NULL DEFAULT 0 COMMENT '停发标记',
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_emp (employee_id),
  KEY idx_status_date (status, retire_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_pension_grade (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  min_years INT NOT NULL,
  max_years INT NOT NULL,
  monthly_amount DECIMAL(10,2) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS hr_pension_payment (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  employee_id BIGINT NOT NULL,
  retire_record_id BIGINT NOT NULL,
  pay_month VARCHAR(7) NOT NULL,
  amount DECIMAL(10,2) NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待发放 1已发放',
  pay_date DATE NULL,
  remark VARCHAR(255) NULL,
  UNIQUE KEY uk_emp_month (employee_id, pay_month)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO hr_pension_grade (min_years, max_years, monthly_amount, status, remark)
SELECT 0, 10, 1500, 1, '0-10年'
WHERE NOT EXISTS (SELECT 1 FROM hr_pension_grade WHERE min_years=0 AND max_years=10);
INSERT INTO hr_pension_grade (min_years, max_years, monthly_amount, status, remark)
SELECT 10, 20, 2500, 1, '10-20年'
WHERE NOT EXISTS (SELECT 1 FROM hr_pension_grade WHERE min_years=10 AND max_years=20);
INSERT INTO hr_pension_grade (min_years, max_years, monthly_amount, status, remark)
SELECT 20, 30, 3500, 1, '20-30年'
WHERE NOT EXISTS (SELECT 1 FROM hr_pension_grade WHERE min_years=20 AND max_years=30);
INSERT INTO hr_pension_grade (min_years, max_years, monthly_amount, status, remark)
SELECT 30, 999, 4500, 1, '30年+'
WHERE NOT EXISTS (SELECT 1 FROM hr_pension_grade WHERE min_years=30 AND max_years=999);

-- ========== permissions ==========
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 55, 1, '审批待办', 'page:/hr/todo', 1, '/hr/todo', 2, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=55 OR perm_code='page:/hr/todo');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 56, 3, '节假日日历', 'page:/hr/holiday', 1, '/hr/holiday', 3, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=56 OR perm_code='page:/hr/holiday');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 57, 3, '考勤组排班', 'page:/hr/attendance-group', 1, '/hr/attendance-group', 4, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=57 OR perm_code='page:/hr/attendance-group');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 58, 2, '合同主数据', 'page:/hr/contract', 1, '/hr/contract', 6, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=58 OR perm_code='page:/hr/contract');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 59, 2, '入职清单', 'page:/hr/onboarding', 1, '/hr/onboarding', 7, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=59 OR perm_code='page:/hr/onboarding');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 61, 2, '离职交接', 'page:/hr/offboarding', 1, '/hr/offboarding', 8, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=61 OR perm_code='page:/hr/offboarding');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 62, 5, '退休管理', 'page:/hr/retire', 1, '/hr/retire', 4, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=62 OR perm_code='page:/hr/retire');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 110, 300, '工作流审批', 'feat.workflow.approve', 2, NULL, 10, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id=110 OR perm_code='feat.workflow.approve');

-- grant pages/feats to roles
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
  'page:/hr/todo','feat.workflow.approve','menu.workspace','page:/workspace'
)
WHERE r.role_code IN ('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_COMP','HR_ER','DEPT_MANAGER','EMPLOYEE');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
  'page:/hr/holiday','page:/hr/attendance-group','page:/hr/contract','page:/hr/onboarding','page:/hr/offboarding'
)
WHERE r.role_code IN ('SUPER_ADMIN','HR_ADMIN','HR_SSC');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r
JOIN sys_permission p ON p.perm_code IN ('page:/hr/retire')
WHERE r.role_code IN ('SUPER_ADMIN','HR_ADMIN','HR_ER','HR_COMP','HR_SSC');
