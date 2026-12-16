# 智汇人事管理系统

基于 **Spring Boot 4 + MyBatis-Plus + JWT** 后端与 **Vue Vben Admin（Ant Design Vue）** 前端的企业人事系统。覆盖组织人事、假勤薪酬、项目任务、审批工作流，以及 **招聘闭环 + DeepSeek AI 模拟面试（LiveKit WebRTC）**。

## 技术栈

| 层级 | 技术 |
|------|------|
| 后端 | Java 17、Spring Boot 4.1、Spring Security、JWT、MyBatis-Plus 3.5、Flyway |
| 前端 | Vue 3、Vite、Pinia、Ant Design Vue（Vben Admin）、LiveKit JS Client |
| 数据库 | MySQL 8.0+ |
| AI | DeepSeek Chat Completions（助手对话 + 面试流式 SSE，共用 DEEPSEEK_KEY） |
| 音视频 | LiveKit Server（本机 Docker / Cloud）；浏览器 TTS 数字人播报 |

## 仓库结构

```
E:\java\hr-management\              # 后端（本仓库）
├── src/main/java/.../module/
│   ├── recruit/                    # 招聘岗位 / 申请 / 邀请 / 求职者注册
│   ├── interview/                  # AI 模拟面试 / LiveKit / DeepSeek / 录制 / 反作弊
│   └── ...                         # 组织、员工、考勤、薪资、任务等原有模块
├── src/main/resources/
│   ├── application.yml             # 公共配置（含 deepseek / livekit / recruit）
│   ├── application-dev.yml         # 本地开发（含 LiveKit 开发密钥示例）
│   └── db/                         # Flyway 初始化、增量升级与历史校验
└── deploy/                         # Docker / Nginx / 升级包

D:\vue\vue-vben-admin-main\         # 前端（独立目录）
└── apps/web-antd/                  # HR 前端
    ├── src/views/hr/recruit/       # 招聘工作台 / 我的求职
    ├── src/views/hr/interview-room/# AI 面试间
    └── src/api/hr/recruit.ts | interview.ts
```

## 功能概览

### 人事主线

- **工作台**：考勤月历、待办、任务逾期、快捷入口（按角色）
- **组织 / 员工**：部门树、岗位、花名册、入职建档、试用期提醒
- **假勤**：打卡（含人脸）、请假审批、节假日与考勤组
- **协作**：项目、任务、任务大厅
- **薪酬绩效**：月薪、个人薪资条、绩效考核
- **入转调离 / 合同 / 文档 / 退休**：人事流程与台账
- **审批中心** 统一待办、已审、我发起的、抄送和人事只读查询，支持直属上级交接及邮件提醒。参见[组织、审批与演示库使用说明](deploy/seed/workflow.md)。
- **字典与权限**：角色能力码、页面菜单（超管）
- **通知 / 操作日志 / AI 助手（DeepSeek）**

### 招聘 + AI 模拟面试（V30）

| 角色 | 能力 |
|------|------|
| `INTERVIEWER` | 岗位与申请管理、邀请链接、开启模拟面试、按 AI 分筛选、回看录像与反作弊 |
| `CANDIDATE` | 公开注册 / 邀请投递、参加面试、查看本人报告摘要 |
| `HR_SSC` / `HR_ER` / `SUPER_ADMIN` 等 | 可代管招聘与查看总览 |

流程要点：

1. 面试官发布岗位 → 生成邀请链接（可选）  
2. 求职者注册或登录后投递简历（文本 / 附件）  
3. 面试官开启模拟面试 → 候选人进入面试间（**须开启摄像头**）  
4. DeepSeek 流式开场 / 追问 → 浏览器 TTS 播报数字人文本  
5. LiveKit 推流（已配置时）；结束生成结构化评分报告  
6. 客户端录像上传落库；切屏 / 失焦 / 关摄像头上报 proctor，供面试官参考（不自动一票否决）

相关文档与控制台：

- LiveKit 文档：https://docs.livekit.io  
- LiveKit Cloud：https://cloud.livekit.io  
- 本机运行：https://docs.livekit.io/home/self-hosting/local/

## 快速开始

### 1. 数据库

在 MySQL 8 新建一个空库，例如 `hr_management`，使用 `utf8mb4`。首次启动由 Spring Boot 调用 Flyway 建表和写入基础字典。不要先导入历史 `db/schema.sql`，也不要手工运行 `db/history` 中的脚本。

需要首个管理员时，在首次启动前通过环境变量 `HR_BOOTSTRAP_ADMIN_PASSWORD` 指定密码。Docker 部署可在本机 `deploy/.env` 中设置。新安装且用户表为空时才会创建 `admin`，已有用户不会被覆盖。登录时选择超级管理员，初始化后移除该变量。未设置时不会创建默认账号。

已有数据库升级前请阅读[迁移与旧库说明](deploy/seed/README.md)。先备份业务表和 `flyway_schema_history`，并在副本验证。非空库缺少迁移记录时，程序会停止自动升级。

### 2. 后端

修改 `application-dev.yml` 中的数据源账号密码（默认 `root` / `123456`）。

```bash
cd E:\java\hr-management
mvn spring-boot:run
```

或在 IDEA 中运行 `HrManagementApplication`（改代码后请 **Rebuild 再重启**，避免跑旧 `target/classes`）。

- API：`http://localhost:8080/api`
- Swagger（dev）：`http://localhost:8080/api/swagger-ui.html`

### 3. 前端

需 [pnpm](https://pnpm.io/)。

```bash
cd D:\vue\vue-vben-admin-main
pnpm install
pnpm -F @vben/web-antd add livekit-client   # 若尚未安装
pnpm dev:antd
```

- 开发地址：一般为 `https://localhost:5666`（启用 basic-ssl，便于摄像头）
- 代理：`/api` → `http://127.0.0.1:8080`

### 4. 账号和核算

登录角色须与账号匹配。通过管理页面维护员工和面试官，求职者可从登录页注册。新库不会生成演示花名册、测试账号或历史工资。

批量核算选择在目标月份内至少有一天在职的人员，入职日、离职日和退休日均计入。离职或退休缺少结束日期时，请先核对员工档案。日期规则只决定是否纳入核算，未新增按日折算公式。待审批的工资不可发放或删除。历史已发放但仍待审的申请可由经理驳回关闭。

## 招聘 / AI 面试联调配置

### DeepSeek（必配才能问答与评分）

```powershell
$env:DEEPSEEK_KEY = "sk-xxxxxxxx"
# 可选
$env:DEEPSEEK_BASE_URL = "https://api.deepseek.com"
$env:DEEPSEEK_MODEL = "deepseek-chat"
```

或写入本地覆盖文件 `application-local.yml`（已 gitignore）。

### LiveKit（可选；不配则本地摄像头预览 + TTS，无房间联通）

**本机 Docker（推荐开发）：**

```powershell
# 先启动 Docker Desktop
docker run -d --name livekit-dev `
  -p 7880:7880 -p 7881:7881 -p 7882:7882/udp `
  livekit/livekit-server --dev --bind 0.0.0.0 --node-ip 127.0.0.1
```

开发密钥：`devkey` / `secret`。`application-dev.yml` 已示例：

```yaml
livekit:
  url: ws://127.0.0.1:7880
  api-key: devkey
  api-secret: secret
```

**LiveKit Cloud：** 在控制台创建项目，将 `wss://...`、API Key、Secret 设为环境变量 `LIVEKIT_URL` / `LIVEKIT_API_KEY` / `LIVEKIT_API_SECRET`。

录像默认目录：`./data/interview-recordings`（可用 `LIVEKIT_RECORDING_DIR` 覆盖）。简历附件：`./data/recruit-resumes`。

### 建议验收路径

1. 面试官发布岗位、邀请候选人，在招聘工作台对申请开启模拟面试。
2. 候选人从「我的求职」进入面试间，允许摄像头和麦克风后开始面试。
3. 录像按字节偏移分片上传。候选人结束时，页面先确认录像完整，再请求生成报告。报告失败可单独重试。
4. 网络中断后可在本页重试，或使用同一浏览器、同一账号从「我的求职」恢复上传。浏览器用 IndexedDB 保存未确认的片段和进度，确认后清除。浏览器禁止缓存、空间不足或强制关闭时，未落盘的最后一段可能无法恢复。
5. 每个请求最多 4 MiB，每段录像最多 2 GiB。面试官先结束时，候选人可在结束后 24 小时内续传已开始的录像。浏览器在读取缓存时清除超过 24 小时的草稿，服务端每日清理两天未更新的临时分片。

## Docker 一键启动（MySQL + 后端 + Nginx）

适合演示整站。招聘/AI 面试需在 `deploy/.env` 配置 `DEEPSEEK_KEY`；LiveKit 默认走本机 Docker（`wss://公网IP:7880`，安全组放行 7880/7881/TCP 与 7882/UDP）。

```powershell
cd E:\java\hr-management\deploy
copy .env.example .env
# 编辑 .env：填 JWT、CORS、DEEPSEEK_KEY；LiveKit 本机默认已写好
.\start.ps1
```

录像与简历目录挂载：`deploy/data/interview-recordings`、`deploy/data/recruit-resumes`。

访问 `http://localhost`（生产为 HTTPS）。说明见 `deploy/` 目录。

## 生产部署摘要

```bash
mvn clean package
# target/hrmanagement-0.0.1-SNAPSHOT.jar
```

关键环境变量：`SPRING_PROFILES_ACTIVE=prod`、数据源、`JWT_SECRET`（≥32 字符）、`APP_CORS_ORIGIN`；招聘场景另加 `DEEPSEEK_KEY`、`LIVEKIT_*`。

前端：

```bash
cd vue-vben-admin-main
pnpm build:antd
# 产物 apps/web-antd/dist ，Nginx 同域反代 /api
```

升级包脚本：`deploy/upgrade/`（见该目录 README）。

## 开发约定

- API 前缀：`/api`；认证头：`Authorization: Bearer <token>`
- 统一响应：`{ "code": 200, "data": ..., "message": "..." }`
- 招聘：`/recruit/*`；面试：`/interviews/*`；求职者注册：`POST /auth/candidate/register`（匿名）
- 面试开场 SSE：`GET /interviews/{id}/opening`；作答 SSE：`POST /interviews/{id}/messages`

## 常见问题

**登录提示不具备所选角色？**  
登录页「登录角色」必须与账号角色一致（求职者选 `CANDIDATE` / 求职者）。

**求职者注册按钮无反应？**  
硬刷新前端；表单项需带校验规则后提交才会触发。

**AI 开面报未配置？**  
设置 `DEEPSEEK_KEY` 并重启后端。

**LiveKit 显示已连接但无画面 / ICE 失败？**  
Docker 启动请加 `--node-ip 127.0.0.1`；确认容器在跑：`docker ps -f name=livekit-dev`。

**列表无 AI 分 / 进不了面试间？**  
后端源码改过后务必 Rebuild 重启，确保 `interviewSessionId`、`totalScore` 回填生效。

**Flyway 报表已存在或校验失败？**

先核对连接指向的数据库、备份和迁移历史。不要删除历史表、盲目执行 repair 或手动重跑旧脚本。详见[升级检查](deploy/seed/README.md)。

**生产前端仍打 mock？**  
使用 `pnpm build:antd`，并确认 `.env.production` 中 `VITE_GLOB_API_URL=/api`。

## License

本项目仅供学习与实践使用。
