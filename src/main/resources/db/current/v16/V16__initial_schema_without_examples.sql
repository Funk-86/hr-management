-- 空库初始化，使用连接指定的数据库。只创建表、基础字典与角色权限。
-- 1. 组织架构
-- ------------------------------------------------------------

-- 部门表（支持树形结构）
CREATE TABLE sys_department (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '部门ID',
    parent_id   BIGINT       DEFAULT 0 COMMENT '父部门ID，0表示根节点',
    dept_name   VARCHAR(64)  NOT NULL COMMENT '部门名称',
    dept_code   VARCHAR(32)  NOT NULL COMMENT '部门编码',
    leader_id   BIGINT       DEFAULT NULL COMMENT '部门负责人（员工ID）',
    sort_order  INT          DEFAULT 0 COMMENT '排序',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：0-禁用 1-启用',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT       DEFAULT NULL,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by  BIGINT       DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删 1-已删',
    PRIMARY KEY (id),
    UNIQUE KEY uk_dept_code (dept_code),
    KEY idx_parent_id (parent_id)
) ENGINE=InnoDB COMMENT='部门表';

-- 岗位表
CREATE TABLE sys_position (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '岗位ID',
    position_name VARCHAR(64)  NOT NULL COMMENT '岗位名称',
    position_code VARCHAR(32)  NOT NULL COMMENT '岗位编码',
    dept_id       BIGINT       NOT NULL COMMENT '所属部门ID',
    level         TINYINT      DEFAULT 1 COMMENT '职级：1-普通 2-主管 3-经理 4-总监',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：0-禁用 1-启用',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT       DEFAULT NULL,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT       DEFAULT NULL,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_position_code (position_code),
    KEY idx_dept_id (dept_id)
) ENGINE=InnoDB COMMENT='岗位表';

-- ------------------------------------------------------------
-- 2. 员工管理
-- ------------------------------------------------------------

CREATE TABLE hr_employee (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '员工ID',
    emp_no          VARCHAR(32)  NOT NULL COMMENT '工号',
    name            VARCHAR(64)  NOT NULL COMMENT '姓名',
    gender          TINYINT      DEFAULT 1 COMMENT '性别：1-男 2-女',
    phone           VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
    email           VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    id_card         VARCHAR(18)  DEFAULT NULL COMMENT '身份证号',
    dept_id         BIGINT       NOT NULL COMMENT '所属部门ID',
    position_id     BIGINT       NOT NULL COMMENT '岗位ID',
    base_salary     DECIMAL(10,2) DEFAULT NULL COMMENT '个人底薪（调薪生效后覆盖岗位字典）',
    hire_date       DATE         NOT NULL COMMENT '入职日期',
    probation_end   DATE         DEFAULT NULL COMMENT '试用期结束日期',
    employment_type TINYINT      DEFAULT 1 COMMENT '用工类型：1-全职 2-兼职 3-实习',
    status          TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-在职 2-试用期 3-离职',
    leave_date      DATE         DEFAULT NULL COMMENT '离职日期',
    avatar          VARCHAR(512) DEFAULT NULL COMMENT '头像 OSS 对象 Key',
    remark          VARCHAR(500) DEFAULT NULL COMMENT '备注',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by      BIGINT       DEFAULT NULL,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by      BIGINT       DEFAULT NULL,
    deleted         TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_emp_no (emp_no),
    KEY idx_dept_id (dept_id),
    KEY idx_position_id (position_id),
    KEY idx_status (status)
) ENGINE=InnoDB COMMENT='员工表';

-- ------------------------------------------------------------
-- 3. 用户与权限（RBAC）
-- ------------------------------------------------------------

CREATE TABLE sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username    VARCHAR(64)  NOT NULL COMMENT '登录用户名',
    password    VARCHAR(128) NOT NULL COMMENT '密码（BCrypt加密）',
    employee_id BIGINT       DEFAULT NULL COMMENT '关联员工ID',
    avatar      VARCHAR(512) DEFAULT NULL COMMENT '头像 OSS 对象 Key（无关联员工时使用）',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：0-禁用 1-启用',
    last_login  DATETIME     DEFAULT NULL COMMENT '最后登录时间',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT       DEFAULT NULL,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by  BIGINT       DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_employee_id (employee_id)
) ENGINE=InnoDB COMMENT='系统用户表';

CREATE TABLE sys_role (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '角色ID',
    role_name   VARCHAR(64)  NOT NULL COMMENT '角色名称',
    role_code   VARCHAR(32)  NOT NULL COMMENT '角色编码',
    description VARCHAR(255) DEFAULT NULL COMMENT '描述',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：0-禁用 1-启用',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT       DEFAULT NULL,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by  BIGINT       DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB COMMENT='角色表';

CREATE TABLE sys_permission (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '权限ID',
    parent_id   BIGINT       DEFAULT 0 COMMENT '父权限ID',
    perm_name   VARCHAR(128) NOT NULL COMMENT '权限名称',
    perm_code   VARCHAR(128) NOT NULL COMMENT '权限编码',
    perm_type   TINYINT      NOT NULL COMMENT '类型：1-菜单 2-按钮 3-接口',
    path        VARCHAR(255) DEFAULT NULL COMMENT '路由/接口路径',
    method      VARCHAR(16)  DEFAULT NULL COMMENT 'HTTP方法',
    sort_order  INT          DEFAULT 0,
    status      TINYINT      NOT NULL DEFAULT 1,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT       DEFAULT NULL,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by  BIGINT       DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_perm_code (perm_code)
) ENGINE=InnoDB COMMENT='权限表';

CREATE TABLE sys_user_role (
    id      BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id)
) ENGINE=InnoDB COMMENT='用户角色关联表';

CREATE TABLE sys_role_permission (
    id            BIGINT NOT NULL AUTO_INCREMENT,
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_perm (role_id, permission_id)
) ENGINE=InnoDB COMMENT='角色权限关联表';

-- ------------------------------------------------------------
-- 4. 考勤管理
-- ------------------------------------------------------------

CREATE TABLE hr_attendance (
    id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '考勤ID',
    employee_id  BIGINT      NOT NULL COMMENT '员工ID',
    attend_date  DATE        NOT NULL COMMENT '考勤日期',
    check_in     TIME        DEFAULT NULL COMMENT '上班打卡时间',
    check_out    TIME        DEFAULT NULL COMMENT '下班打卡时间',
    status       TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1-正常 2-迟到 3-早退 4-缺勤 5-请假 6-外勤',
    work_hours   DECIMAL(4,1) DEFAULT NULL COMMENT '工作时长（小时）',
    remark       VARCHAR(255) DEFAULT NULL COMMENT '备注',
    created_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by   BIGINT      DEFAULT NULL,
    updated_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by   BIGINT      DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_emp_date (employee_id, attend_date),
    KEY idx_attend_date (attend_date)
) ENGINE=InnoDB COMMENT='考勤记录表';

-- ------------------------------------------------------------
-- 5. 请假管理
-- ------------------------------------------------------------

CREATE TABLE hr_leave_type (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '假期类型ID',
    type_name   VARCHAR(32)  NOT NULL COMMENT '类型名称（年假/病假/事假等）',
    type_code   VARCHAR(16)  NOT NULL COMMENT '类型编码',
    max_days    INT          DEFAULT NULL COMMENT '每年最大天数，NULL表示不限',
    status      TINYINT      NOT NULL DEFAULT 1,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT       DEFAULT NULL,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by  BIGINT       DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_type_code (type_code)
) ENGINE=InnoDB COMMENT='假期类型表';

CREATE TABLE hr_leave_request (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '请假ID',
    employee_id   BIGINT       NOT NULL COMMENT '申请人ID',
    leave_type_id BIGINT       NOT NULL COMMENT '假期类型ID',
    start_time    DATETIME     NOT NULL COMMENT '开始时间',
    end_time      DATETIME     NOT NULL COMMENT '结束时间',
    days          DECIMAL(4,1) NOT NULL COMMENT '请假天数',
    reason        VARCHAR(500) NOT NULL COMMENT '请假原因',
    status        TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0-待审批 1-已通过 2-已拒绝 3-已撤销',
    approver_id   BIGINT       DEFAULT NULL COMMENT '审批人ID',
    approve_time  DATETIME     DEFAULT NULL COMMENT '审批时间',
    approve_remark VARCHAR(255) DEFAULT NULL COMMENT '审批备注',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT       DEFAULT NULL,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT       DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_employee_id (employee_id),
    KEY idx_status (status)
) ENGINE=InnoDB COMMENT='请假申请表';

-- ------------------------------------------------------------
-- 6. 薪资管理（简化版）
-- ------------------------------------------------------------

CREATE TABLE hr_salary (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '薪资记录ID',
    employee_id   BIGINT        NOT NULL COMMENT '员工ID',
    salary_month  CHAR(7)       NOT NULL COMMENT '薪资月份，如 2026-06',
    position_id   BIGINT        DEFAULT NULL COMMENT '岗位快照',
    base_salary   DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '基本工资',
    task_bonus    DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '任务评分奖金汇总',
    bonus         DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '最终奖金',
    deduction     DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '扣款',
    actual_salary DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '实发工资',
    status        TINYINT       NOT NULL DEFAULT 0 COMMENT '状态：0-待发放 1-已发放',
    pay_date      DATE          DEFAULT NULL COMMENT '发放日期',
    remark        VARCHAR(255)  DEFAULT NULL,
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT        DEFAULT NULL,
    updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT        DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_emp_month (employee_id, salary_month)
) ENGINE=InnoDB COMMENT='薪资表';

CREATE TABLE hr_salary_base_dict (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    position_id   BIGINT        NOT NULL COMMENT '岗位ID',
    base_salary   DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '基本工资',
    status        TINYINT       NOT NULL DEFAULT 1 COMMENT '1-启用 0-停用',
    remark        VARCHAR(255)  DEFAULT NULL,
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT        DEFAULT NULL,
    updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT        DEFAULT NULL,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_position (position_id)
) ENGINE=InnoDB COMMENT='岗位底薪字典';

CREATE TABLE hr_task_score_bonus_dict (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    grade         TINYINT       NOT NULL COMMENT '1优 2良 3中 4合格 5差',
    grade_label   VARCHAR(16)   NOT NULL COMMENT '等级名称',
    bonus_amount  DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '奖金金额',
    status        TINYINT       NOT NULL DEFAULT 1 COMMENT '1-启用 0-停用',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT        DEFAULT NULL,
    updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT        DEFAULT NULL,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_grade (grade)
) ENGINE=InnoDB COMMENT='任务评分奖金字典';

INSERT INTO hr_task_score_bonus_dict (grade, grade_label, bonus_amount, status) VALUES
    (1, '优', 500.00, 1),
    (2, '良', 300.00, 1),
    (3, '中', 150.00, 1),
    (4, '合格', 50.00, 1),
    (5, '差', 0.00, 1);

-- ------------------------------------------------------------
-- 7. 操作日志（审计）
-- ------------------------------------------------------------

CREATE TABLE sys_operation_log (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    user_id        BIGINT       DEFAULT NULL COMMENT '操作人ID',
    module         VARCHAR(64)  DEFAULT NULL COMMENT '模块名称',
    operation      VARCHAR(64)  DEFAULT NULL COMMENT '操作类型',
    method         VARCHAR(255) DEFAULT NULL COMMENT '请求方法',
    params         TEXT         DEFAULT NULL COMMENT '请求参数短摘要',

    ip             VARCHAR(64)  DEFAULT NULL COMMENT 'IP地址',
    status         TINYINT      DEFAULT 1 COMMENT '0-失败 1-成功',
    error_msg      TEXT         DEFAULT NULL,
    duration       BIGINT       DEFAULT NULL COMMENT '耗时（毫秒）',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by     BIGINT       DEFAULT NULL,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by     BIGINT       DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_user_id (user_id),
    KEY idx_created_at (created_at)
) ENGINE=InnoDB COMMENT='操作日志表';

-- ------------------------------------------------------------
-- 7.1 任务管理
-- ------------------------------------------------------------

CREATE TABLE hr_project (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    name            VARCHAR(128)  NOT NULL COMMENT '项目名称',
    description     VARCHAR(1000) DEFAULT NULL COMMENT '项目说明',
    owner_id        BIGINT        NOT NULL COMMENT '负责人（员工ID）',
    dept_id         BIGINT        DEFAULT NULL COMMENT '归属部门',
    status          TINYINT       NOT NULL DEFAULT 1 COMMENT '0规划 1进行中 2已完成 3已关闭',
    progress        TINYINT       NOT NULL DEFAULT 0 COMMENT '进度 0-100',
    progress_locked TINYINT       NOT NULL DEFAULT 0 COMMENT '1=已锁定/手调进度',
    start_date      DATE          DEFAULT NULL,
    end_date        DATE          DEFAULT NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by      BIGINT        DEFAULT NULL,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by      BIGINT        DEFAULT NULL,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_owner (owner_id),
    KEY idx_status (status)
) ENGINE=InnoDB COMMENT='项目表';

CREATE TABLE hr_project_member (
    id            BIGINT   NOT NULL AUTO_INCREMENT,
    project_id    BIGINT   NOT NULL,
    employee_id   BIGINT   NOT NULL,
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT   DEFAULT NULL,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT   DEFAULT NULL,
    deleted       TINYINT  NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_project_emp (project_id, employee_id),
    KEY idx_employee (employee_id)
) ENGINE=InnoDB COMMENT='项目成员';

CREATE TABLE hr_task (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '任务ID',
    title         VARCHAR(128)  NOT NULL COMMENT '任务标题',
    content       VARCHAR(2000) DEFAULT NULL COMMENT '任务说明',
    parent_id     BIGINT        NOT NULL DEFAULT 0 COMMENT '父任务ID，0表示根任务',
    project_id    BIGINT        DEFAULT NULL COMMENT '所属项目ID',
    creator_id    BIGINT        NOT NULL COMMENT '创建人（员工ID）',
    dept_id       BIGINT        DEFAULT NULL COMMENT '归属部门ID',
    priority      TINYINT       NOT NULL DEFAULT 2 COMMENT '优先级：1-低 2-中 3-高',
    status        TINYINT       NOT NULL DEFAULT 0 COMMENT '整体状态：0-待接收 1-进行中 2-已完成 3-已关闭',
    start_time    DATETIME      DEFAULT NULL COMMENT '开始时间',
    due_time      DATETIME      DEFAULT NULL COMMENT '截止时间',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT        DEFAULT NULL COMMENT '创建人用户ID',
    updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT        DEFAULT NULL COMMENT '更新人用户ID',
    deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删 1-已删',
    PRIMARY KEY (id),
    KEY idx_parent_id (parent_id),
    KEY idx_project_id (project_id),
    KEY idx_creator_id (creator_id),
    KEY idx_dept_status (dept_id, status),
    KEY idx_due_time (due_time)
) ENGINE=InnoDB COMMENT='任务主表';

CREATE TABLE hr_task_assignee (
    id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id        BIGINT        NOT NULL COMMENT '任务ID',
    employee_id    BIGINT        NOT NULL COMMENT '执行人（员工ID）',
    status         TINYINT       NOT NULL DEFAULT 0 COMMENT '0-待接收 1-进行中 2-已完成 3-已驳回 4-已关闭',
    progress       TINYINT       NOT NULL DEFAULT 0 COMMENT '进度 0-100',
    feedback       VARCHAR(1000) DEFAULT NULL COMMENT '进度/完成说明',
    reject_reason  VARCHAR(500)  DEFAULT NULL COMMENT '驳回原因',
    accept_time    DATETIME      DEFAULT NULL COMMENT '接收时间',
    finish_time    DATETIME      DEFAULT NULL COMMENT '完成时间',
    score_grade    TINYINT       DEFAULT NULL COMMENT '评分等级 1优~5差',
    score_bonus    DECIMAL(10,2) DEFAULT NULL COMMENT '评分奖金',
    scored_by      BIGINT        DEFAULT NULL COMMENT '评分人员工ID',
    scored_at      DATETIME      DEFAULT NULL COMMENT '评分时间',
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by     BIGINT        DEFAULT NULL COMMENT '创建人用户ID',
    updated_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by     BIGINT        DEFAULT NULL COMMENT '更新人用户ID',
    deleted        TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_emp (task_id, employee_id),
    KEY idx_employee_status (employee_id, status),
    KEY idx_task_id (task_id)
) ENGINE=InnoDB COMMENT='任务执行人表';

CREATE TABLE hr_task_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id       BIGINT       NOT NULL COMMENT '任务ID',
    operator_id   BIGINT       NOT NULL COMMENT '操作人（员工ID）',
    action        VARCHAR(32)  NOT NULL COMMENT 'CREATE/ACCEPT/PROGRESS/FINISH/REJECT/URGE/CLOSE',
    remark        VARCHAR(500) DEFAULT NULL COMMENT '备注',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_task_id (task_id),
    KEY idx_operator_id (operator_id)
) ENGINE=InnoDB COMMENT='任务操作日志表';

CREATE TABLE hr_task_attachment (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id       BIGINT        NOT NULL COMMENT '任务ID',
    object_key    VARCHAR(512)  NOT NULL COMMENT 'OSS 对象 Key',
    file_name     VARCHAR(255)  NOT NULL COMMENT '原始文件名',
    content_type  VARCHAR(128)  DEFAULT NULL COMMENT 'MIME 类型',
    file_size     BIGINT        NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    uploader_id   BIGINT        NOT NULL COMMENT '上传人（员工ID）',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT        DEFAULT NULL,
    updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT        DEFAULT NULL,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_task_id (task_id)
) ENGINE=InnoDB COMMENT='任务附件表';

CREATE TABLE hr_employee_document (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    employee_id   BIGINT        NOT NULL COMMENT '所属员工',
    doc_type      TINYINT       NOT NULL DEFAULT 4 COMMENT '1劳动合同 2保密协议 3薪资确认单 4其他',
    title         VARCHAR(128)  DEFAULT NULL COMMENT '文档标题',
    object_key    VARCHAR(512)  NOT NULL COMMENT 'OSS 对象 Key',
    file_name     VARCHAR(255)  NOT NULL COMMENT '原始文件名',
    content_type  VARCHAR(128)  DEFAULT NULL COMMENT 'MIME 类型',
    file_size     BIGINT        NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    effective_date DATE         DEFAULT NULL COMMENT '生效日期',
    expire_date   DATE          DEFAULT NULL COMMENT '到期日期',
    remark        VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    uploader_id   BIGINT        DEFAULT NULL COMMENT '上传人员工ID',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT        DEFAULT NULL,
    updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT        DEFAULT NULL,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_employee_id (employee_id),
    KEY idx_doc_type (doc_type),
    KEY idx_expire_date (expire_date)
) ENGINE=InnoDB COMMENT='员工文档表';

CREATE TABLE hr_performance_review (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    employee_id     BIGINT        NOT NULL COMMENT '被考核员工',
    period_type     TINYINT       NOT NULL COMMENT '1月度 2季度',
    period_key      VARCHAR(16)   NOT NULL COMMENT '如 2026-08 / 2026-Q3',
    score_grade     TINYINT       DEFAULT NULL COMMENT '1优 2良 3中 4合格 5差',
    comment_text    VARCHAR(1000) DEFAULT NULL COMMENT '评语',
    task_done_count INT           DEFAULT NULL COMMENT '周期内完成任务数快照',
    task_total_count INT          DEFAULT NULL COMMENT '周期内参与任务数快照',
    task_avg_grade  DECIMAL(4,2)  DEFAULT NULL COMMENT '周期内任务评分均分快照',
    reviewer_id     BIGINT        NOT NULL COMMENT '评分人（员工ID）',
    status          TINYINT       NOT NULL DEFAULT 0 COMMENT '0草稿 1已提交 2已确认',
    confirmed_at    DATETIME      DEFAULT NULL,
    confirmed_by    BIGINT        DEFAULT NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by      BIGINT        DEFAULT NULL,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by      BIGINT        DEFAULT NULL,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_emp_period (employee_id, period_type, period_key),
    KEY idx_period (period_type, period_key),
    KEY idx_reviewer (reviewer_id),
    KEY idx_status (status)
) ENGINE=InnoDB COMMENT='绩效考核单';

CREATE TABLE hr_personnel_change (
    id                BIGINT         NOT NULL AUTO_INCREMENT,
    change_type       TINYINT        NOT NULL COMMENT '1调岗 2调薪 3离职 4入职完善',
    employee_id       BIGINT         NOT NULL,
    from_dept_id      BIGINT         DEFAULT NULL,
    to_dept_id        BIGINT         DEFAULT NULL,
    from_position_id  BIGINT         DEFAULT NULL,
    to_position_id    BIGINT         DEFAULT NULL,
    old_salary        DECIMAL(10,2)  DEFAULT NULL,
    new_salary        DECIMAL(10,2)  DEFAULT NULL,
    effective_date    DATE           DEFAULT NULL,
    reason            VARCHAR(500)   DEFAULT NULL,
    status            TINYINT        NOT NULL DEFAULT 0 COMMENT '0待审批 1已通过 2已拒绝 3已撤销 4已生效',
    applicant_id      BIGINT         NOT NULL,
    approver_id       BIGINT         DEFAULT NULL,
    approve_remark    VARCHAR(500)   DEFAULT NULL,
    approved_at       DATETIME       DEFAULT NULL,
    effected_at       DATETIME       DEFAULT NULL,
    effected_by       BIGINT         DEFAULT NULL,
    created_at        DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by        BIGINT         DEFAULT NULL,
    updated_at        DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by        BIGINT         DEFAULT NULL,
    deleted           TINYINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_employee (employee_id),
    KEY idx_type_status (change_type, status),
    KEY idx_applicant (applicant_id)
) ENGINE=InnoDB COMMENT='人事异动单';

-- ------------------------------------------------------------
-- 7.2 站内消息
-- ------------------------------------------------------------

CREATE TABLE sys_user_setting (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    user_id               BIGINT       NOT NULL COMMENT 'sys_user.id',
    notify_account        TINYINT      NOT NULL DEFAULT 1 COMMENT '账户类消息提醒',
    notify_system         TINYINT      NOT NULL DEFAULT 1 COMMENT '系统消息提醒',
    notify_todo           TINYINT      NOT NULL DEFAULT 1 COMMENT '待办任务消息提醒',
    phone_secured         TINYINT      NOT NULL DEFAULT 0 COMMENT '启用密保手机',
    email_secured         TINYINT      NOT NULL DEFAULT 0 COMMENT '启用备用邮箱',
    security_question     VARCHAR(128) DEFAULT NULL COMMENT '密保问题',
    security_answer_hash  VARCHAR(128) DEFAULT NULL COMMENT '密保答案',
    mfa_enabled           TINYINT      NOT NULL DEFAULT 0 COMMENT '是否启用 MFA',
    mfa_secret            VARCHAR(64)  DEFAULT NULL COMMENT 'TOTP 密钥',
    created_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by            BIGINT       DEFAULT NULL,
    updated_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by            BIGINT       DEFAULT NULL,
    deleted               TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_id (user_id)
) ENGINE=InnoDB COMMENT='用户安全与消息偏好';

CREATE TABLE sys_notification (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id      BIGINT        NOT NULL COMMENT '接收人 sys_user.id',
    title        VARCHAR(128)  NOT NULL COMMENT '标题',
    content      VARCHAR(500)  DEFAULT NULL COMMENT '内容摘要',
    biz_type     VARCHAR(32)   NOT NULL COMMENT '业务类型：TASK_ASSIGN/TASK_URGE/TASK_REJECT',
    biz_id       BIGINT        DEFAULT NULL COMMENT '业务ID（任务ID）',
    link         VARCHAR(255)  DEFAULT '/hr/task' COMMENT '前端跳转路径',
    is_read      TINYINT       NOT NULL DEFAULT 0 COMMENT '0-未读 1-已读',
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by   BIGINT        DEFAULT NULL,
    updated_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by   BIGINT        DEFAULT NULL,
    deleted      TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_user_read_time (user_id, is_read, created_at)
) ENGINE=InnoDB COMMENT='站内消息表';

-- 员工人脸特征（与 EmployeeFace extends BaseEntity 一致）
CREATE TABLE hr_employee_face (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    employee_id   BIGINT       NOT NULL COMMENT '员工ID',
    descriptor    JSON         NOT NULL COMMENT '128维特征向量',
    model_version VARCHAR(32)  NOT NULL DEFAULT 'face-api-v1',
    sample_count  INT          NOT NULL DEFAULT 1,
    enrolled_by   BIGINT       DEFAULT NULL COMMENT '录入操作人 userId',
    enrolled_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '0-禁用 1-启用',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT       DEFAULT NULL,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT       DEFAULT NULL,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_employee_id (employee_id)
) ENGINE=InnoDB COMMENT='员工人脸特征表';

-- ------------------------------------------------------------
-- 8. 初始化数据
-- ------------------------------------------------------------

-- 默认角色
INSERT INTO sys_role (id, role_name, role_code, description) VALUES
(1, '超级管理员', 'SUPER_ADMIN', '拥有全部权限'),
(2, 'HR管理员',   'HR_ADMIN',    '人事管理权限'),
(3, '部门经理',   'DEPT_MANAGER','部门管理权限'),
(4, '普通员工',   'EMPLOYEE',    '基础自助权限');

-- 默认假期类型
INSERT INTO hr_leave_type (id, type_name, type_code, max_days) VALUES
(1, '年假',   'ANNUAL',    10),
(2, '病假',   'SICK',      NULL),
(3, '事假',   'PERSONAL',  NULL),
(4, '婚假',   'MARRIAGE',  3),
(5, '产假',   'MATERNITY', 128);

-- 组织架构（parent_id：0=根，其余挂总公司 id=1）
INSERT INTO sys_department (id, parent_id, dept_name, dept_code, sort_order) VALUES
(1, 0, '总公司',     'ROOT', 0),
(2, 1, '技术部',     'TECH', 1),
(3, 1, '人力资源部', 'HR',   2),
(4, 1, '财务部',     'FIN',  3),
(5, 1, '产品部',     'PROD', 4),
(6, 1, '市场部',     'MKT',  5);

-- 岗位
INSERT INTO sys_position (id, position_name, position_code, dept_id, level) VALUES
(1,  'HR主管',         'HR_MGR',   3, 3),
(2,  '技术经理',       'TECH_MGR', 2, 3),
(3,  '高级开发工程师', 'DEV',      2, 1),
(4,  '初级开发工程师', 'DEV_JR',   2, 1),
(5,  '财务主管',       'FIN_MGR',  4, 3),
(6,  '会计',           'ACCNT',    4, 1),
(7,  '产品经理',       'PM',       5, 3),
(8,  '产品助理',       'PM_ASST',  5, 1),
(9,  '市场经理',       'MKT_MGR',  6, 3),
(10, 'HR专员',         'HR_SPEC',  3, 1),
(11, '测试工程师',     'QA',       2, 1);

-- 岗位底薪字典
INSERT INTO hr_salary_base_dict (position_id, base_salary, status, remark) VALUES
(1,  12000.00, 1, 'HR主管标准底薪'),
(2,  18000.00, 1, '技术经理标准底薪'),
(3,  14000.00, 1, '高级开发工程师'),
(4,   9000.00, 1, '初级开发工程师'),
(5,  15000.00, 1, '财务主管'),
(6,   8500.00, 1, '会计'),
(7,  16000.00, 1, '产品经理'),
(8,   8000.00, 1, '产品助理'),
(9,  15000.00, 1, '市场经理'),
(10,  7500.00, 1, 'HR专员'),
(11, 10000.00, 1, '测试工程师');

-- ========== 页面字典（菜单） ==========
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status) VALUES
(1, 0, '工作台',     'menu.workspace',      1, '/dashboard',           0, 1),
(2, 0, '组织人事',   'menu.org',            1, '/org',                 1, 1),
(3, 0, '考勤假期',   'menu.attendance',     1, '/attendance-module',   2, 1),
(4, 0, '项目协作',   'menu.collaboration',  1, '/collaboration',       3, 1),
(5, 0, '薪酬绩效',   'menu.comp',           1, '/comp-perf',           4, 1),
(6, 0, '数据分析',   'menu.analytics',      1, '/data-analytics',      5, 1),
(7, 0, '字典管理',   'menu.dict',           1, '/dict',                8, 1),
(8, 0, '系统审计',   'menu.audit',          1, '/system-audit',        9, 1),

(10, 1, '工作台首页', 'page:/workspace',           1, '/workspace',           1, 1),

(20, 2, '部门管理',   'page:/hr/department',       1, '/hr/department',       1, 1),
(21, 2, '岗位管理',   'page:/hr/position',         1, '/hr/position',         2, 1),
(22, 2, '员工管理',   'page:/hr/employee',         1, '/hr/employee',         3, 1),
(23, 2, '入转调离',   'page:/hr/personnel',        1, '/hr/personnel',        4, 1),
(24, 2, '文档管理',   'page:/hr/document',         1, '/hr/document',         5, 1),

(30, 3, '考勤管理',   'page:/hr/attendance',       1, '/hr/attendance',       1, 1),
(31, 3, '请假管理',   'page:/hr/leave',            1, '/hr/leave',            2, 1),

(40, 4, '项目管理',   'page:/hr/project',          1, '/hr/project',          1, 1),
(41, 4, '任务管理',   'page:/hr/task',             1, '/hr/task',             2, 1),

(50, 5, '薪资管理',   'page:/hr/salary',           1, '/hr/salary',           1, 1),
(51, 5, '绩效考核',   'page:/hr/performance',      1, '/hr/performance',      2, 1),

(60, 6, '统计看板',   'page:/hr/stats',            1, '/hr/stats',            1, 1),

(70, 7, '薪资字典',       'page:/dict/salary',          1, '/dict/salary',          1, 1),
(71, 7, '用户权限字典',   'page:/dict/role-permission', 1, '/dict/role-permission', 2, 1),
(72, 7, '页面字典',       'page:/dict/page-permission', 1, '/dict/page-permission', 3, 1),

(80, 8, '操作日志',   'page:/hr/operation-log',    1, '/hr/operation-log',    1, 1);

-- ========== 用户权限字典（能力） ==========
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status) VALUES
(100, 0, '员工能力',     'feat.group.employee',   2, NULL, 1, 1),
(101, 100, '本人考勤',   'feat.attendance.self',  2, NULL, 1, 1),
(102, 100, '请假申请',   'feat.leave.apply',      2, NULL, 2, 1),
(103, 100, '任务执行',   'feat.task.execute',     2, NULL, 3, 1),
(104, 100, '本人文档',   'feat.document.self',    2, NULL, 4, 1),
(105, 100, '查看绩效',   'feat.performance.view', 2, NULL, 5, 1),
(106, 100, '异动申请',   'feat.personnel.apply',  2, NULL, 6, 1),
(107, 100, '参与项目',   'feat.project.join',     2, NULL, 7, 1),

(200, 0, '经理能力',     'feat.group.manager',      2, NULL, 2, 1),
(201, 200, '员工管理',   'feat.employee.manage',    2, NULL, 1, 1),
(202, 200, '请假审批',   'feat.leave.approve',      2, NULL, 2, 1),
(203, 200, '任务下发',   'feat.task.create',        2, NULL, 3, 1),
(204, 200, '项目管理',   'feat.project.manage',     2, NULL, 4, 1),
(205, 200, '绩效评分',   'feat.performance.score',  2, NULL, 5, 1),
(206, 200, '异动审批',   'feat.personnel.approve',  2, NULL, 6, 1),

(300, 0, 'HR能力',       'feat.group.hr',           2, NULL, 3, 1),
(301, 300, '组织维护',   'feat.org.manage',         2, NULL, 1, 1),
(302, 300, '薪资管理',   'feat.salary.manage',      2, NULL, 2, 1),
(303, 300, '统计看板',   'feat.stats.view',         2, NULL, 3, 1),
(304, 300, '操作审计',   'feat.audit.view',         2, NULL, 4, 1),
(305, 300, '异动生效',   'feat.personnel.effect',   2, NULL, 5, 1),

(400, 0, '超管能力',     'feat.group.admin',        2, NULL, 4, 1),
(401, 400, '字典管理',   'feat.dict.manage',        2, NULL, 1, 1),
(402, 400, '权限配置',   'feat.role.manage',        2, NULL, 2, 1);

-- ========== 默认勾选：页面（各角色互不重复插入） ==========
-- 员工
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 4, id FROM sys_permission WHERE id IN (1,10, 2,23,24, 3,30,31, 4,40,41, 5,51);

-- 经理
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 3, id FROM sys_permission WHERE id IN (1,10, 2,22,23,24, 3,30,31, 4,40,41, 5,51);

-- HR
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 2, id FROM sys_permission WHERE id IN (1,10, 2,20,21,22,23,24, 3,30,31, 4,40,41, 5,50,51, 6,60, 8,80);

-- 超管：全部页面
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 1, id FROM sys_permission WHERE perm_type = 1;

-- ========== 默认勾选：能力 ==========
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 4, id FROM sys_permission WHERE id BETWEEN 100 AND 107;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 3, id FROM sys_permission WHERE id BETWEEN 100 AND 107 OR id BETWEEN 200 AND 206;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 2, id FROM sys_permission WHERE id BETWEEN 100 AND 107 OR id BETWEEN 200 AND 206 OR id BETWEEN 300 AND 305;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 1, id FROM sys_permission WHERE perm_type = 2;
