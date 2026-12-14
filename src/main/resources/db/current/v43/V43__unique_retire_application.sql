-- 一条原子 DDL，保留全部历史记录。有重复时停止升级，交由业务负责人核对。
ALTER TABLE hr_retire_record
  ADD COLUMN pending_employee_id BIGINT
    GENERATED ALWAYS AS (IF(status IN (0, 1), employee_id, NULL)) STORED,
  ADD UNIQUE INDEX uk_retire_pending_employee (pending_employee_id);
