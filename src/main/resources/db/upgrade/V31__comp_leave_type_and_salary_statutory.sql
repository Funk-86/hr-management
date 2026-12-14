-- V31: COMP leave type + salary statutory rules
INSERT INTO hr_leave_type (id, type_name, type_code, max_days, status)
SELECT 6, '调休', 'COMP', NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM hr_leave_type WHERE type_code = 'COMP' OR id = 6);
UPDATE hr_leave_type SET type_name = '调休' WHERE type_code = 'COMP';

CREATE TABLE IF NOT EXISTS hr_salary_statutory_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  rule_code VARCHAR(32) NOT NULL,
  rule_name VARCHAR(64) NOT NULL,
  rate DECIMAL(8,4) NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  UNIQUE KEY uk_salary_statutory_code (rule_code)
);

INSERT INTO hr_salary_statutory_rule (rule_code, rule_name, rate, enabled, remark)
SELECT 'SOCIAL', '社保个人部分', 0.1050, 1, 'demo'
WHERE NOT EXISTS (SELECT 1 FROM hr_salary_statutory_rule WHERE rule_code = 'SOCIAL');
INSERT INTO hr_salary_statutory_rule (rule_code, rule_name, rate, enabled, remark)
SELECT 'HOUSING', '公积金个人部分', 0.0700, 1, 'demo'
WHERE NOT EXISTS (SELECT 1 FROM hr_salary_statutory_rule WHERE rule_code = 'HOUSING');
INSERT INTO hr_salary_statutory_rule (rule_code, rule_name, rate, enabled, remark)
SELECT 'TAX_RATE', '个税简易税率', 0.0300, 1, 'demo'
WHERE NOT EXISTS (SELECT 1 FROM hr_salary_statutory_rule WHERE rule_code = 'TAX_RATE');

SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hr_salary' AND COLUMN_NAME = 'social_insurance');
SET @sql := IF(@col = 0, 'ALTER TABLE hr_salary ADD COLUMN social_insurance DECIMAL(12,2) NOT NULL DEFAULT 0, ADD COLUMN housing_fund DECIMAL(12,2) NOT NULL DEFAULT 0, ADD COLUMN income_tax DECIMAL(12,2) NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
