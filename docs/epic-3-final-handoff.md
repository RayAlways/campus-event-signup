# Epic 3 最终开发交接

> 最终材料补充（2026-12-12）：[NFR 报告](verification/nfr-validation.md)、[23 FR/4 NFR 追溯矩阵](requirements-traceability.md)与[脱敏证据包](verification/final-evidence-2026-12-11/README.md)已整理，G-04 完成。27 条关键会话节选已按用户确认归档至[原文索引](evidence/README.md)，后续仅保留最终版本干净检出，见[核对表](assignment-checklist.md)。

> 成员信息补充（2026-12-11）：何欣阳参与项目设计讨论，完成 Epic 3 设计与功能开发；其余工作由雷龙完成。使用工具 Codex，模型名称按成员提供标注为 ChatGPT 6.1 Sol。正式声明见 [README](../README.md#成员分工)。下文保留原交接时点，其中当时未提供的个人/模型信息以本补充为准。

> 2026-12-11 更新：用户在本机独立功能检查通过后授权合并；累计分支 `5887dd6` 已通过 `d8f0d9e` 合入 `main`，保留各故事提交。合并 tree 与已验证分支完全一致，详见[合并与独立验证记录](verification/epic-3-merge.md)。下文保留 12 月 10 日交接时点；其中“尚未合并”和等待交付的描述属于历史状态。

2026 年 12 月 10 日（北京时间）。Epic 3 的目标是让发起者能维护已发布活动，在报名、退出、候补与取消交错时保持名额正确，并向原成功名单发送站内通知。七条故事均已实现、逐条评审和人工验收，代码已经推送到累计功能分支。本轮整体回归通过，Epic 3 已标记为 `done`。最终文档留在当前功能分支工作区，等待人工确认和 Git 交付授权。[规划阶段交接](epic-3-handoff.md) · [后续 Codex 启动提示词](codex-startup-prompt-after-epic-3.md)

## 1. 交接基线与实施状态

最终代码基线是 `codex/story-3-7-cancel-activity` 的 `0b52c1baa85ac04b3d740e6604fbeabe66ea4f06`。本地和 GitHub 的 `main` 均为 `fc290128b4dc30d0e3e4e8f4bf907bbe74cf81fe`。Epic 1、Epic 2 共 14 条故事已合入 `main`；Epic 3 的七次提交构成从该基线开始的线性继承链，每个父提交均已核对。

| Story | 功能分支 | 实施提交 | 直接父提交 |
|---|---|---|---|
| 3.1 | `codex/story-3-1-activity-information` | `0d2bd34f264d34cc88b221e70876c051ab8f685f` | `fc29012` |
| 3.2 | `codex/story-3-2-announcements` | `92fc9e389c0cb483ee5c9b8c3f95c9bb8a55ada8` | `0d2bd34` |
| 3.3 | `codex/story-3-3-reschedule` | `e5c84a82f0f72d9cc52361b772c08fe617831f0a` | `92fc9e3` |
| 3.4 | `codex/story-3-4-exit-policy` | `5eb5997f58cf26085041fb764190fcb1c2021672` | `e5c84a8` |
| 3.5 | `codex/story-3-5-registration-mode` | `695e436c2c9c8f956b6bd4206c111a19cb2d4374` | `5eb5997` |
| 3.6 | `codex/story-3-6-adjust-capacity` | `5f085a1f9b9e04e47047f49de952451f66d8f275` | `695e436` |
| 3.7 | `codex/story-3-7-cancel-activity` | `0b52c1baa85ac04b3d740e6604fbeabe66ea4f06` | `5f085a1` |

七张实施卡均为 `done`。正式 Epic 3 的 40 组验收标准在逐故事验证记录中均有同编号条目。核对以正式 Story、PRD 的 FR-05 至 FR-23 适用部分及 NFR-01 至 NFR-04、AD-2 至 AD-8 和共同接口为准。规划及旧验证中的状态描述保留原时点。[正式故事](../_bmad-output/planning-artifacts/epics.md) [PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md) [架构](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/ARCHITECTURE-SPINE.md) [ADR](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md) [API 契约](api-contract.md) [冲刺状态](../_bmad-output/implementation-artifacts/sprint-status.yaml)

## 2. 功能与逐故事验收

| Story | 实现与验收要点 | 批准与证据 |
|---|---|---|
| 3.1 · 6 组 AC | 已发布活动的普通信息可在开始前后编辑。有效修改递增一次配置版本，原成功名单收到单条通知，收件人可显式标记已读。取消后编辑拒绝。 | D-033/D-034。[实施卡](../_bmad-output/implementation-artifacts/spec-3-1-activity-information.md) [评审、测试和人工验收](verification/story-3-1.md) |
| 3.2 · 6 组 AC | 首次发布及更新均有公告历史，公告版本与配置版本分别校验。并发首发只生效一次。D-063 调整入口和保存反馈，经人工复验。 | D-035/D-036。[实施卡](../_bmad-output/implementation-artifacts/spec-3-2-announcements.md) [评审、测试和人工验收](verification/story-3-2.md) |
| 3.3 · 5 组 AC | 改期按实际变化的字段校验，报名截止后保持关闭，已受理申请及原排序保持。D-064 调整改期保存交互和结束时间标签，经人工复验。 | D-037/D-038。[实施卡](../_bmad-output/implementation-artifacts/spec-3-3-reschedule.md) [评审、测试和人工验收](verification/story-3-3.md) |
| 3.4 · 6 组 AC | 双向切换退出策略，保留仍有效的旧待审退出。直退关闭本轮旧请求，只释放一次名额，个人及发起者均可查历史。 | D-039/D-040。[实施卡](../_bmad-output/implementation-artifacts/spec-3-4-exit-policy.md) [评审、测试和人工验收](verification/story-3-4.md) |
| 3.5 · 6 组 AC | 双向切换报名模式。有效请求按原时间及活动内数值受理序号处理，未补录的候补可撤回。真实退出与退出获批同步优先补录。 | D-041/D-042。[实施卡](../_bmad-output/implementation-artifacts/spec-3-5-registration-mode.md) [评审、测试和人工验收](verification/story-3-5.md) |
| 3.6 · 5 组 AC | 允许合法扩缩容。容量不能低于成功人数，待审退出仍占位；先到先得扩容按原序补录，审核模式继续待审。 | D-043/D-044。[实施卡](../_bmad-output/implementation-artifacts/spec-3-6-adjust-capacity.md) [评审、测试和人工验收](verification/story-3-6.md) |
| 3.7 · 6 组 AC | 开始前取消，关闭待审参加、候补及待审退出，保留原成功历史和可访问详情。公开全量列表将取消活动排在最后，取消后新写入拒绝。 | D-045/D-046。[实施卡](../_bmad-output/implementation-artifacts/spec-3-7-cancel-activity.md) [评审、测试和人工验收](verification/story-3-7.md) |

联动核对以真实代码入口为准。所有活动写竞争同一个根锁，时间以锁后数据库 UTC 和最终复核裁决；名额以 CONFIRMED 计数为准，读模型在同一快照里取容量和人数。变更历史、原名单通知和成功回执同事务写入。候补补录在扩容和实际退出时使用同一队列规则，新补录者不加入触发此次变更的原名单。取消保留已成功记录及其历史指针，当前资格关闭，剩余名额为 `null`。Session、CSRF、所有权、纯文本以及字符串 ID/版本继续适用。

## 3. 最终整体回归

本轮以 `0b52c1b` 为运行基线，按最终交接授权独立执行，不将逐故事的历史测试记录计入本轮。

| 项目 | 本轮实测 |
|---|---|
| 前端 | 18 个文件、197 项全量通过，Vue 生产构建成功。 |
| 后端 | 在 `campus_event_test` 执行 202 项，0 失败、0 错误、0 跳过；Spring Boot JAR 打包成功。 |
| JAR | 4 个静态文件与前端构建内容一致，V1–V12 齐全，无测试故障夹具。SHA-256 为 `5be6128f88d8508abe553a3c84552682b1d4a6bd194ef1a5fd033dab40577e8f`。 |
| Edge 与正常重启 | 独立库累计联动流程 5 组检查均通过，0 页面错误。正常停止并启动应用及 MySQL，旧会话返回 401，重登后各项业务与通知状态一致。 |

真实 Edge 在同一活动从草稿和审核报名推进至普通信息修改、双版本公告、改期、切换退出策略和报名模式、按序扩容补录，再验证直退关闭旧退出请求并补录队首。最终取消活动，原成功名单各收一条通知，候补和待审退出关闭，公开全局排序与写入拒绝成立。另用两条实际并发报名请求争抢一个席位，只成功一条。正常重启后复查变更、原成功名单、关闭请求、撤回与重报的多轮历史以及通知已读与未读。自动化套件补充了跨开始边界、资格并发、事务故障整体回滚和资源权限的覆盖。

本机原始记录位于 `.local/run/`，包括 `epic-3-final-frontend-tests.txt`、`epic-3-final-frontend-build.txt`、`epic-3-final-backend.txt`、`epic-3-final-browser.txt` 和 `epic-3-final/browser-results.json`。累计 Edge 活动 ID 为测试库 `4207`，截图及复现脚本保存在同一忽略目录。逐故事历史记录和实验 A 证据保持原样。

初始主分支的历史全量证据为前端 172 项、真实 HTTP/MySQL 后端 148 项，另有 1 项路由专项单独运行。以该全量证据比较，本轮前端增加 25 项，后端增加 54 项。组员初始环境另记录过 172/149 的完整复现，以该口径比较后端增加 53 项。两种历史口径不合并计数。[Epic 2 基线](verification/story-2-9.md)

## 4. 人机协作与人工修改

| 类别 | 数量和口径 | 结果 |
|---|---|---|
| Epic 3 规划决策 | D-032 至 D-048 共 17 条，其中 7 条为逐故事实质复审。 | D-033、D-035、D-037、D-039、D-041、D-043、D-045 对应上表七条故事；其余为恢复、修订稿批准或规划终验。 |
| 开发阶段编号记录 | D-063 至 D-068 共 6 条。 | D-063/D-064 是两轮实质修改，D-065 至 D-068 是推进、验收与分支交付授权。D-060/D-061 是此前已采纳的流程和设计依据。 |
| 实质人工修改 | Epic 3 共 9 轮，按发生的反馈轮次计为规划 7 轮和开发 2 轮。 | D-063 调整公告入口的尺寸、间距与对齐，并要求成功收起、失败保留输入。D-064 将同一交互用于改期，且简化「活动结束」标签并保留可空。两条均有真实用户反馈和复验记录。 |
| 明确的前期否决 | 组员后来实现的公平补录来自 D-010 的明确否决。 | 用户以公平性为由否决“旧待审继续人工审核、新报名直接抢位”。它属于前期修改索引 D-003、D-007 至 D-010 的五条之一，单列追溯，未重复计入 Epic 3 的九轮。 |
| 自主评审与人工验收 | 七条故事均有 D-060 集中评审记录，也各有人工验收通过记录。其中 3.2、3.3 是修改后的复验。 | AI 自主修补包括报名窗口复核、未知请求处理、容量冲突时保留原输入、取消后仍可重放旧回执及刷新退出历史。机器验证、阶段验收和开发授权分别记录。 |

团队按顺序接力。组员提供阶段授权、Web Preview 实际试用与验收、实质反馈和分支交付范围，Codex 承担代码、测试、集中评审和材料整理。D-069 是本次回归与汇总授权，不计实质修改。模型档位、个人工时、未记录会议及原始完整会话未补造。 [决策日志](../decision-log.md) [课程核对](assignment-checklist.md) [实验 A 冻结记录](experiments/a/comparison.md)

## 5. 标准环境与验收入口

使用 README 与本地环境文档列出的项目标准根目录、PowerShell 7 和锁定工具。首次接手按文档执行工具安装，此后用仓库启动脚本。应用重打包前正常停止，开发库和独立测试库分开。

```powershell
Set-Location K:/campus-event-signup
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Test
./scripts/app.ps1 -Action Start -Port 8080
```

`Test` 含前端测试和构建、真实 MySQL 后端测试及打包。验证浏览器时，用 `./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase` 启动独立测试预览，按各故事复现步骤准备合成账号及样本。需要重启 MySQL 的脚本运行前先停止共享该 MySQL 的应用。密码和数据库不随仓库交付。[README](../README.md) [标准本地环境](local-environment.md)

- 从「草稿」创建并发布活动。匿名可从「活动广场」进入详情。登录不同账号体验报名、审核、撤回、重报及两种退出策略，在「我的报名」查逐次历史。
- 从详情修改公告，从「管理申请与名单」改普通信息、时间、退出策略、报名模式或容量。验证报名截止保持、候补顺序、名额与原名单通知。
- 发起者在开始前取消活动后核对历史、待处理请求、详情和活动排序。用原成功、原候补和匿名会话对照通知与公开访问权限。需按故事验证临界时间及正常重启时，复用已提交的浏览器脚本及其验收指引。

## 6. 待办、评审与交接方式

- 现有证据覆盖真实 MySQL 的末席争抢、快照、并发、注入故障回滚、通知隔离及正常重启。PRD 的 A-6「50 并发、每模式 20 轮」仍是待确认的验证预算，尚未按该规模运行。课程项目的独立真实使用者反馈、关键 AI 会话脱敏归档、课程最终复盘、两人组队和录屏要求的确认仍按原清单处理。
- 课程实验 A 保留原始冻结输入、实测、首评和返工。完整原始会话导出仍待材料提供方确认。逐故事人工验收属于本项目组员的预览确认。
- 本轮核对了累计分支的源码、测试、迁移与文档差异。历史浏览器和集成测试含仅供本地测试库即时注册的合成夹具口令常量；3.6、3.7 的独立人工验收凭据和本轮随机生成凭据保存在 Git 忽略目录。累计提交范围未发现真实凭据、数据库、原始会话或生成缓存。
- 获得确认及提交、推送授权后，在累计功能分支提交本轮交接文档。得到后续评审授权时，从累计分支以最新 `main` 为目标做一轮总差异评审，重点复核 V10–V12、取消后读写边界、队列事务和未覆盖的课程事项。经授权后建议用合并提交保留七次故事交付历史。项目维护和任何新增开发均按后续明确授权开展。
