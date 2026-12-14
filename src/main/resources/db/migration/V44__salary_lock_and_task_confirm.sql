-- 薪酬锁定、版本留痕、奖惩开关；任务进度确认与超时标记

SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hr_salary' AND COLUMN_NAME = 'version_no'
);
SET @sql := IF(@col = 0,
  'ALTER TABLE hr_salary
     ADD COLUMN version_no INT NOT NULL DEFAULT 1 COMMENT ''核算版本'' AFTER status,
     ADD COLUMN locked TINYINT NOT NULL DEFAULT 1 COMMENT ''1已锁定'' AFTER version_no,
     ADD COLUMN trace_detail VARCHAR(1000) NULL COMMENT ''金额来源'' AFTER locked',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS hr_salary_revision (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    salary_id         BIGINT        NOT NULL,
    version_no        INT           NOT NULL,
    base_salary       DECIMAL(10,2) NOT NULL DEFAULT 0,
    seniority_pay     DECIMAL(10,2) NOT NULL DEFAULT 0,
    task_bonus        DECIMAL(10,2) NOT NULL DEFAULT 0,
    bonus             DECIMAL(10,2) NOT NULL DEFAULT 0,
    deduction         DECIMAL(10,2) NOT NULL DEFAULT 0,
    social_insurance  DECIMAL(12,2) NOT NULL DEFAULT 0,
    housing_fund      DECIMAL(12,2) NOT NULL DEFAULT 0,
    income_tax        DECIMAL(12,2) NOT NULL DEFAULT 0,
    actual_salary     DECIMAL(10,2) NOT NULL DEFAULT 0,
    trace_detail      VARCHAR(1000) NULL,
    reason            VARCHAR(255)  NULL,
    operator_emp_id   BIGINT        NULL,
    created_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_salary_revision (salary_id, version_no)
) ENGINE=InnoDB COMMENT='薪资核算历史版本';

CREATE TABLE IF NOT EXISTS hr_salary_adjust (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    salary_id         BIGINT       NOT NULL,
    reason            VARCHAR(255) NOT NULL,
    status            TINYINT      NOT NULL DEFAULT 0 COMMENT '0待审 1通过 2驳回',
    applicant_emp_id  BIGINT       NULL,
    approver_emp_id   BIGINT       NULL,
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at        DATETIME     NULL,
    PRIMARY KEY (id),
    KEY idx_salary_adjust (salary_id, status)
) ENGINE=InnoDB COMMENT='薪资重算申请';

CREATE TABLE IF NOT EXISTS hr_salary_reward_switch (
    salary_month  CHAR(7)  NOT NULL,
    enabled       TINYINT  NOT NULL DEFAULT 1 COMMENT '1本月启用奖惩',
    updated_by    BIGINT   NULL,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (salary_month)
) ENGINE=InnoDB COMMENT='月度奖惩开关';

CREATE TABLE IF NOT EXISTS hr_salary_rule_log (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    biz_type         VARCHAR(32)  NOT NULL,
    biz_key          VARCHAR(64)  NOT NULL,
    before_text      VARCHAR(500) NULL,
    after_text       VARCHAR(500) NULL,
    operator_emp_id  BIGINT       NULL,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
) ENGINE=InnoDB COMMENT='薪酬规则变更日志';

SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hr_task_assignee' AND COLUMN_NAME = 'progress_confirmed'
);
SET @sql := IF(@col = 0,
  'ALTER TABLE hr_task_assignee
     ADD COLUMN progress_confirmed TINYINT NOT NULL DEFAULT 0 COMMENT ''1进度已确认'' AFTER finish_time,
     ADD COLUMN confirmed_by BIGINT NULL AFTER progress_confirmed,
     ADD COLUMN confirmed_at DATETIME NULL AFTER confirmed_by,
     ADD COLUMN confirm_comment VARCHAR(255) NULL AFTER confirmed_at',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE hr_task_assignee
SET progress_confirmed = 1
WHERE status = 2 AND score_grade IS NOT NULL AND progress_confirmed = 0;

SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hr_task' AND COLUMN_NAME = 'overdue_marked'
);
SET @sql := IF(@col = 0,
  'ALTER TABLE hr_task ADD COLUMN overdue_marked TINYINT NOT NULL DEFAULT 0 COMMENT ''1已标记超时'' AFTER due_time',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
