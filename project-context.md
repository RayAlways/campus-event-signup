---
title: 共同实现规则
status: final
approvalDecision: D-052
approvedOn: 2026-12-04
created: 2026-12-04
sourceCommit: 07ea505ecde6c0ee48d739978136b21f7a9540f2
scope: 两位成员与各自 Codex 的课程项目实施
---

# 共同实现规则

本文件承接课程要求的项目上下文与具体实现规则，面向两位开发者及其 Codex。规则来自已批准的 [故事规划](_bmad-output/planning-artifacts/epics.md) 和 [架构约束](_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/ARCHITECTURE-SPINE.md)。前者的业务验收不因本文件改变。本轮已由 D-052 确认定稿；供 Codex 读取的短入口为 [AGENTS.md](AGENTS.md)，原[完整提案](docs/agent-instructions-proposal.md)保留审阅依据。

## 技术种子与项目现状

**课程复盘进度（2026-12-11）**：[Sprint 2 最终总结](docs/sprint-2-review.md)与[项目最终复盘](retrospective.md)已据现有证据整理，覆盖12条增量交付、两人接力、度量、规则作用、实验A与过程改进；G-03材料已形成，未补写未记录会议/工时，也未改动实验A冻结数据。成员于本次补充分工：何欣阳参与项目设计讨论，完成Epic3设计和功能开发，其余工作由雷龙完成；使用Codex，模型名称按成员提供标注为ChatGPT 6.1 Sol。README已补声明、G-05已整理。[NFR报告](docs/verification/nfr-validation.md)、[23 FR/4 NFR追溯矩阵](docs/requirements-traceability.md)及[脱敏证据包](docs/verification/final-evidence-2026-12-11/README.md)已完成G-04；新增复现脚本12组通过，197/202全量沿用原同源码运行。后续按核对表推进最终版另一成员干净检出、课程口径及正式提交，A-6建议规模仍未执行。

**当前进度（2026-12-11）**：用户在本机独立功能检查通过后授权将组员累计分支合并 main。合并提交为 `d8f0d9e875bf5eb6cddb948cf4fbd4684c8aff8c`，第二父提交为已检查的 `5887dd67dab780d7b44370ff06be82b5b78c10fd`，合并 tree 与该分支完全一致。Epic 1–3 共 21 条故事均为 done。前端 197 项、真实 MySQL 后端 202 项、真实 Edge 12 组联动及正常应用/MySQL 重启检查通过，0 页面错误。V1–V9 未改写，开发库追加升级至 V12 且原记录保留；8080 提供开发库预览。本次合并没有改变业务代码，因此沿用刚完成的同源码验证。详见 [合并记录](docs/verification/epic-3-merge.md)。以下按日期保留历史进度，不作为当前 backlog 或下一故事指令；实验 A 和课程未决事项按现有清单处理。2026-12-11 按 D-070 将产品定位材料改为适用对象与范围说明，取消联系使用者和收集反馈的待办；决策日志按已有事实整理，批准、实质修改和原始会话来源分别标注。

后端 Java 21、Spring Boot 4.2.0；前端 Vue 3.5.46、Router 5.5.1、Vite 8.3.8；数据库 MySQL 8.4.13.1。其余固定依赖以架构 Stack 及 [12 月 4 日复核](_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/reviews/review-versions-2026-12-04.md)为准。前端使用 Vue 3，组件脚本采用 JavaScript（D-052）；框架选择未改变，不增加 TypeScript、Pinia 或 UI 框架作为前置。

2026-12-06：PR #7已按用户指示合并main，merge commit 120af69fafafb0ad8871c6cd0a07c88358cd5ec3，原开发head897314a5eb5732923d080dc750e7782420519f07与合并tree完全一致。本地已同步main。Epic1五条及Epic2九条共14故事done，Epic3七条backlog。已具备两模式报名/参加审核、撤回、自由与受限退出、完整本人历史和真实重报；重报按最近允许终态expectedPreviousAttemptId，新attempt/时间/seq、同slot；原回执优先且旧操作不碰新轮，历史为同SQL快照。2.9未加新迁移或改写V1–V9。沿用最终前端172/后端148全量及1项路由专项、构建、真实Edge六来源和正常应用/MySQL重启证据，本次合并没有重跑未变源码测试。参见docs/verification/story-2-9.md、docs/epic-2-implementation-check.md及docs/verification/pr-7-merge.md。尚无2.7–2.9真实用户试用反馈；实验A冻结结果未改，原始聊天、完整NFR及真实使用者仍待补。D-060轻量、D-061仅电脑端继续适用。下一条3.1，当前未开始Epic3。

## 必须共同遵守的实现规则

2026-12-08，Story 3.1 通过人工验收并推送功能分支，提交为 `0d2bd34f264d34cc88b221e70876c051ab8f685f`。Story 3.2 从该提交创建独立分支 `codex/story-3-2-announcements`，经 D-063 界面修改及人工复验后标记 `done`。V11 只增加当前公告字段。公告写入核对配置和公告两个版本，并复用活动锁、不可变历史、原成功名单通知及回执事务。Story 3.3–3.7 保持 `backlog`。恢复开发前先等用户授权并核对远端，后续功能分支须继承已验收的 Story 3.2。见 [Story 3.1 验证记录](docs/verification/story-3-1.md)和 [Story 3.2 验证记录](docs/verification/story-3-2.md)。上文保留 PR #7 合并时的基线。

2026-12-09，Story 3.3 分支 `codex/story-3-3-reschedule` 继承已验收的 Story 3.2 提交 `92fc9e389c0cb483ee5c9b8c3f95c9bb8a55ada8`，经 D-064 调整和人工复验后标为 `done`。改期使用活动根锁、锁后数据库 UTC、实际变化字段和原边界复核，保留原报名顺序及资格。V4 已有字段保存持久截止事实，历史、原名单通知与回执同事务。Story 3.4–3.7 保持 `backlog`。下一条须等用户授权，核对远程后从包含已验收 Story 3.3 的提交创建独立功能分支。见 [Story 3.3 验证记录](docs/verification/story-3-3.md)。

2026-12-09，Story 3.4 从 Story 3.3 的验收提交 `e5c84a82f0f72d9cc52361b772c08fe617831f0a` 创建 `codex/story-3-4-exit-policy`，通过人工验收后标为 `done`。采用 D-039/D-040 规则。策略切换复用活动变更事务，直接退出在同事务关闭本轮旧待审请求并清理指针。已有 V8 终态及字段足够使用。最终前端 190 项和真实 MySQL 后端 177 项通过，Edge 与正常重启验证通过。Story 3.5–3.7 处于 `backlog`。参见 [Story 3.4 验证记录](docs/verification/story-3-4.md)。

2026-12-09，Story 3.5 从 Story 3.4 的验收提交 `5eb5997f58cf26085041fb764190fcb1c2021672` 创建 `codex/story-3-5-registration-mode`，通过人工验收后标为 `done`。按 D-041/D-042 在现有活动锁和事务中接入模式迁移、候补撤回、释放名额后的按序补录。V4 已支持候补及稳定受理序号。最终前端 193 项和真实 MySQL 后端 187 项通过，Edge 与正常重启验证通过。Story 3.6 和 3.7 保持 `backlog`，接力时先核对本地和远端分支并等待用户授权。见 [Story 3.5 验证记录](docs/verification/story-3-5.md)。

2026-12-10，Story 3.6 从已验收的 Story 3.5 提交 `695e436c2c9c8f956b6bd4206c111a19cb2d4374` 创建 `codex/story-3-6-adjust-capacity`。命令复用活动根锁、原成功名单快照及候补补录。前端 195 项、真实 MySQL 后端 194 项全量通过，构建、Edge 和正常重启验证通过。组员完成人工验收并批准通过，状态为 `done`。Story 3.7 保持 `backlog`。见 [Story 3.6 验证记录](docs/verification/story-3-6.md)。

2026-12-10，Story 3.7 从已验收的 Story 3.6 提交 `5f085a1f9b9e04e47047f49de952451f66d8f275` 创建 `codex/story-3-7-cancel-activity`。V12 增加取消原因和时间。取消、请求关闭、原成功名单通知和回执共享活动事务。前端全量 197 项、真实 MySQL 后端全量 202 项通过，构建、Edge 与正常重启验证通过。组员完成人工验收并批准通过，Story 3.7 状态为 `done`。Epic 3 七条故事均为 `done`，Epic 3 保持 `in-progress`，整体回归及最终交接待单独授权。见 [Story 3.7 验证记录](docs/verification/story-3-7.md)。

2026-12-10，Epic 3 的七条故事完成开发、逐条人工验收和分支交付。以 `codex/story-3-7-cancel-activity` 的 `0b52c1b` 重新执行整体回归，前端全量 197 项、真实 MySQL 后端全量 202 项通过，Vue、JAR、真实 Edge 联动和应用及 MySQL 正常重启验证通过。Epic 3 已标为 `done`。累计功能分支尚未合并 `main`，最终交接文档等待确认及 Git 交付授权。见 [最终交接](docs/epic-3-final-handoff.md) 和 [后续启动提示词](docs/codex-startup-prompt-after-epic-3.md)。

| 编号 | 具体规则 | 依据与验收方式 |
|---|---|---|
| PC-01 | Vue 只展示与调用 `/api`；身份、时限、状态和名额仅由 Java 后端裁决。后端为一个模块化单体，不另建名单写服务。 | AD-1；绕过页面直接请求也受到同一规则约束 |
| PC-02 | 已存在活动的业务写在同一 Spring JDBC READ_COMMITTED 事务中，先锁活动根行，再读取/修改申请及计数；禁止 REQUIRES_NEW、持锁外部网络调用和提交后补业务写。通知已读与账号操作按自身归属处理，不反向锁活动。 | AD-2/8；真实数据库事务与失败回滚验收 |
| PC-03 | 名额真值只有 CONFIRMED 尝试的计数，不另维护可写 seat counter。参加待审/候补不占位，退出待审仍占位；容量和人数同一 SQL 快照读取。取消后成功记录只作历史，不展示可分配名额。 | AD-2；NFR-01、Story 2.3/3.7 |
| PC-04 | 每活动/用户只有一个槽位，指向当前 attempt。重报新建 ID、时间和序号；旧请求只核对原对象及指针，不能作用于新尝试。退出请求独立建模且终态不复用。 | AD-3；Story 2.7–2.9 |
| PC-05 | 获得活动锁后另发 SQL 取 UTC_TIMESTAMP(6)，分配和最终写前重新取时复核；等待锁或批处理跨适用边界则整体回滚。浏览器时间与请求到达时间不能放行。 | AD-4；Story 1.4、2.1、3.3、3.7 |
| PC-06 | 队列唯一顺序为原 submitted_at、活动内 application_seq。模式切换不改键；真实退出、退出获批及扩容须在同事务优先补录有效旧候补；新报名不能插队。 | AD-4；Story 3.5/3.6 |
| PC-07 | 已发布活动到达旧报名截止后不得通过改期重开；DRAFT 不产生运营截止事实。改期按实际改变字段及原边界校验，结束时间缺省保留、null 清空。 | D-019、D-037/D-038；Story 3.3 |
| PC-08 | Spring Security 服务端 Session、HttpOnly/SameSite=Lax Cookie；HTTPS 开启 Secure。所有不安全方法保留 CSRF，注册/登录也包括在内；登录/退出后重新取令牌。密码 BCrypt，不记录密码、散列或会话令牌。 | AD-5；Story 1.1/1.2 |
| PC-09 | 用户身份只取会话；owner、participant、recipient 分别校验实际资源归属。名单/退出理由/私人记录不进入公开 DTO；纯文本展示，不执行输入 HTML。 | AD-5；NFR-02 |
| PC-10 | 已发布活动每次有效变更先快照原 CONFIRMED 用户集合，再将业务、不可变变更历史、原名单通知和成功回执同事务提交；同 change/recipient 至多一条，失败全部回滚。 | AD-6；Story 3.1–3.7、NFR-04 |
| PC-11 | 成功回执按 actor/key 唯一；身份与目标权限确认后先处理已有成功回执，再检查新执行的状态/时限/版本。同键异目标或异载荷 409，不能重新执行；请求未确定结果时保留原键。 | AD-7；Story 2.9/3.1/3.7 |
| PC-12 | BIGINT ID、版本、受理序号在 JSON 中传十进制字符串；时间为 UTC Z，界面为 Asia/Shanghai。以 [单一 API 契约](docs/api-contract.md) 的字段、枚举、错误码和版本目标为准，改契约后再改两端。 | AD-7；接口快照与真实联调 |
| PC-13 | Flyway 为唯一结构迁移入口；共享过的迁移追加新版本，不改写历史、不在启动时清库。仅在当前故事需要时建表，不先建所有未来业务表。 | AD-8；Story 1.1/1.3/1.5/2.7/3.1/3.2 |
| PC-14 | 集成、锁和并发验收使用固定版本的真实 MySQL、独立测试库；Mock/前端假响应/内存库不能作为一致性证据。正常重启保留业务，Session 可失效后重新登录。 | AD-8；NFR-01/03 |
| PC-15 | 交付先构建 Vue 静态资源，再随 Boot 同源提供；开发可 Vite 代理。SPA 回退不得吞 `/api` 的 404；不以 Redis、消息队列或多实例为基础。 | AD-8；Story 1.1 实际构建后确定配置 |
| PC-16 | 技术依赖固定并提交前端 lockfile、后端使用 Wrapper 和固定 BOM；不随生成器默认升级。环境变更须留下来源和实际验证；不得把元数据核查写成构建成功。 | Stack；版本核查与干净检出验证 |
| PC-17 | 每条故事按 AC 保存实际运行、失败/回滚及评审证据；done 需要实现与验证，不能因规范已批准就标 done。实验 A 对照在编码前选定并保持干净会话。 | 课程核对表；后续 sprint-status 与实验记录 |

PC-12 中“版本传字符串”、具体 API 资源路径以及公告双版本字段，是本轮将原约定落成统一契约、已由 D-052 确认的技术细节；不修改业务状态机。其余规则中的已批准机制有对应故事依据。

## 协作、命令与敏感信息

- 已有约定：阶段成果提交并推送到同一 GitHub 仓库；提交前核对远程，保留组员更新。是否合并 main 按当前任务授权执行，不能将“推送分支”当成“主分支已更新”。
- 环境入口见 docs/local-environment.md；应用Build/Test/Start/Stop/Restart/Verify由 scripts/app.ps1 建立，README记录工作副本和首轮干净候选源码实测；最终评审修补及独立源码完整重验已通过，Story1.1已合并main并标done。
- 官方 BMAD memlog 由 `_bmad/scripts/memlog.py` 追加，不手工伪造用户决定；仓库脚本需要实际 project-root 绝对路径，避免重复拼接目录。
- 提交不含真实数据库密码、Cookie、CSRF 值或个人私密理由。示例配置使用占位，测试账号用独立测试数据；运行日志保留 requestId 但不泄露私密内容。
- 未实施的自动检查：迁移不可改写、前后端契约同步、真实 MySQL 测试入口可在有源码后加入 CI；当前不能声称这些规则已被机器强制执行。

## 实施前仍待落实

共同规则、标准环境与功能实现已完成。Sprint 2 总结和课程项目最终复盘已形成；两人分工和模型使用声明已补齐；后续按最终核对表整理NFR/追溯证据及最终干净检出记录；A-6 预算和课程口径按实际确认。产品定位使用适用对象与范围，不安排联系或使用反馈任务；决策摘要与未附的原始会话分别标注。

## 顺序接力约定（D-053）

用户明确先由本人和 Codex 推进，额度不足时再交组员。当前不按前后端替组员认领任务；每个阶段同步 GitHub，保留真实状态、环境/测试记录及下一项操作。尚未参与的成员不计已完成工作。实验 A 的两条对照任务仍须由同一操作者在同一天完成，不能跨接力时点后声称满足控制条件。
