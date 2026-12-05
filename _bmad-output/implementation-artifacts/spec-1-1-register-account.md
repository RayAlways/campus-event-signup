---
title: 网页注册账号
type: feature
created: 2026-12-05
status: done
completedOn: 2026-12-05
approvedOn: 2026-12-05
baseline_commit: e2a487a779a8e8243b0f0cc8a5c5d59379c557b8
route: dispatch
story_key: 1-1-通过网页注册账号
review_loop_iteration: 0
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

以官方 Vue、Spring Boot 脚手架交付真实注册闭环。完整验收沿用 epics.md 的 AC-1.1-01 至 08；本卡不替换原文。

## Boundaries & Constraints

**Always:** 固定已选依赖；新增文件、缓存均在 K 盘。真实 MySQL、Flyway、BCrypt、Session/CSRF、统一响应及字符串 ID。只新增用户业务表。

**Never:** 自动登录、活动功能、额外权限、清库、关闭 CSRF、泄露秘密；不把账号并发当名额验收。

## I/O & Edge-Case Matrix

| 场景 | 输入 | 结果 | 失败 |
|---|---|---|---|
| 合法 | 有效令牌及三个字段 | 201、用户入库、不登录 | 统一错误 |
| 边界 | 用户名 trim 后 ASCII 3–32、小写；昵称 trim 后 1–32 码点；密码非全白、至少8码点且UTF-8至多72字节，不裁剪 | 后端校验 | 400及字段错误，不写入 |
| 重复 | 标准化同名，含并发 | 至多一个成功，不覆盖旧值 | 409 USERNAME_TAKEN |
| 令牌 | 缺失或伪造 | 不写入 | 403 CSRF_INVALID |
| 失败 | 数据库故障 | 整体失败，无密码/散列泄露 | 通用错误及requestId |

</frozen-after-approval>

## Code Map

- `_bmad-output/planning-artifacts/epics.md`：Story 1.1 完整8组AC，实施时读取该段。
- `docs/api-contract.md`：账号端点、DTO、错误码；尚无实现。
- `project-context.md`：17条规则；精确依赖见架构 Stack。
- `scripts/dev-env.ps1`、`scripts/mysql.ps1`：复用K盘工具及dev/test凭据环境变量，不输出秘密。
- `_bmad-output/implementation-artifacts/epic-1-context.md`：史诗摘要；正式AC以epics.md为准。
- `docs/sprint-plan.md`：先拉取1.1；实验A候选2.5/2.6不在本故事实施。

## Tasks & Acceptance

**Execution:**
- [x] `backend/pom.xml`、`backend/.mvn/wrapper/maven-wrapper.properties`：采用已取得的Initializr模板，固定Maven3.10.1。
- [x] `backend/src/main/resources/application.yml`、`db/migration/V1__create_users.sql`（同resources目录）：环境配置、唯一标准用户名及密码散列。
- [x] `backend/src/main/java/io/github/rayalways/campuseventsignup/{identity,infrastructure,web}/`：注册服务/JDBC端口实现、两个账号端点、安全过滤链及安全错误。
- [x] `frontend/package.json`、`frontend/package-lock.json`、`frontend/vite.config.js`、`frontend/src/{api,views,router}/`：create-vue固定种子，注册表单/反馈、同源代理及构建；保留可修正字段，防重复提交，刷新不重发。
- [x] `backend/src/test/`、`frontend/src/`内测试：覆盖矩阵、密码验证/日志、Cookie、额外角色字段、API404及真实页面请求。
- [x] `scripts/app.ps1`：构建、真实测试库测试、启停及重启检查；前端资源随Boot交付，SPA不吞API404。
- [x] `README.md`、`docs/verification/story-1-1.md`、`docs/sprint-plan.md`、`sprint-status.yaml`（implementation-artifacts目录）、`project-context.md`：已记录实测结果、真实冲刺开始及状态；评审后提交推送，不合并main。

**Acceptance Criteria:**
- Given K盘干净检出及真实MySQL，When按README构建启动，Then真实网页和注册接口符合全部8组原AC。
- Given注册成功，When正常重启后端及刷新页面，Then账号/密码编码保留、重名仍409且无自动重发。
- Given完成实现，When逐项检查证据与独立评审，Then成功/非法/并发/CSRF/秘密保护均可复现，只有当前用户表，未完成项不标done。

## Implementation Notes

2026-12-05 官方脚手架与注册闭环已实现，仅users业务表。工作副本Build/Test/Verify通过：前端6项、后端真实HTTP/MySQL7项、真实Edge与正常重启保留编码/重名。见 docs/verification/story-1-1.md。此段为2026-12-05 10:40首轮历史记录；10:50独立中文目录干净候选源码复现已通过。当前评审修补后处于review，最终完整重验/评审关闭及提交推送由主代理执行，未标done。

## Spec Change Log

## Review Triage Log

首轮三个独立评审全部返回后逐项判定；同根问题仅在处理时合组，原发现各保留一行。

| ID | 判定、核实证据与处理 |
|---|---|
| B1 | medium；Start-App发现已有进程即返回，未核对明确请求的库类型；与E2同根，patch：不匹配拒绝，报告实际库。 |
| B2 | medium；Maven资源只复制到target/classes，重复打包未clean会保留已删除资源/类；patch：构建前清理生成目录，验证旧资产不入包。 |
| B3 | medium；两次fetch均无超时，悬挂Promise使submitting一直为true；与E1同根，patch：有界等待，区分令牌阶段未提交和注册结果未知。 |
| B4 | low；事务代理进入register即绑定连接，BCrypt在其中占连接，十连接池在并发注册时产生额外等待；patch：编码后仅将创建放入原子事务，保留故障回滚。 |
| B5 | low；JSON对象在字段校验前反序列化，异常大的额外对象会增加内存占用。当前只监听本机、正常三字段有严格长度限制；增加总流量过滤器超出直接修正，日常路径不遇到此缺陷，按low复杂度规则reject。未声称已具备公网抗滥用能力。 |
| B6 | low；405自定义响应未透传受支持方法，实际Allow缺失；patch：补Allow及真实HTTP检查。 |
| B7 | medium；三位用户名只取UUID前3位，固定4096空间且历史数据保留，重复运行可409；patch：为边界选未占用三位名称。 |
| B8 | medium；validUnicode的孤立高/低代理分支未被现有合法Map测试覆盖；patch：增加原始转义JSON，不入库。 |
| B9 | low；表单必填属性和首错焦点缺失，键盘及读屏使用者定位不便；patch：直接补required及错误渲染后焦点，验证。 |
| B10 | low；README/冲刺/上下文当前状态陈旧，按原文档任务直接同步；涉及修改本实施卡的建议按评审规则reject，实施卡状态仅按流程更新，不修改冻结意图。 |
| E1 | medium；与B3同一未设截止的fetch路径，前端submitting仅在finally恢复；patch合并B3，保留本行。 |
| E2 | medium；与B1同一已有进程提前返回路径；patch合并B1，保留本行。 |
| E3 | medium；ready.await断言失败时release不countDown，线程池close可一直等待两个工作线程；patch：finally释放闩锁。 |
| V1 | medium；验证缺口预核实：现有辅助函数始终序列化Map，删除malformed处理器亦不影响现有测试；patch：真实HTTP非法/非对象JSON及内容类型，核对400、字段与不增行。 |
| V2 | medium；验证缺口预核实：Verify拒绝开发实例的保护尚无执行回归，正常空端口验证不会触及；patch：用测试库进程的可还原状态夹具验证拒绝、进程不被停及行数不变。 |

## Design Notes

无产品意图缺口；新增可复用账号接口、构建入口和用户迁移，跨层改动较大，采用dispatch。只对项目dev/test库追加迁移；无部署或生产数据操作。

## Verification

以下为2026-12-05首轮历史结果，包含10:50独立干净候选源码通过；本轮评审修改后的最终完整重验由主代理执行，不能用旧树通过替代：

- `./scripts/app.ps1 -Action Build`：PASS，npm ci/build、Wrapper同源打包。
- `./scripts/app.ps1 -Action Test`：PASS，前端6项/后端真实MySQL7项。
- `./scripts/app.ps1 -Action Verify -Port 8081`：PASS，真实Edge、正常应用重启及编码/重名保留；首轮干净候选源码复现亦已通过，评审后最终重验待主代理执行。

## 2026-12-05 首轮评审修补

B1/B2/B3/B4/B6/B7/B8/B9/B10、E1/E2/E3、V1/V2均已按原判定落地；B5保持原reject理由。针对性结果：前端两文件11项通过，后端RegistrationIntegrationTests八项通过（含原SQL失败回滚）；仅测试库的Start/Verify误用拒绝回归通过。Build/Test均先Maven clean，旧资源/旧类JAR回归另见验证记录。当前review，未提交/推送，最终全量验证由主代理执行。

2026-12-05 11:07 最终关闭记录：14条接受的发现已修补（同根合组处理），B5按low复杂度规则reject、B10涉及本实施卡的建议reject；无defer。最终新中文目录源码完成Build/Test/Verify，前端11项、真实HTTP/MySQL后端9项及安全拒绝、正常重启、Edge全部通过。Test以clean package运行，清理旧类同时保留Verify所需JAR。矩阵5行均有已运行通过测试；冻结块与批准版本一致。实施卡done，按流程将冲刺故事保持review，等待人工确认及合并；本阶段成果遵循用户既有同步GitHub要求。

2026-12-05 合并后续记录：用户指示继续下一步，已通过PR#3合并至main，合并提交 `6ee82529158fdcdc187d78e8d297de312bf109fd`。既有测试源码未变，冲刺Story1.1由review转done；本实施卡冻结意图未改。
