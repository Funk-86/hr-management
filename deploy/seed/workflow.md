# 组织架构、审批中心与通知

[工作台待办](preview/workbench.png) · [部门树](preview/organization.png) · [经理审批](preview/approval-manager.png) · [员工查看生效结果](preview/approval-result.png) · [经理请假](preview/leave-result.png) · [桌面邮件](preview/approval-email.png) · [手机邮件](preview/approval-email-mobile.png)

工作台顶部的“待办”合计本人待办的项目任务和当前可处理的审批。进入“我的待办”可以切换两类事项，点击“查看申请”可直接打开审批详情。仅有查看权限的记录不会计入待办。

## 在本机体验演示数据

新建演示库需要 MySQL 8、项目使用的 JDK 和 Maven。进入后端仓库根目录，在 PowerShell 里运行下方命令。脚本会分别提示输入本地 MySQL 密码和至少 12 位的演示账号密码。

```powershell
.\deploy\seed\Initialize-HrDemo.ps1 -Database hr_demo1 -Port 3306 -User root
```

脚本仅连接本机，库名必须是 `hr_demo` 或 `hr_demo` 加数字。账号需要有建库权限，或者可以先创建同名空库。发现已有表时会在运行 Flyway 前退出。若要重新演示，请另选一个空库。手工 SQL 入口 `src/main/resources/db/seed-test-data.sql` 现在只显示指引。常规启动或升级不会自动导入演示数据。

在同一个用于启动后端的 PowerShell 窗口设置连接。以下示例使用本机 3306 端口和 `hr_demo1`。启动后端后，按项目说明启动前端。关闭这个窗口即可结束该窗口的环境变量设置。演示账号只供本地使用，不要在公网开放演示库。

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://127.0.0.1:3306/hr_demo1?serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
$env:SPRING_DATASOURCE_USERNAME = 'root'
$env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:HR_WORKFLOW_MAIL_ENABLED = 'false'
mvn spring-boot:run
```

也可以在其他系统设置 `HR_DEMO_URL`、`HR_DEMO_USER`、`HR_DEMO_DB_PASSWORD`、`HR_DEMO_PASSWORD` 后单独运行 `mvn -Dtest=OrganizationDemoTest test`。连接地址须使用 `jdbc:mysql://127.0.0.1:端口/hr_demo数字` 或 `localhost`，可带 JDBC 参数。测试报告中应有 1 项执行成功。生成完成后清除这些环境变量，以免之后运行测试时再次尝试初始化。

演示库含 29 个部门、78 个岗位、261 名员工、20 个项目、320 条任务、224 张审批单和 261 条上月工资。技术部下设开发部、测试部、运维部和数据部。模拟时间按生成日期计算，跨月后报表会相应变化。演示邮箱均使用 `.invalid` 后缀，历史提醒已跳过。登录时选取与账号匹配的角色，所有演示账号使用生成时指定的演示密码。

| 账号 | 登录角色 | 适合验证的场景 |
| --- | --- | --- |
| `developer`、`tester` | EMPLOYEE | 自助申请和查看个人进度 |
| `devlead`、`testlead` | DEPT_MANAGER | 分别处理开发部、测试部的初审 |
| `tech`、`chief` | DEPT_MANAGER | 技术总监、公司总经理逐级审批 |
| `payroll`、`comp2` | HR_COMP | 调薪终审和生效 |
| `relations`、`er2` | HR_ER | 假勤、调岗、离职与退休 |
| `shared`、`ssc2` | HR_SSC | 入职完善、合同续签和组织维护 |
| `hr` | HR_ADMIN | 人事管理和人事终审 |
| `admin` | SUPER_ADMIN | 管理员代办，未绑定员工，不发起个人申请 |

## 审批规则

1. 员工的直属上级取自所属部门的负责人。先建部门、建立该部门岗位、录入员工并绑定启用的管理账号，再从“部门管理”选择负责人。负责人须在本部门在职或试用，账号具有部门经理、人事或超级管理员角色。员工档案展示自动计算的上级，不再使用历史手填字段。
2. 涉及员工或发起人正好是负责人、负责人缺失、账号停用或部门停用时，继续向上查找。没有有效上级时跳过初审，直接进入对应人事终审并记录原因。不会自动批准。
3. 代申请按涉及员工所在部门分派，实际提交者在“我发起的”中跟进，涉及员工在“抄送给我”中查看。发起人、涉及员工均不能审批本人相关申请，初审人不能再次终审。一个职能有多人时按角色共享待办，一人处理后其他人不再能处理。驳回必须填写原因，审批意见最多 255 字。
4. 普通员工仅为本人提交。部门经理可在管理范围内代提，人事专员可代提本职能的申请。待审批的人事单、续签单和退休单由发起人撤回，另保留超级管理员撤销权限。已通过待生效的单据由对应职能办理，不能为自己手动生效。请假和考勤由申请人本人撤回。
5. 人事可以在“全部审批”及权限范围内的业务页查看记录。无关人员没有审批、生效或撤销按钮，不能通过批量勾选或直接调用接口处理。调薪金额、原因及审批意见限制在本人、经办人员和有薪酬权限的角色内。
6. 负责人变更、调岗或离退时会重新分派未完成的初审，交接记录可在时间线查看。初审已完成的单据不回退。后台每 5 分钟复核一次。若直接在系统外调整了账号，组织管理员也可以在部门管理中使用“同步审批负责人”。

| 业务 | 首个处理人 | 人事终审 |
| --- | --- | --- |
| 调薪 | 直属上级 | 薪酬专员 HR_COMP |
| 入职完善、合同续签 | 直属上级 | 共享服务 HR_SSC |
| 请假、加班、补卡、外勤、调岗、离职、退休 | 直属上级 | 员工关系 HR_ER |

HR_ADMIN 可办理人事终审，SUPER_ADMIN 保留跨节点代办权限。两者都受回避规则约束。人事终审优先通知对应专员，找不到可用专员时依次通知人事管理员、超级管理员。若没有任何符合条件的人，流程保持待处理，请补齐相应角色账号。人事异动、续签、退休到期后每天 00:30 自动生效，失败的记录会单独回滚并标出原因，修正问题后可手动重试或等待下一次定时任务。需要提前执行时，具备对应权限的人员可以选择“立即生效”。

## 邮件和站内消息

在后端环境或 `deploy/.env` 配置发件邮箱和前端链接。生产构建默认采用 hash 路由，`HR_WEB_URL` 应保留末尾的 `/#`。若改为普通路由，填写前端根地址。不要填后端 `/api` 地址。

```dotenv
MAIL_HOST=smtp.example.com
MAIL_PORT=465
MAIL_USERNAME=hr@example.com
MAIL_PASSWORD=请替换为实际授权码
MAIL_SSL_ENABLED=true
MAIL_STARTTLS_ENABLED=false
HR_WEB_URL="https://hr.example.com/#"
HR_WORKFLOW_MAIL_ENABLED=true
HR_WORKFLOW_REMINDER_HOURS=24
```

- 587 端口按服务商要求关闭 SSL、开启 STARTTLS。未配置前端地址时生产邮件省略跳转按钮。开发环境默认指向 `https://localhost:5666`。
- 站内待办和消息在业务事务中保存，邮件队列提交后异步处理。邮件带内嵌网站 Logo 和纯文本版本。审批邮件中不包含具体调薪金额或申请理由，登录后按权限查看。请核实员工档案中的邮箱及账号的待办提醒偏好。
- 无邮箱、演示邮箱、账号停用或关闭待办提醒时跳过相应投递。关闭待办提醒不影响审批中心的任务。关闭 `HR_WORKFLOW_MAIL_ENABLED` 会暂停审批邮件队列，恢复后仍有效的待投递记录会继续处理。验证码、合同到期邮件不依赖该队列。
- 默认每 10 秒检查邮件队列，发送失败后分别间隔 1、5、30 分钟重试，第四次失败标记为 `FAILED`。审批完成、撤销或转交后不再投递失效的待办提醒。超时提醒每 15 分钟检查一次，默认同一分派超过 24 小时后只提醒一次，设置 `HR_WORKFLOW_REMINDER_HOURS=0` 可关闭。
- 终审通过、驳回、撤销和生效均有结果通知。若当天终审并立即生效，会有两条独立状态记录。代提交时发起人和涉及员工均能跟进。

## 从已有数据库升级

按[迁移说明](README.md)先备份，再在副本测试。前后端需要同步发布。Flyway V45 在现有工作流上标识实际发起人、涉及员工、当前节点及生效状态，并建立交接表和邮件队列。缺少历史发起人信息的记录无法可靠还原提交账号。系统保留原业务数据，不把旧部门自动重排为演示组织，也不向旧待办集中补发邮件。上线前先核对组织树中显示“不可用”或“未设置”的负责人，并检查员工岗位归属。

以下只读查询用于检查业务数据和投递结果。

```sql
SELECT e.emp_no, e.name, e.dept_id, p.position_name, p.dept_id AS position_dept
FROM hr_employee e LEFT JOIN sys_position p ON p.id=e.position_id AND p.deleted=0
WHERE e.deleted=0 AND (p.id IS NULL OR NOT (p.dept_id <=> e.dept_id));

SELECT biz_type, biz_id, COUNT(activated_at) AS active_nodes
FROM wf_task WHERE status=0
GROUP BY biz_type, biz_id HAVING active_nodes<>1;

SELECT event_code, mail_state, COUNT(*) AS total
FROM wf_delivery GROUP BY event_code, mail_state
ORDER BY event_code, mail_state;
```

## 验收路径

使用不同浏览器会话登录 `developer`、`devlead`、`payroll`、`shared`。员工在“入转调离”提交一张调薪单，确认首审人为开发部经理。共享服务账号只看到脱敏的记录和详情。经理从消息进入并通过，薪酬专员收到终审待办。终审后员工可从“我发起的”查看两次审批意见和生效结果。再由开发部经理发起自己的请假申请，应由技术总监初审、员工关系专员终审。
