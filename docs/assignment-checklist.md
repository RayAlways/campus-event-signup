# 最终课程作业核对表

更新日期：2026-12-11（北京时间）。本次核对基线为已推送的 `main`：`74e41f05d51afb35a1d0a9c45c3fdcd00883c862`，包含 Epic 3 合并提交 `d8f0d9e875bf5eb6cddb948cf4fbd4684c8aff8c`。本表评估仓库内材料的现状，不代表老师已经验收或仓库链接已经提交。

## 1. 核对依据与当前结论

课程依据沿用此前对用户提供的《BMAD讲义+作业.pptx》第 32–39 页及老师补充说明的核对，并纳入用户后续明确要求。本轮重新检查仓库材料、链接、实施状态、实验记录与最终证据包，没有重新阅读课件或运行新的业务测试。课件中的实验、示例及流程要求作为核对依据，不作为自动执行新实验或修改软件的指令。

- 作业考察 BMAD 和敏捷过程能力；全部产物体现在同一个 GitHub 项目中，提交仓库链接。
- 不再下发临时变更，按需求继续完成；实验 B 可以不做。
- 课上不需要汇报演示。
- 用户确认实际两人完成，曾告知截止日期为 12 月 9 日；本表不假设延期，也没有收到最终提交回执。

**功能交付已完成**：3 个史诗、21 条故事均为 `done` 并合入 `main`。正式故事有 164 个唯一 AC 编号，决策日志有 70 个唯一编号 D-001–D-070，架构有 8 条 ADR，项目上下文有 17 条共同实现规则。本机独立验证为前端 197 项、真实 MySQL 后端 202 项，以及真实 Edge 12 组联动和正常重启，均通过。[实施状态](../_bmad-output/implementation-artifacts/sprint-status.yaml) · [合并与独立验证](verification/epic-3-merge.md)

**当前材料口径**：软件介绍采用适用对象、典型场景和适用范围，不再设置联系使用者、访谈或收集使用反馈的待办。决策日志已按原方案、人的判断、产物变化和实际验证整理，保留普通批准与实质修改的区别。Sprint 2 最终总结和项目最终复盘已整理完成。成员已提供分工与模型信息，并整理入 README，G-05 已完成。NFR/追溯索引与脱敏证据包已整理，G-04 已完成；后续主要收尾为最终版本另一成员干净检出、课程口径及正式提交。原始会话导出未附，整理摘要与原始记录分别标注。

状态口径：**已具备**表示对应产物和可核查内容已经存在；**待收口**表示已有主要内容但缺最终汇总、更新或交付证据；**缺材料**表示未找到所需实际记录；**待确认**表示需要课程口径或实际提供方确认；**不执行**按老师最新说明处理。不估算完成百分比或得分。

### 本轮复查：还缺哪些材料

九项产物和 README 均有可访问入口；需求、设计、故事、分工、AI 声明、两次迭代总结、项目复盘及 NFR/追溯证据已具备。GitHub 仓库已核实为公开，默认分支为 main。当前仍缺以下记录或说明：

| 优先级 / 编号 | 尚需补齐 | 具体内容 |
|---|---|---|
| 1 / G-06 | 最终版本干净检出复现记录 | 由另一成员在全新目录获取指定提交，按 README 初始化环境、构建、启动并实际操作，记录提交 SHA、环境、命令、结果和问题。早期注册/登录的 clean 记录及现有副本复现不能替代最终版记录。 |
| 2 / G-02 原始部分 | 关键 AI 会话的原始证据 | 决策与评审摘要已有；原始聊天导出或截图仍未附。可优先覆盖五项实质修改与实验 A 的 X/Y 对话，标明来源并脱敏；润色后的摘要不替代原始记录。实验模型与聊天数继续按成员确认标注。 |
| 3 / G-07 | 两人组队的课程说明 | 实际两人、姓名学号和分工已写入 README；课件原定 3–4 人的适用说明尚未记录。若已有老师允许的说明，补记实际依据。 |
| 4 / G-08 | 正式提交记录 | 仓库已公开且 README 入口已整理；仍需由成员通过课程渠道提交仓库链接，并记录实际提交时间、链接及对应提交 SHA 或回执。 |

A-6 的“50 并发、每模式 20 轮”仍为未执行的项目预算建议，不是课件硬性数量，另列为验证范围限制；不与上述缺记录混淆。演示视频、实验 B、课堂汇报及联系使用者/收集反馈任务均不列为待补材料。

## 2. 选题与过程要求

2026-12-11 按发起人本次要求调整展示内容：只说明软件适用对象和范围，删除联系和使用反馈任务；未将这次材料调整表述为已开展调研或得到使用者认可。课件来源与本次材料口径分别说明。

| 要求与课件来源 | 现有证据 | 当前状态及缺口 |
|---|---|---|
| 软件适用对象与范围（按本次材料要求整理；目标用户依据第 32 页） | [产品简报](../_bmad-output/planning-artifacts/product-brief.md)、[PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md) | **已整理**：面向班级/社团活动发起者、参与者和匿名浏览者；用于电脑端小型校园活动发布、限额报名、审核、退出、名单、变更与通知。范围边界已列明，G-01 已完成材料调整。 |
| 至少 3 个史诗、12 个故事；至少 2 条可测 NFR；至少 1 个并发/一致性风险（第 32–33 页） | 3 个史诗、21 条故事、164 组 AC；PRD 有 FR-01–FR-23、NFR-01–NFR-04；有末席、队列、通知与状态回滚证据 | **已具备**：原先“Epic 3 backlog”“队列/通知尚未实现”均已过时；最终 NFR 交付口径见第 4 节。 |
| 说明规划深度及理由（第 34 页、规划材料） | [PRD 第 8 节](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md)、[实验 A 方案](experiments/a/protocol.md)、[项目最终复盘](../retrospective.md) | **已整理**：规划路径、共同规则的实际作用及规划成本收益判断均有说明；实验 A 差异、来源和“12 条故事”的外推局限见最终复盘第 5 节。 |
| 两次冲刺、真实状态流转和多次提交（第 32、33、37–39 页） | [冲刺计划与实际进展](sprint-plan.md)、[Sprint 1](sprint-1-review.md)、[Sprint 2 最终总结](sprint-2-review.md)、[实施状态](../_bmad-output/implementation-artifacts/sprint-status.yaml)与 Git 历史 | **已整理**：两次功能增量分别为 9 条和 12 条故事，全部合入 main；总结记录接力、验收、返工及最终集成。原建议日期和实际增量日期分开，未补写未记录的会议或工时。 |
| 决策体现人的判断，保留取舍和事后验证（第 36–37 页） | [决策日志](../decision-log.md)的实质修改索引及对应编号 | **摘要已整理**：70 条记录按实际性质保留。D-003、D-007–D-010 五项已有明确的原方案、人的修改、需求/架构关联和实现验证；D-061 另展示界面修改。采纳、批准、实质修改和验收分别归类，G-02 已增加可核查索引。 |
| AI 过程记录与来源说明（第 32、39 页） | [决策摘要](../decision-log.md)、[实验 A](experiments/a/comparison.md)、既有评审/修改记录 | **整理稿已具备，原始会话未附**：摘要标明依据及实际验证入口；原始聊天导出/截图仍需补齐并明确来源；润色后的摘要不称为逐字原始会话，不补造独立聊天数。 |

## 3. 十类必交产物逐项核对

以下目录遵循课件第 33 页允许的 `_bmad-output/` 结构；文件名以仓库实际路径为准，不因根目录没有同名副本判定缺失。

| 产物 | 实际入口与已具备内容 | 状态与剩余事项 |
|---|---|---|
| 1. product-brief.md | [产品简报](../_bmad-output/planning-artifacts/product-brief.md)：产品目标、适用对象、典型场景、成功度量与范围边界 | **已整理**：改为当前适用范围说明，移除联系、访谈和使用反馈任务；不声称已经完成外部使用验证。 |
| 2. PRD.md | [PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md)：23 条编号 FR、4 条 NFR、范围和关键决定 | **已具备**需求基线；A-6 是未确认的验证预算建议，不能写成已执行的硬性负载。 |
| 3. architecture.md 与 ADR | [架构入口](../_bmad-output/planning-artifacts/architecture.md)、[Spine](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/ARCHITECTURE-SPINE.md)、[8 条 ADR](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md) | **已具备**正式基线，各 ADR 包含备选方案、否决理由、代价和验证计划。实施后的证据见[最终追溯矩阵](requirements-traceability.md)，不覆盖历史规划时点。 |
| 4. epics.md 与故事卡 | [正式故事](../_bmad-output/planning-artifacts/epics.md)、[规划终验](../_bmad-output/planning-artifacts/epics-final-validation-2026-12-04.md)、[实施卡目录](../_bmad-output/implementation-artifacts/) | **已具备**3 个史诗、21 条故事和 164 个唯一 AC；所有故事已实现。164 组 AC 不等于 164 个自动化测试，不能混用计数。 |
| 5. project-context.md | [共同规则](../project-context.md)、[AGENTS.md](../AGENTS.md)、构建清单及锁文件 | **已具备**技术栈/版本和 PC-01–PC-17，超过课件要求的 8 条；已精简为技术栈、固定版本与共同实现规则，阶段进度另见实施状态和交接记录。 |
| 6. sprint-status.yaml | [状态文件](../_bmad-output/implementation-artifacts/sprint-status.yaml)、Git 历史及[两次冲刺总结](sprint-2-review.md) | **已具备**版本化和阶段变更，21 条故事 done。课程 Sprint/项目总结已形成；本次没有据此批量修改史诗专用 retrospective 的 optional 键。 |
| 7. 源码与测试 | [后端](../backend/)、[前端](../frontend/)、[运行脚本](../scripts/)、[最新验证](verification/epic-3-merge.md) | **待收口**：完整功能、全量测试和本机运行均有证据；[NFR 报告](verification/nfr-validation.md)、[需求追溯](requirements-traceability.md)与[脱敏证据包](verification/final-evidence-2026-12-11/README.md)已整理；还缺最终版由另一成员干净检出的完整记录，见 G-06。 |
| 8. decision-log.md | [日志](../decision-log.md)：70 条编号，五项业务实质修改的阅读索引，以及流程选择和界面修改 | **摘要已整理**：核心条目补齐原方案、人的判断、产物变化及真实验证；普通“通过”保持批准性质，原始会话未附。历史规划复审记录保留，不仅凭计数认定评分。 |
| 9. retrospective.md | [项目最终复盘](../retrospective.md)、[Sprint 2 最终总结](sprint-2-review.md)、[实验 A](experiments/a/comparison.md) | **已整理**：包含最终度量、两人接力、人的实质修改、共同规则作用、实际问题及改进，回答规划收益/成本和实验 A 三个问题。未测工时/Token/费用保持未测，原始实验不回写；实验 B 按老师说明不执行。 |
| 10. README.md（交付入口） | [README](../README.md)：项目说明、成员身份与具体分工、AI 使用声明、九项产物导航和启动步骤 | **已整理**：组长雷龙（2601072172）、组员何欣阳（2601027173），具体职责和 Codex / GPT-6.1 Sol 声明已列出。按用户本轮明确说明，不列演示视频交付项。 |

## 4. 四项 NFR 的证据与缺口

四项最终证据已整理到[NFR 验证报告](verification/nfr-validation.md)，关联[23 条 FR/4 条 NFR 追溯矩阵](requirements-traceability.md)中的 55 个实际通过方法。原全量运行前端 197 项、后端 202 项未重复执行；本轮新增复现脚本的真实 Edge 12 组检查单独记录，不与原样本相加。

| NFR | 已有实际证据 | 尚需收口的范围 |
|---|---|---|
| NFR-01 名额与状态一致性 | [报名验证](verification/story-2-1.md)、[参加审核](verification/story-2-4.md)、[模式切换/队列](verification/story-3-5.md)、[容量](verification/story-3-6.md)、[取消](verification/story-3-7.md)、[本机独立验证](verification/epic-3-merge.md)：真实 MySQL 末席、锁顺序、队列优先、并发迁移和注入故障回滚；历史直接报名有 10 请求×3 轮、审核有 2 请求×3 轮，本机另有 2 请求抢 1 席 | **已索引，建议预算未执行**：[NFR-01](verification/nfr-validation.md#nfr-01)列出实际并发/回滚范围；A-6「50 并发、每模式 20 轮」尚未执行，也非课件指定数量，未把较小样本替代该规模。 |
| NFR-02 身份与资源隔离 | [账号/会话](verification/story-1-2.md)、[参加管理](verification/story-2-3.md)、[退出审核](verification/story-2-8.md)、[通知](verification/story-3-1.md)、[取消后边界](verification/story-3-7.md)：Session、CSRF、owner/participant/recipient、私密理由和未授权路径；本机通知越权标记返回 403 | **已索引**：[NFR-02](verification/nfr-validation.md#nfr-02)关联允许/拒绝路径及通过用例；范围内的验收不等于完整安全审计。 |
| NFR-03 状态持久性与可复现 | [历史与重报](verification/story-2-9.md)、[组员累计回归](epic-3-final-handoff.md)、[本机正常重启](verification/epic-3-merge.md)：应用/MySQL 正常重启后数据和已读保留，旧会话失效 | **正常重启已索引，最终干净检出仍缺记录**：[NFR-03](verification/nfr-validation.md#nfr-03)关联实际应用/MySQL 重启及本轮脚本复现。既有副本和早期干净检查不能代替最新版由另一成员初始化，见 G-06。 |
| NFR-04 变更与通知一致性 | [普通信息](verification/story-3-1.md)、[公告](verification/story-3-2.md)、[模式切换](verification/story-3-5.md)、[扩容](verification/story-3-6.md)、[取消](verification/story-3-7.md)：原成功名单快照、退出待审仍接收、新补录者不追收同次通知、重复与失败回滚、通知权限及已读 | **已索引并归档**：[NFR-04](verification/nfr-validation.md#nfr-04)按变更类型、原名单、重复和故障回滚列出通过测试，必要的脱敏日志、结果与截图已入库。 |

原独立运行保留于忽略目录 `.local/run/epic-3-local-check-20261211/`；已另将脱敏构建日志、202 条后端 testcase 导出、原浏览器结果/截图/成功脚本快照和前两次检查脚本失败记录保存为[最终证据包](verification/final-evidence-2026-12-11/README.md)。[SHA-256 清单](verification/final-evidence-2026-12-11/manifest.json)标明来源和变换；[复现入口](../scripts/verify-final-flows.mjs)使用新的输出目录，实际复现结果另存。未上传数据库、真实凭据或原 XML 环境属性；G-04 已整理。

## 5. 追溯抽查与实验 A

### 两条 FR 抽查入口

课件第 37 页按 FR→ADR→故事→测试抽查。下表给出实际入口；全体 FR/AC 的原规划覆盖见[规划终验](../_bmad-output/planning-artifacts/epics-final-validation-2026-12-04.md)。

| 需求 | 架构与故事 | 实现/测试及实际结果 |
|---|---|---|
| FR-23 报名模式切换与公平补录 | ADR-002/004/006/007；Story 3.5，AC-3.5-01/02/03/06 | [模式切换实施卡](../_bmad-output/implementation-artifacts/spec-3-5-registration-mode.md)、[ActivityInformationService](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)、[RegistrationQueue](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/RegistrationQueue.java)；[集成测试](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java)中的 `modeMigrationUsesOriginalNumericOrderAndOnlyNotifiesThePreviousRoster` 等；[3.5 结果](verification/story-3-5.md)，亦在本机 202 项全量中通过。 |
| FR-22 取消整场活动并保留历史 | ADR-002/003/006/007；Story 3.7，AC-3.7-02/04/05 | [取消实施卡](../_bmad-output/implementation-artifacts/spec-3-7-cancel-activity.md)、[ActivityInformationService](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)；同一[集成测试](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java)中的 `cancellationPreservesConfirmedHistoryAndClosesWaitingAndPendingExit`、`cancellationListGloballySortsCancelledActivitiesByPublicationTimeAndNumericId` 等；[3.7 结果](verification/story-3-7.md)及[独立验证](verification/epic-3-merge.md)。 |

上述两条抽查链保留为阅读样例；[最终矩阵](requirements-traceability.md)及[结构化索引](requirements-traceability.json)已覆盖全部 23 条 FR、4 条 NFR，关联 ADR、故事/代表 AC、实现、55 个实际通过方法及阶段报告。代表 AC 索引不等于本轮逐项重新执行了全部 164 组 AC。

### 实验 A 当前状态

**已执行，过程摘要和最终成本讨论已整理；原始会话未附。** [冻结方案](experiments/a/protocol.md)、[统一评审标准](experiments/a/evaluator-criteria.md)、[对照结果](experiments/a/comparison.md)、[X 指标](experiments/a/runs/x.json)、[Y 指标](experiments/a/runs/y.json)、源码/补丁与首评/返工证据均已入库。

- 用户确认 2026-12-06 本人同日、同宿主，全程使用 6.1 Sol / Extra High，Y→X，各 1 个实现聊天。模型和聊天数为用户报告，未自动识别。
- X 首评 1/1 通过，规则违反/ADR 冲突/首评后返工故事均为 0；Y 首评 0/1，通过一次返工完成，后三项各 1。Y 的两类冲突计数来自同一错误码根因，不算两个独立缺陷。
- 五项指标已有实测；原始聊天链接/导出未附，现有决策与评审记录按过程摘要提供，见 G-02。单样本、难度差异、顺序和既有代码惯例等局限已有说明。
- 第 34 页要求的五项指标差异、差异来源和规划投入判断已写入[项目最终复盘](../retrospective.md)第 5 节。单样本无法稳定外推 12 条故事的返工收益，全程 Token/费用/耗时未测，未补估为精确实测；X/Y 冻结指标和原始失败保持原样。

## 6. 材料整理状态与后续顺序

G-01 适用范围、G-02 决策摘要、G-03 迭代/项目复盘、G-04 NFR/追溯证据及 G-05 成员分工和模型声明均已整理；原始会话按未附记录。下一步为 G-06 最终版由另一成员干净检出并提供实际记录；课程口径和正式提交继续单列，A-6 建议规模未执行。

| 编号/优先级 | 需要补齐的材料 | 谁能提供或协助 | 完成判据 |
|---|---|---|---|
| G-01 / 已整理 | 软件适用对象、典型场景和范围 | 已按本次用户要求整理 | 产品简报与 PRD 说明发起者、参与者、匿名浏览者及电脑端小型校园活动范围；联系使用者和使用反馈任务已移除。 |
| G-02 / 摘要已整理，原始待补 | 关键人机决策的事实整理与可核查索引 | 已据当前沟通、文档与 Git 记录润色 | 五项明确业务修改及界面修改均有前后方案和验证链接；方案批准与实质修改分别归类。正文为过程摘要；原始会话导出/截图未附，需按实际来源补齐，不能用润色摘要冒充原始记录。 |
| G-03 / 已整理 | Sprint 2 最终收尾和课程项目最终复盘 | 已据现有沟通、Git 与验证记录整理 | [Sprint 2](sprint-2-review.md)记录 12 条交付、接力、验收和返工；[最终复盘](../retrospective.md)包含度量、规则作用、规划成本收益及实验 A 三个问题。当前计划摘要已更新，历史时点保留；没有代填全组会议或个人工时。 |
| G-04 / 已整理 | 最终 NFR/追溯索引与脱敏验证证据包 | 已据原实际运行及本轮脚本复现整理 | [4 项 NFR](verification/nfr-validation.md)、[23 FR/4 NFR 矩阵及 55 个通过方法](requirements-traceability.md)和[脱敏证据包](verification/final-evidence-2026-12-11/README.md)已入库；有来源、命令、范围及 SHA-256。保留原前两次脚本失败，新复现 12 组通过；不冒称补做 A-6 建议规模或 G-06 干净检出。 |
| G-05 / 已整理 | 两人分工与 AI 工具/模型声明 | 用户于 2026-12-11 提供，已写入 [README](../README.md#成员分工) | README 列明：组长雷龙（2601072172）负责 Epic 1、Epic 2 的设计与功能开发，以及需求、总体架构、环境、迭代、实验 A、最终检查集成和材料整理；组员何欣阳（2601027173）参与选题与需求整理、PRD 编写、总体架构及共同实现规则制定的讨论和设计；负责 Epic 3 的设计与功能开发。AI 使用声明按用户本轮要求简写为 Codex / GPT-6.1 Sol。 |
| G-06 / 提交前 | 最终版本由另一成员干净检出复现 | 另一成员实际执行，Codex 可准备步骤和记录格式 | 记录提交 SHA、全新目录、环境供应、README 命令、启动/验证结果及发现的问题；不依赖原工作副本未提交配置。 |
| G-07 / 待确认 | 两人组队的课程口径 | 由成员提供老师已有说明或向老师核实 | 保留实际两人分工，记录课件原定 3–4 人的例外说明；演示视频已按用户本轮要求移出待交清单。 |
| G-08 / 入口已具备，实际提交待记录 | 提交入口、最终版本和提交记录 | 仓库已核实公开且默认分支 main；由用户通过课程渠道提交 | README 已能直达九项产物；还需记录实际提交链接、版本、时间或回执。公开仓库及 push 成功不等于已向老师提交。 |

## 7. 不执行、待确认和未测事项

| 事项 | 当前处理 |
|---|---|
| 实验 B 及老师临时变更影响分析 | **不执行**，按老师最新说明；不把日常需求修订冒充实验 B，也不自行重分配原评分权重。 |
| 课堂汇报演示 | **不执行**，按老师补充说明。课件原四周课堂里程碑不作为本次补办课堂汇报的依据，仓库不声称已通过未记录的课堂验收。 |
| 实际两人、课件原定 3–4 人 | **待确认例外是否已获准**；保留实际两人事实，不补造组员。 |
| A-6 的 50 并发/每模式 20 轮 | **预算建议待确认，尚未执行该规模**，来源是本项目 PRD 假设，不是课件硬性请求数。 |
| 全程 Token、费用、精确人时 | **未测量**。可讨论有证据的返工和过程代价，不能从 Git 时间或测试耗时反推全程成本。 |
| 原 bmb 自定义工作流/智能体加分项 | **未作为本次交付目标**。课件称最多 5 分加分，不属于核心 BMad Method 必交范围，不因存在官方技能目录就声称本组完成自定义扩展。 |

## 8. 本轮更新范围

本轮以已推送的 main `74e41f05d51afb35a1d0a9c45c3fdcd00883c862` 复核材料。九项产物及 README、21 条 done 故事、164 个唯一 AC、23 条 FR/4 条 NFR、8 条 ADR、17 条共同规则和 70 条决策编号均与实际文件一致；最终证据包 21 个文件及复现入口的 SHA-256 校验通过，55 个引用方法可对应归档的后端通过结果。分工、学号和 Codex / GPT-6.1 Sol 声明按最新 README 核对；仓库公开性及 main 默认分支已通过 GitHub 元数据核实。

最终业务源码与原独立验证基线一致，因此保留原前端 197/后端 202及两轮分别记录的浏览器 12 组结果，不记作本轮新测试。更新当前缺口为最终干净检出、关键原始会话、组队说明及实际提交记录；未将较小并发样本当作完成 A-6 建议规模，未恢复演示视频或使用反馈待办。业务源码、实验 A 冻结记录、最终证据原文件和批准快照均未修改。
