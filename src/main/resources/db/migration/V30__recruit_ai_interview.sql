-- ============================================================
-- V30: recruit + AI interview + roles
-- ============================================================

INSERT INTO sys_role (id, role_name, role_code, description, status)
SELECT 8, '面试官', 'INTERVIEWER', '招聘面试官：岗位/申请/模拟面试与筛选', 1
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 8 OR role_code = 'INTERVIEWER');

INSERT INTO sys_role (id, role_name, role_code, description, status)
SELECT 9, '求职者', 'CANDIDATE', '求职者：投递简历、参加模拟面试、查看本人报告', 1
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE id = 9 OR role_code = 'CANDIDATE');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 63, 1, '招聘工作台', 'page:/hr/recruit', 1, '/hr/recruit', 20, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id = 63 OR perm_code = 'page:/hr/recruit');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 64, 1, '我的求职', 'page:/hr/recruit-mine', 1, '/hr/recruit-mine', 21, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id = 64 OR perm_code = 'page:/hr/recruit-mine');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 65, 1, 'AI面试室', 'page:/hr/interview-room', 1, '/hr/interview-room', 22, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id = 65 OR perm_code = 'page:/hr/interview-room');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 111, 300, '招聘管理', 'feat.recruit.manage', 2, NULL, 20, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id = 111 OR perm_code = 'feat.recruit.manage');

INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
SELECT 112, 300, '参加模拟面试', 'feat.interview.run', 2, NULL, 21, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE id = 112 OR perm_code = 'feat.interview.run');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
  'page:/hr/recruit', 'page:/hr/interview-room', 'feat.recruit.manage', 'feat.interview.run',
  'menu.workspace', 'page:/workspace', 'page:/hr/todo'
)
WHERE r.role_code IN ('SUPER_ADMIN', 'HR_ADMIN', 'HR_SSC', 'HR_ER', 'INTERVIEWER');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
  'page:/hr/recruit-mine', 'page:/hr/interview-room', 'feat.interview.run',
  'menu.workspace', 'page:/workspace'
)
WHERE r.role_code = 'CANDIDATE';

INSERT INTO sys_user (id, username, password, employee_id, status)
SELECT 24, 'candidate1', '$2a$10$BC4jmJLwF1pCzhA9puK6buySp5Z3JdMbkorxNG2Gk1KzaCooH8n06', NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 24 OR username = 'candidate1');

INSERT INTO sys_user (id, username, password, employee_id, status)
SELECT 25, 'interviewer1', '$2a$10$BC4jmJLwF1pCzhA9puK6buySp5Z3JdMbkorxNG2Gk1KzaCooH8n06', NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 25 OR username = 'interviewer1');

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id FROM sys_user u
JOIN sys_role r ON r.role_code = 'CANDIDATE'
WHERE u.username = 'candidate1';

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id FROM sys_user u
JOIN sys_role r ON r.role_code = 'INTERVIEWER'
WHERE u.username = 'interviewer1';

CREATE TABLE IF NOT EXISTS hr_job_post (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    title           VARCHAR(128)  NOT NULL,
    jd_text         MEDIUMTEXT    NULL,
    status          VARCHAR(32)   NOT NULL DEFAULT 'OPEN',
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_job_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='招聘岗位';

CREATE TABLE IF NOT EXISTS hr_job_application (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    job_post_id     BIGINT        NOT NULL,
    candidate_user_id BIGINT      NOT NULL,
    resume_file_path VARCHAR(512) NULL,
    resume_file_name VARCHAR(256) NULL,
    resume_text     MEDIUMTEXT    NULL,
    status          VARCHAR(32)   NOT NULL DEFAULT 'APPLIED',
    invite_id       BIGINT        NULL,
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_app_job (job_post_id),
    KEY idx_app_candidate (candidate_user_id),
    KEY idx_app_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='求职申请';

CREATE TABLE IF NOT EXISTS hr_recruit_invite (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    job_post_id     BIGINT        NOT NULL,
    token           VARCHAR(64)   NOT NULL,
    expire_at       DATETIME      NULL,
    used_at         DATETIME      NULL,
    used_by_user_id BIGINT        NULL,
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_invite_token (token),
    KEY idx_invite_job (job_post_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='招聘邀请';

CREATE TABLE IF NOT EXISTS hr_interview_session (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    application_id  BIGINT        NOT NULL,
    room_name       VARCHAR(128)  NULL,
    difficulty      VARCHAR(32)   NOT NULL DEFAULT 'mid',
    max_rounds      INT           NOT NULL DEFAULT 5,
    current_round   INT           NOT NULL DEFAULT 0,
    status          VARCHAR(32)   NOT NULL DEFAULT 'CREATED',
    total_score     INT           NULL,
    started_at      DATETIME      NULL,
    ended_at        DATETIME      NULL,
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_iv_app (application_id),
    KEY idx_iv_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模拟面试会话';

CREATE TABLE IF NOT EXISTS hr_interview_message (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    session_id      BIGINT        NOT NULL,
    role            VARCHAR(16)   NOT NULL,
    content         MEDIUMTEXT    NOT NULL,
    round_no        INT           NULL,
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_msg_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='面试对话';

CREATE TABLE IF NOT EXISTS hr_interview_report (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    session_id      BIGINT        NOT NULL,
    total_score     INT           NOT NULL DEFAULT 0,
    dimensions_json JSON          NULL,
    strengths_json  JSON          NULL,
    weaknesses_json JSON          NULL,
    suggestions_json JSON         NULL,
    highlights_json JSON          NULL,
    raw_json        MEDIUMTEXT    NULL,
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_report_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='面试评分报告';

CREATE TABLE IF NOT EXISTS hr_interview_recording (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    session_id      BIGINT        NOT NULL,
    egress_id       VARCHAR(128)  NULL,
    file_path       VARCHAR(512)  NULL,
    file_url        VARCHAR(512)  NULL,
    content_type    VARCHAR(128)  NULL,
    duration_sec    INT           NULL,
    source          VARCHAR(32)   NOT NULL DEFAULT 'CLIENT',
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_rec_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='面试录像';

CREATE TABLE IF NOT EXISTS hr_interview_proctor_event (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    session_id      BIGINT        NOT NULL,
    event_type      VARCHAR(64)   NOT NULL,
    detail          VARCHAR(512)  NULL,
    occurred_at     DATETIME      NOT NULL,
    created_by      BIGINT        NULL,
    updated_by      BIGINT        NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_proc_session (session_id),
    KEY idx_proc_type (event_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='反作弊事件';

INSERT INTO hr_job_post (id, title, jd_text, status, created_by)
SELECT 1, 'Java 后端开发工程师',
       '负责人事系统后端开发与维护；熟悉 Spring Boot、MySQL；有 AI/WebRTC 经验加分。',
       'OPEN', 25
WHERE NOT EXISTS (SELECT 1 FROM hr_job_post WHERE id = 1);
