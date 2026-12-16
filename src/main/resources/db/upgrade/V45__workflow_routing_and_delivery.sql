-- 实际发起人、涉及员工和执行人相互独立。activated_at 为空的待审节点尚未轮到。
ALTER TABLE wf_task
    ADD COLUMN subject_emp_id BIGINT NULL,
    ADD COLUMN applicant_user_id BIGINT NULL,
    ADD COLUMN previous_user_id BIGINT NULL,
    ADD COLUMN previous_emp_id BIGINT NULL,
    ADD COLUMN activated_at DATETIME NULL,
    ADD COLUMN route_version INT NOT NULL DEFAULT 0,
    ADD COLUMN effect_state VARCHAR(16) NULL,
    ADD COLUMN effect_at DATETIME NULL,
    ADD COLUMN effect_note VARCHAR(255) NULL,
    ADD INDEX idx_wf_ready (status, activated_at),
    ADD INDEX idx_wf_subject (subject_emp_id, biz_type, biz_id),
    ADD INDEX idx_wf_initiator (applicant_user_id, created_at);

UPDATE wf_task SET subject_emp_id=applicant_emp_id;
UPDATE wf_task t JOIN hr_leave_request r ON t.biz_type='LEAVE' AND r.id=t.biz_id
SET t.subject_emp_id=r.employee_id, t.applicant_emp_id=r.employee_id;
UPDATE wf_task t JOIN hr_overtime_request r ON t.biz_type='OVERTIME' AND r.id=t.biz_id
SET t.subject_emp_id=r.employee_id, t.applicant_emp_id=r.employee_id;
UPDATE wf_task t JOIN hr_attendance_appeal r ON t.biz_type='MAKEUP' AND r.id=t.biz_id
SET t.subject_emp_id=r.employee_id, t.applicant_emp_id=r.employee_id;
UPDATE wf_task t JOIN hr_field_work_request r ON t.biz_type='FIELD' AND r.id=t.biz_id
SET t.subject_emp_id=r.employee_id, t.applicant_emp_id=r.employee_id;
UPDATE wf_task t JOIN hr_personnel_change c ON t.biz_type='PERSONNEL' AND c.id=t.biz_id
SET t.subject_emp_id=c.employee_id, t.applicant_emp_id=c.applicant_id,
    t.assignee_role=IF(t.node_seq=2 AND t.status=0,
      CASE c.change_type WHEN 2 THEN 'HR_COMP' WHEN 4 THEN 'HR_SSC' ELSE 'HR_ER' END, t.assignee_role),
    t.effect_state=IF(t.node_seq=2 AND t.status=1,
      CASE c.status WHEN 1 THEN 'WAITING' WHEN 4 THEN 'APPLIED' WHEN 3 THEN 'CANCELLED' END, NULL),
    t.effect_at=IF(t.node_seq=2,c.effected_at,NULL);
UPDATE wf_task t JOIN hr_contract_renew r ON t.biz_type='CONTRACT_RENEW' AND r.id=t.biz_id
SET t.subject_emp_id=r.employee_id,
    t.effect_state=IF(t.node_seq=2 AND t.status=1,
      CASE r.status WHEN 1 THEN 'WAITING' WHEN 4 THEN 'APPLIED' WHEN 3 THEN 'CANCELLED' END,NULL);
UPDATE wf_task t JOIN hr_retire_record r ON t.biz_type='RETIRE' AND r.id=t.biz_id
SET t.subject_emp_id=r.employee_id,
    t.effect_state=IF(t.node_seq=2 AND t.status=1,
      CASE r.status WHEN 1 THEN 'WAITING' WHEN 4 THEN 'APPLIED' WHEN 3 THEN 'CANCELLED' END,NULL);
UPDATE wf_task SET assignee_role=CASE WHEN biz_type='CONTRACT_RENEW' THEN 'HR_SSC' ELSE 'HR_ER' END
WHERE status=0 AND node_seq=2 AND biz_type IN ('LEAVE','OVERTIME','MAKEUP','FIELD','RETIRE','CONTRACT_RENEW');
UPDATE wf_task t LEFT JOIN wf_task prev
    ON prev.biz_type=t.biz_type AND prev.biz_id=t.biz_id AND prev.node_seq=1
SET t.activated_at=COALESCE(prev.acted_at,t.created_at),
    t.previous_user_id=IF(t.node_seq=2,prev.action_user_id,NULL),
    t.previous_emp_id=IF(t.node_seq=2,prev.action_emp_id,NULL)
WHERE t.status=0 AND (t.node_seq=1 OR (t.node_seq=2 AND prev.status IN (1,3)));

CREATE TABLE wf_handover (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    old_emp_id BIGINT NULL,
    new_emp_id BIGINT NULL,
    changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_handover_task(task_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 业务事务内写入事件，每个接收人、每次分派只写一次。邮件异步投递，不保存邮箱或审批正文。
CREATE TABLE wf_delivery (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    route_version INT NOT NULL,
    event_code VARCHAR(24) NOT NULL,
    user_id BIGINT NOT NULL,
    title VARCHAR(128) NOT NULL,
    content VARCHAR(500) NOT NULL,
    link VARCHAR(255) NOT NULL,
    mail_state VARCHAR(16) NOT NULL DEFAULT 'QUEUED',
    attempts INT NOT NULL DEFAULT 0,
    next_attempt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_wf_delivery (task_id,route_version,event_code,user_id),
    KEY idx_wf_mail_due (mail_state,next_attempt),
    KEY idx_wf_delivery_user (user_id,task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO sys_role_permission (role_id,permission_id)
SELECT r.id,p.id FROM sys_role r JOIN sys_permission p
  ON p.perm_code IN ('page:/hr/personnel','feat.personnel.approve','feat.personnel.effect')
WHERE r.role_code IN ('HR_SSC','HR_COMP') AND r.deleted=0 AND p.deleted=0
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id=r.id AND rp.permission_id=p.id);
