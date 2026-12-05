---
title: 登录并安全退出
type: feature
created: 2026-12-05
status: draft
route: dispatch
story_key: 1-2-登录并安全退出登录
review_loop_iteration: 0
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

交付网页登录、身份恢复和安全退出；沿用epics.md的AC-1.2-01至08。

## Boundaries & Constraints

**Always:** 固定依赖、K盘、真实MySQL、BCrypt、Session/CSRF、统一JSON/no-store。身份取会话，响应日志无秘密，注册回归通过。

**Never:** 注册自动登录、记住我、localStorage认证、GET退出、活动功能、额外权限、清库/改V1；无新业务表。

## I/O & Edge-Case Matrix

| 场景 | 输入/状态 | 结果 | 失败 |
|---|---|---|---|
| 登录 | 表单username/password、正确原密码、有效CSRF | 200 User，轮换Session，后续me仍识别本人 | JSON |
| 凭据 | 不存在用户名或错误密码 | 同一401 INVALID_CREDENTIALS，不建立认证 | 不区分命中字段 |
| 格式 | 用户名沿用trim/小写规则；密码缺失、全白或UTF-8超72字节 | 400字段错误，密码不裁剪 | 普通非空短错误密码为401，不套注册8码点下限 |
| CSRF | 登录/退出缺失、伪造或新会话配旧令牌 | 403且不执行；成功后重新取令牌可继续 | 保留保护 |
| 退出 | 已登录且有效CSRF | 200 authenticated:false，旧Cookie的me为401、受保护写不执行 | 有效匿名CSRF另证身份拒绝401 |
| 恢复 | 刷新、过期或正常重启 | me为200本人或401并清理显示；原账号可重新登录 | 无HTML/302，无缓存授权 |

</frozen-after-approval>

## Code Map

- `_bmad-output/planning-artifacts/epics.md`：1.2完整8组AC；`docs/api-contract.md`：精确端点和响应。
- `backend/src/main/java/io/github/rayalways/campuseventsignup/`为下列Java任务的根目录：复用identity.User、web.Responses/ApiFailure。
- `SecurityConfiguration.noLoginYet`及登录/退出当前关闭；`UserRepository`仅create，注册失败夹具用lambda装饰，新增查询须兼容它。
- `frontend/src/api/auth.js`已有10秒有界请求，SubmissionError为注册专用；`PageController`仅回退根页及register。
- `scripts/app.ps1`：clean构建、独立库及正常启停；保留误用/旧产物回归。

## Tasks & Acceptance

**Execution:**
- [ ] Java根`identity/AccountLookup.java`、`infrastructure/JdbcUserRepository.java`：新增认证读取，复用输入边界及注册夹具。
- [ ] Java根`web/SecurityConfiguration.java`、`web/AuthController.java`：接通login/me/logout、跨请求认证保存、Session轮换及CSRF更新；精确保护me和测试写路径，保留未知API404及匿名认证探针。
- [ ] `backend/src/main/resources/application.yml`：明确可配置的30分钟闲置超时；测试使用可控短时长。
- [ ] `frontend/src/{api/auth.js,composables/useSession.js,views/LoginView.vue,views/RegisterView.vue,App.vue,router/index.js}`、Java根`web/PageController.java`：登录/退出入口、me恢复、401清理、错误与超时反馈；较旧身份响应不能覆盖后续退出。
- [ ] `backend/src/test/java/io/github/rayalways/campuseventsignup/SessionIntegrationTests.java`、`frontend/src/`内测试：真实注册登录会话链覆盖矩阵；测试专属受保护写处理器、旧Cookie/令牌、过期/重启、日志与数据不变，无模拟认证替代。
- [ ] `scripts/verify-session.mjs`、`scripts/app.ps1`：纳入浏览器登录/刷新/退出及正常重启再登录验证，保留原注册/安全脚本检查，确认测试处理器不入交付JAR。
- [ ] `README.md`、`docs/verification/story-1-2.md`、`docs/api-contract.md`及冲刺/上下文：保存实测、失败及评审证据，再提交推送；不自动合并。

**Acceptance Criteria:**
- Given干净K盘源码及真实MySQL，When构建并操作页面，Then8组原AC及注册回归通过。
- Given保存了旧凭据，When退出、短时过期或正常重启后重放，Then身份拒绝、受保护处理器不执行，原账号/编码不变且可重新登录。
- Given完成验证，When检查JAR与证据，Then无测试处理器/秘密或新业务表，独立评审通过。

## Implementation Notes

## Spec Change Log

## Review Triage Log

## Design Notes

无意图缺口、迁移或部署；新增跨层认证，采用dispatch。30m为已核实Boot默认值。自定义认证须保存上下文并执行会话策略，退出调用框架清理链。

## Verification

以下待执行：
- `./scripts/app.ps1 -Action Build`：干净构建及同源交付。
- `./scripts/app.ps1 -Action Test`：真实MySQL会话链、矩阵及注册回归。
- `./scripts/app.ps1 -Action Verify -Port 8081`：Edge、正常重启再登录、安全拒绝及干净源码复现，证据脱敏。
