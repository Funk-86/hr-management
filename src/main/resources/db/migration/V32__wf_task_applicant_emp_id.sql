SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'wf_task' AND COLUMN_NAME = 'applicant_emp_id');
SET @sql := IF(@col = 0, 'ALTER TABLE wf_task ADD COLUMN applicant_emp_id BIGINT NULL, ADD INDEX idx_wf_task_applicant (applicant_emp_id)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE wf_task t INNER JOIN hr_leave_request lr ON t.biz_type = 'LEAVE' AND t.biz_id = lr.id SET t.applicant_emp_id = lr.employee_id WHERE t.applicant_emp_id IS NULL;