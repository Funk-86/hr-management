-- recruit job links to org position; hire creates employee
ALTER TABLE hr_job_post
    ADD COLUMN position_id BIGINT NULL COMMENT 'org position id' AFTER jd_text;

ALTER TABLE hr_job_application
    ADD COLUMN hired_employee_id BIGINT NULL COMMENT 'hired employee id' AFTER invite_id;

UPDATE hr_job_post jp
    JOIN sys_position p ON p.position_code = 'DEV' AND p.deleted = 0
SET jp.position_id = p.id
WHERE jp.id = 1 AND jp.position_id IS NULL;
