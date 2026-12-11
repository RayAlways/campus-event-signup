# 班级与社团活动报名管理

面向班级与社团的课程项目，包括活动发布、两种报名模式、名单、退出审批、历史和活动变更通知。2026-12-11，Epic 3 累计功能分支经本机独立检查后合入 `main`；Epic 1–3 共 21 条故事均为 `done`，保留原功能提交。前端 197 项、真实 MySQL 后端 202 项及真实 Edge 联动检查通过。见[合并与独立验证记录](docs/verification/epic-3-merge.md)、[最终交接报告](docs/epic-3-final-handoff.md)和[后续 Codex 启动提示词](docs/codex-startup-prompt-after-epic-3.md)。注册成功后可单独登录。

适用对象为班级/社团活动发起者、参与者和匿名浏览者，适用于电脑端小型校园活动的发布、限额报名、审核、退出、名单维护和变更通知。现实组织身份核验、多组织隔离、支付及外部消息渠道不在当前范围；详见[适用对象与范围](_bmad-output/planning-artifacts/product-brief.md)。

仓库：[RayAlways/campus-event-signup](https://github.com/RayAlways/campus-event-signup)。Story1.1已通过[PR #3](https://github.com/RayAlways/campus-event-signup/pull/3)合并main。Story1.2–1.5、2.1及电脑端界面已于2026-12-06通过[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)合并main，保留全部阶段提交；这些故事经实现、评审和验证后标为done。Story2.2–2.4已通过[PR #5](https://github.com/RayAlways/campus-event-signup/pull/5)合并main并标done，保留原阶段提交和验证记录。证据见[注册](docs/verification/story-1-1.md)、[登录退出](docs/verification/story-1-2.md)、[活动草稿](docs/verification/story-1-3.md)、[发布活动](docs/verification/story-1-4.md)、[公开发现](docs/verification/story-1-5.md)、[先到先得报名](docs/verification/story-2-1.md)、[审核申请](docs/verification/story-2-2.md)、[申请与名单管理](docs/verification/story-2-3.md)、[通过与拒绝审核](docs/verification/story-2-4.md)。

## 环境

Windows、K盘检出、PowerShell7、Node22.22.2/npm10.9.7，以及项目脚本供应的Temurin21.0.13.1+2、Maven3.10.1、MySQL8.4.13.1（引擎显示8.4.13）。工具供应及凭据说明见[本地环境](docs/local-environment.md)。工具、缓存、数据库、临时文件都在K盘 `.local/`，不提交真实凭据。脚本明确要求K盘项目根目录；安装脚本仅供应JDK/Maven/MySQL，Node/npm、Git、PowerShell7、uv与浏览器需在接手机器另行核对。

Spring Boot4.2.0、Vue3.5.46、Router5.5.1、Vite8.3.8、plugin-vue6.0.8、Vitest4.1.11固定，前端提交lockfile，Wrapper固定Maven3.10.1/Wrapper3.3.4。官方Initializr/create-vue3.24.0来源和npm解析器修复见验证记录。

## 构建与启动

PowerShell7中执行（当前工作副本已实际运行）：

```powershell
Set-Location K:/campus-event-signup
./scripts/install-tools.ps1 -Tool all
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Build
./scripts/app.ps1 -Action Start
```

打开[活动广场](http://127.0.0.1:8080/activities)、[我的报名](http://127.0.0.1:8080/my/participations)、[站内通知](http://127.0.0.1:8080/my/notifications)、[本人草稿](http://127.0.0.1:8080/drafts)、[登录页面](http://127.0.0.1:8080/login)或[注册页面](http://127.0.0.1:8080/register)。登录后显示本人信息，刷新通过服务端确认身份，退出会注销当前会话。Build 执行 npm ci、Vue 构建和 Maven Wrapper clean/package。Boot 同源提供页面与 `/api`。Flyway 由 V10 建立变更及通知表，V11 增加当前公告，V12 增加取消原因及时间。现有数据保留。演示账号可通过注册页面自行创建。

Story 3.1 的发起者入口位于活动详情的「管理申请与名单 → 编辑活动信息」。修改标题、活动说明或地点时须填写变更说明，操作记录可在编辑区查看。成功报名者登录后可从顶栏进入「站内通知」并显式标记已读。参见[验证记录](docs/verification/story-3-1.md)。

Story 3.2 在活动详情右侧提供「发布公告」和「更新公告」。公开详情展示当前正文、版本和发布时间。编辑区保存成功后自动收起，详情保留成功提示。重开时预填最新正文，发起者可查阅各版正文及其变更说明。原成功名单继续使用「站内通知」。参见[验证和验收记录](docs/verification/story-3-2.md)。

Story 3.3 在「管理申请与名单 → 调整活动时间」提供北京时间编辑及变更记录。活动开始前可调整合法时间，报名已截止的活动改期后继续关闭报名。原成功名单收到站内通知。保存成功后收起编辑区并保留提示，活动结束时间可以留空或清空。Story 3.3 已在 `codex/story-3-3-reschedule` 上完成人工复验并标为 `done`。参见[验证和人工验收记录](docs/verification/story-3-3.md)。

Story 3.4 在「管理申请与名单 → 修改退出策略」提供双向切换及历史。原成功名单收到通知，已有退出申请继续有效。自由退出时本轮旧待审申请随直接退出关闭，历史区分直退、撤回和审核。Story 3.4 已通过人工验收，功能分支为 `codex/story-3-4-exit-policy`，状态为 `done`。参见[验证和人工验收记录](docs/verification/story-3-4.md)。

Story 3.5 在「管理申请与名单 → 切换报名模式」提供审核与先到先得的双向切换。「候补名单」按原申请顺序展示，旧候补在先到先得的实际退出释放名额时优先补录，本人可在活动开始前撤回候补。Story 3.5 已通过人工验收，功能分支为 `codex/story-3-5-registration-mode`，状态为 `done`。参见[验证和人工验收记录](docs/verification/story-3-5.md)。

Story 3.6 在「管理申请与名单 → 调整活动容量」支持开始前扩缩容。先到先得活动扩容时在同一事务内按原申请顺序补录候补。发起者可查看容量变更记录。Story 3.6 已通过人工验收，功能分支为 `codex/story-3-6-adjust-capacity`，状态为 `done`。参见[验证和人工验收记录](docs/verification/story-3-6.md)。

Story 3.7 在「管理申请与名单 → 取消活动」提供开始前取消。活动广场将已取消活动排在最后，原详情链接及私人历史仍可查看。Story 3.7 已通过人工验收，功能分支为 `codex/story-3-7-cancel-activity`，状态为 `done`。参见[验证和人工验收记录](docs/verification/story-3-7.md)。

```powershell
./scripts/app.ps1 -Action Stop
./scripts/app.ps1 -Action Start
# 或者：
./scripts/app.ps1 -Action Restart
```

Stop通过 `.local/run/` 私密进程专属文件请求Spring正常关闭，核对进程归属，不强杀；数据保留。应用停止后数据库可用 `./scripts/mysql.ps1 -Action Stop` 正常停止。

凭据由 `.local/secrets/` 载入进程，不打印、不提交。配置使用下列环境变量，示例不是实际凭据：

```text
SPRING_DATASOURCE_URL=jdbc:mysql://127.0.0.1:3307/campus_event_dev?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true
SPRING_DATASOURCE_USERNAME=campus_dev
SPRING_DATASOURCE_PASSWORD=<本机私密密码>
CAMPUS_PORT=8080
CAMPUS_SESSION_TIMEOUT=30m
```

本机HTTP Cookie为HttpOnly/SameSite=Lax；实际HTTPS配置启用 `https` profile或 `CAMPUS_SESSION_COOKIE_SECURE=true` 并配置真实TLS。当前只验证该配置产生Secure Cookie，没有部署HTTPS站点。

## 测试

```powershell
./scripts/app.ps1 -Action Test
./scripts/app.ps1 -Action Verify -Port 8081
./scripts/app.ps1 -Action Stop -Port 8081
```

2026-12-10 在累计功能分支 `0b52c1b` 执行整体回归，前端 18 个文件 197 项及真实 HTTP/MySQL 后端 202 项全部通过。Vue 构建、Boot JAR、Edge 跨故事验证和应用及 MySQL 正常重启通过。历史主分支的 172 项前端、148 项后端全量和 1 项后端补充专项分别保留。PRD 建议的更大并发规模和课程级未决事项见交接报告。[本次回归](docs/epic-3-final-handoff.md#3-最终整体回归) [历史 2.9 验证](docs/verification/story-2-9.md)

Start拒绝复用数据库类型不同的已运行实例，并报告实际库；Restart保留原库选择。Verify在指定空闲端口使用测试库，先执行仅测试库、可恢复的误用拒绝回归，再注册后正常停启，核对相同密码编码及409重名，然后运行真实Edge表单400/201/409、CSRF403、API404、防重复提交和刷新不重发。Story1.2另验证真实Edge登录400/401/200、刷新身份、CSRF更新、退出与旧Cookie拒绝、再次登录，以及正常重启后旧会话拒绝、原账号/密码编码不变和重新登录。Build/Test/Verify均检查测试夹具不进入交付JAR；旧产物清理脚本 scripts/test-build-output.ps1 保留。固定 `playwright-core1.65.2` 复用现有Edge，不下载浏览器。默认路径 `C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe`，可设置 `CAMPUS_BROWSER_PATH`；浏览器配置、截图均在K盘 `.local/`。Verify拒绝停止开发库应用或其他进程。

调试前端时，先用app.ps1在8080启动后端，在另一个加载了dev-env.ps1的终端执行：

```powershell
Set-Location K:/campus-event-signup/frontend
npm.cmd ci
npm.cmd run dev
```

Vite只将 `/api` 代理到本机后端。页面保留可修正的用户名/昵称，错误渲染并恢复输入后聚焦首个非法字段。令牌和注册请求各限10秒，前者失败明确尚未提交，后者超时提示结果未知；不用localStorage认证或自动重试注册。登录/退出/身份请求也各限10秒并提供明确反馈；登录与退出后重新获取CSRF，较旧身份请求不能覆盖更新的登录/退出结果。默认Session闲置30分钟，可配置CAMPUS_SESSION_TIMEOUT；正常重启使内存会话失效，需要重新登录，账号数据保留。

## 项目过程

[正式故事/164组AC](_bmad-output/planning-artifacts/epics.md)、[API契约](docs/api-contract.md)、[17条规则](project-context.md)、[架构与ADR](_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/ARCHITECTURE-SPINE.md)、[冲刺计划](docs/sprint-plan.md)、[Sprint 2 总结](docs/sprint-2-review.md)、[项目最终复盘](retrospective.md)、[实施状态](_bmad-output/implementation-artifacts/sprint-status.yaml)、[课程核对](docs/assignment-checklist.md)、[决策日志](decision-log.md)、[最终开发交接](docs/epic-3-final-handoff.md)、[后续启动提示词](docs/codex-startup-prompt-after-epic-3.md)。历史资料保留原时点。[此前接力交接](docs/handoff.md) [原启动提示词](docs/codex-startup-prompt.md) [Epic 3 规划交接](docs/epic-3-handoff.md)

Epic 1–3 共 21 条故事已合入 `main`；Epic 3 合并及本机独立验证见[合并记录](docs/verification/epic-3-merge.md)。团队按两人顺序接力。最终证据入口：[NFR 验证报告](docs/verification/nfr-validation.md)、[23 FR/4 NFR 追溯矩阵](docs/requirements-traceability.md)、[脱敏日志/用例/截图证据包](docs/verification/final-evidence-2026-12-11/README.md)。已整理[Sprint 2 最终总结](docs/sprint-2-review.md)和[项目最终复盘](retrospective.md)，记录 12 条增量交付、两人接力、实验 A、规则作用和改进。剩余材料、证据范围及待确认事项统一见[最终作业核对表](docs/assignment-checklist.md)。[Epic 2 历史核对](docs/epic-2-implementation-check.md) [PR #7 合并记录](docs/verification/pr-7-merge.md) [Epic 3 最终交接](docs/epic-3-final-handoff.md)

## 成员分工

以下分工由项目成员于 2026-12-11 提供，按实际承担范围列示。

| 成员 | 工作范围 |
|---|---|
| 何欣阳 | 参与项目设计讨论，完成 Epic 3 设计及 Epic 3 功能开发（Story 3.1–3.7）。 |
| 雷龙 | 完成上述分工之外的其余工作，包括总体方案整理、Epic 1–2 设计与功能开发、环境搭建、实验 A、最终功能检查与集成，以及项目文档和提交材料整理。 |

两位成员使用 AI 辅助完成相应工作；上述为项目责任分工，不按 Git 提交作者或故事数量推算贡献百分比。

## AI 使用声明

| 项目 | 声明 |
|---|---|
| 使用工具 | Codex |
| 模型名称 | ChatGPT 6.1 Sol（按本次成员提供的名称标注） |
| 使用范围 | 辅助项目规划、环境配置、Epic 1–3 代码实现、测试、评审、验证及文档整理。 |
| 人的参与 | 两位成员参与方案讨论、确定需求和取舍、提供实质修改、组织功能验收与交付；具体职责见上表。 |

实验 A 的历史模型记录为用户确认的 `6.1 Sol / Extra High`，推理档位仅按[原实验记录](docs/experiments/a/comparison.md)说明，不扩展为所有阶段的统一档位。官方 BMAD 技能、脚本与生成器代码作为所用工具，不计作本组原创实现。人机过程见[决策摘要与实质修改索引](decision-log.md)，项目内验收及 D-063/D-064 修改见[协作记录](docs/epic-3-final-handoff.md#4-人机协作与人工修改)；原始会话导出未附，过程摘要按来源标注。

草稿页面在登录后访问 `/drafts`。仅本人可见，允许空草稿及未设字段；保存结果未知时使用“重试原保存”，不要换新请求。已有草稿版本冲突时先重新读取再编辑。

草稿浏览器/正常重启检查（先完成Test构建）：

```powershell
./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase
$env:CAMPUS_VERIFY_PORT = '8081'
node ./scripts/verify-drafts.mjs
./scripts/app.ps1 -Action Stop -Port 8081
```

发布活动：在本人草稿中补齐必填字段，先保存，再点击“发布活动”。发布后通过实际公开链接访问 `/activities/{id}`；草稿不再可编辑。公开列表及两种报名现已实现，详情展示CONFIRMED真实计数；已发布活动的普通信息可从参加管理页编辑。发布浏览器与正常重启检查使用相同8081独立测试应用，执行 `node ./scripts/verify-publish.mjs`，完成后正常Stop。

电脑端界面已统一优化，见[界面验证与截图](docs/verification/ui-refresh.md)。草稿采用分组编辑与集中操作；用户明确不需要手机适配。本轮前端51项及真实桌面流程通过，未重跑不变的后端套件。

公开活动广场：`/`默认进入`/activities`，无需登录。人数来自同一SQL中的CONFIRMED真实计数，阶段使用服务器返回的标记；刷新重新读取。登录后可在详情按当前模式报名或提交参加申请。完整Test后，8081独立测试应用可执行 `node ./scripts/verify-activities.mjs` 验证发现/详情与正常重启。

先到先得报名：在开放且有名额的活动详情中登录后点击“报名参加”；结果从服务器查询，发起者也可手动占正常名额。网络结果未知时先查询本人结果，再用原请求重试。审核模式申请、参加审核、两种退出及重报现均已实现；普通信息变更通知可从站内通知查看。完整Test后，8081独立测试应用可执行 `node ./scripts/verify-enrollment.mjs` 验证实际报名与重启。

审核申请浏览器/重启检查（先运行Test，保留其独立测试库中的满额夹具）：

```powershell
./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase
$env:CAMPUS_VERIFY_PORT = "8081"
node scripts/verify-approval.mjs
./scripts/app.ps1 -Action Stop -Port 8081
```

当前阶段可提交/查询待审申请，发起者可从本人活动详情中的“管理申请与名单”查看记录并选择当前待审进行通过/拒绝；活动开始后停止审核。

参加管理浏览器与重启验证（先完成Test构建）：

```powershell
./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase
$env:CAMPUS_VERIFY_PORT = "8081"
node scripts/verify-management.mjs
./scripts/app.ps1 -Action Stop -Port 8081
```

参加审核浏览器与重启验证（先完成Test构建）：

```powershell
./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase
$env:CAMPUS_VERIFY_PORT = "8081"
node scripts/verify-review.mjs
./scripts/app.ps1 -Action Stop -Port 8081
```

main支持固定设置下完整参与流程：两种报名、参加审核/撤回、自由退出及受限退出审核。导航“我的报名”新增本人活动和逐次历史；参加被拒、撤回或退出后，只要仍开放且符合资格，可在详情明确重新申请，获得新记录和新顺序。见[2.9证据](docs/verification/story-2-9.md)，[我的报名预览](http://127.0.0.1:8080/my/participations)已更新；本批2.7–2.9已通过PR #7合入main。

实验A：[X首评通过](docs/experiments/a/x-first-review.md)，[Y首评后一次返工通过](docs/experiments/a/y-rework-review.md)，实现聊天数各1，详见[五项指标与局限](docs/experiments/a/comparison.md)。2.7–2.9 的历史开发与机器验证记录已保留。实验 A 的原始聊天链接或导出和课程其余缺项仍待补齐。
