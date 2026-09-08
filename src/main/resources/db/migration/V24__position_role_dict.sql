-- position role dict
CREATE TABLE IF NOT EXISTS hr_position_role_dict (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    position_id   BIGINT       NOT NULL COMMENT 'position id',
    role_code     VARCHAR(32)  NOT NULL COMMENT 'HR_ADMIN/DEPT_MANAGER/EMPLOYEE',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1 enable 0 disable',
    remark        VARCHAR(255) DEFAULT NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT       DEFAULT NULL,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT       DEFAULT NULL,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_position (position_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='position role dict';

INSERT INTO hr_position_role_dict (position_id, role_code, status, remark)
VALUES
    (1,  'HR_ADMIN',     1, 'HR_MGR'),
    (2,  'DEPT_MANAGER', 1, 'TECH_MGR'),
    (3,  'EMPLOYEE',     1, 'DEV'),
    (4,  'EMPLOYEE',     1, 'DEV_JR'),
    (5,  'DEPT_MANAGER', 1, 'FIN_MGR'),
    (6,  'EMPLOYEE',     1, 'ACCNT'),
    (7,  'DEPT_MANAGER', 1, 'PM'),
    (8,  'EMPLOYEE',     1, 'PM_ASST'),
    (9,  'DEPT_MANAGER', 1, 'MKT_MGR'),
    (10, 'HR_ADMIN',     1, 'HR_SPEC'),
    (11, 'EMPLOYEE',     1, 'QA')
ON DUPLICATE KEY UPDATE
    role_code = VALUES(role_code),
    status = VALUES(status),
    remark = VALUES(remark);
