# 新库和旧库迁移

启动应用时，`HrMigrationLocations` 根据当前数据库的成功记录选择脚本。开发、生产和 Docker 使用同一套规则。

- 空库从 `db/current/v16` 开始。初始化包含组织和岗位字典、基础权限与任务表，不包含演示账号、员工或工资。需要初始管理员时设置 `HR_BOOTSTRAP_ADMIN_PASSWORD`，完成后删除该环境变量。
- `db/upgrade` 保存常规升级。V27、V30、V35、V42、V43 在未执行过的库中使用 `db/current` 的版本。V43 只建立唯一约束，冲突时停止，不自动删除退休单或养老金档位。
- `db/history` 保存旧版 SQL 的原始文件，仅在对应版本已有成功 SQL 记录时加入校验路径。V37 至 V41 从全新安装及尚未执行这些版本的升级路径中排除。禁止将父目录直接设置为 Flyway 扫描目录。
- 已有库不会被自动回滚或清洗。若旧脚本已改过数据，需对照备份按业务逐条恢复。历史测试数据和演示账号可能还在，请在正式使用前核对。

## 组织架构与审批

V45 会增加审批路由、交接记录、待生效状态和邮件队列。已有组织数据保留。请在升级副本中先检查负责人、岗位归属和终审角色，前后端同步发布。详见[审批规则、邮件配置和只读检查](workflow.md)。

如需带部门层级、审批记录和工资的演示环境，从仓库根目录运行 `.\deploy\seed\Initialize-HrDemo.ps1 -Database hr_demo1`。脚本只操作独立的本机空库。[演示账号与登录说明](workflow.md#在本机体验演示数据)。

## 升级检查

1. 先备份数据库及迁移历史。使用副本验证，保证后端与前端同步发布。使用 `mvn clean package`，避免旧构建中的 SQL 残留。
2. 核对 `SELECT version, script, success FROM flyway_schema_history ORDER BY installed_rank`。非空库缺少历史、不完整的 V16 之前的迁移或曾有迁移失败时，先比对实际结构与备份。项目不再自动猜测基线版本。不要清空历史表或强行修改校验和。
3. 已有退休表且还未执行 V43 时，运行以下只读查询。若有结果，请由业务人员核实每条申请，保留审批历史，处理完成后再升级。

```sql
SELECT employee_id, COUNT(*) AS open_count
FROM hr_retire_record
WHERE status IN (0, 1)
GROUP BY employee_id
HAVING COUNT(*) > 1;
```

4. 核对员工、用户、职位、申请、工资与审批的记录数和样本，确认旧账号未被重命名。再次启动时应无待执行迁移。

## 隔离测试

`mvn test` 默认执行单元测试。要运行 MySQL 集成用例，在独立的本机 MySQL 8 实例中准备两个空库。测试会向这两个库写入模拟数据，每次需要新的空库。

- `HR_MYSQL_TEST_URL` 形如 `jdbc:mysql://127.0.0.1:3306/hr_fix_test1?serverTimezone=Asia/Shanghai`，用于空库创建、升级和重启验证。
- `HR_PAYROLL_TEST_URL` 形如 `jdbc:mysql://127.0.0.1:3306/hr_payroll_test1?serverTimezone=Asia/Shanghai`，用于薪资、并发和录像接口验证。
- 通过环境变量 `HR_MYSQL_TEST_PASSWORD` 提供临时实例的 root 密码。不得使用业务库。
