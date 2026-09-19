-- V28: 有效工龄调整字段 + 工龄薪档表 + 薪资拆分列 + 页面权限

SET @exist := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hr_employee' AND COLUMN_NAME = 'seniority_adjust_years'
);
SET @sql := IF(@exist = 0,
  'ALTER TABLE hr_employee ADD COLUMN seniority_adjust_years INT NOT NULL DEFAULT 0 COMMENT ''认可工龄调整年数'' AFTER hire_date',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS hr_seniority_grade (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  min_years       INT            NOT NULL COMMENT '工龄下限(含)',
  max_years       INT            NOT NULL COMMENT '工龄上限(不含)',
  seniority_pay   DECIMAL(10,2)  NOT NULL DEFAULT 0 COMMENT '工龄津贴/月',
  salary_coeff    DECIMAL(6,4)   NOT NULL DEFAULT 1.0000 COMMENT '基本工资系数',
  status          TINYINT        NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark          VARCHAR(255)   DEFAULT NULL,
  created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_years (min_years, max_years)
) COMMENT='工龄薪档';

INSERT INTO hr_seniority_grade (min_years, max_years, seniority_pay, salary_coeff, status, remark)
SELECT 0, 1, 0, 1.0000, 1, '不满1年'
WHERE NOT EXISTS (SELECT 1 FROM hr_seniority_grade WHERE min_years=0 AND max_years=1);
INSERT INTO hr_seniority_grade (min_years, max_years, seniority_pay, salary_coeff, status, remark)
SELECT 1, 3, 200, 1.0000, 1, '1-3年'
WHERE NOT EXISTS (SELECT 1 FROM hr_seniority_grade WHERE min_years=1 AND max_years=3);
INSERT INTO hr_seniority_grade (min_years, max_years, seniority_pay, salary_coeff, status, remark)
SELECT 3, 5, 500, 1.0500, 1, '3-5年'
WHERE NOT EXISTS (SELECT 1 FROM hr_seniority_grade WHERE min_years=3 AND max_years=5);
INSERT INTO hr_seniority_grade (min_years, max_years, seniority_pay, salary_coeff, status, remark)
SELECT 5, 10, 800, 1.1000, 1, '5-10年'
WHERE NOT EXISTS (SELECT 1 FROM hr_seniority_grade WHERE min_years=5 AND max_years=10);
INSERT INTO hr_seniority_grade (min_years, max_years, seniority_pay, salary_coeff, status, remark)
SELECT 10, 999, 1200, 1.1500, 1, '10年及以上'
WHERE NOT EXISTS (SELECT 1 FROM hr_seniority_grade WHERE min_years=10 AND max_years=999);

-- 薪资表增加工龄相关列
SET @exist := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hr_salary' AND COLUMN_NAME = 'seniority_pay'
);
SET @sql := IF(@exist = 0,
  'ALTER TABLE hr_salary ADD COLUMN seniority_pay DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT ''工龄津贴'' AFTER base_salary, ADD COLUMN seniority_years INT NULL COMMENT ''发薪时有效工龄'' AFTER seniority_pay',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 页面权限
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 54, 5, '工龄薪档', 'page:/hr/seniority-grade', 1, '/hr/seniority-grade', 3, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id = 54 OR perm_code = 'page:/hr/seniority-grade');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r
JOIN sys_permission p ON p.perm_code = 'page:/hr/seniority-grade'
WHERE r.role_code IN ('SUPER_ADMIN', 'HR_ADMIN', 'HR_COMP');
