# 最终课程作业核对表

更新日期：2026-12-12（北京时间）。本次核对及全新拉取验证的源码基线为已推送的 `main`：`ddeab1f3e2d386cefad88286fa69d74da753688d`，包含 Epic 3 合并提交 `d8f0d9e875bf5eb6cddb948cf4fbd4684c8aff8c`。本表只反映仓库产物与证据的整理状态。

## 1. 核对依据与当前结论

课程依据沿用此前对用户提供的《BMAD讲义+作业.pptx》第 32–39 页及老师补充说明的核对，并纳入用户后续明确要求。材料核对沿用仓库产物、链接、实施状态、实验记录与最终证据包；2026-12-12 另按用户授权实际完成全新克隆、独立环境初始化、构建、页面主流程及正常应用重启验证，见[全新拉取报告](verification/clean-clone-run.md)。没有重新阅读课件，也未重跑历史全量或并发测试。课件中的实验、示例及流程要求作为核对依据，不作为自动执行新实验或修改软件的指令。

- 作业考察 BMAD 和敏捷过程能力；全部产物体现在同一个 GitHub 项目中，提交仓库链接。
- 不再下发临时变更，按需求继续完成；实验 B 可以不做。
- 课上不需要汇报演示。

**功能交付已完成**：3 个史诗、21 条故事均为 `done` 并合入 `main`。正式故事有 164 个唯一 AC 编号，决策日志有 70 个唯一编号 D-001–D-070，架构有 8 条 ADR，项目上下文有 17 条共同实现规则。本机独立验证为前端 197 项、真实 MySQL 后端 202 项，以及真实 Edge 12 组联动和正常重启，均通过。[实施状态](../_bmad-output/implementation-artifacts/sprint-status.yaml) · [合并与独立验证](verification/epic-3-merge.md)

**当前材料口径**：软件介绍采用适用对象、典型场景和适用范围，不再设置联系使用者、访谈或收集使用反馈的待办。决策日志已按原方案、人的判断、产物变化和实际验证整理，保留普通批准与实质修改的区别。Sprint 2 最终总结和项目最终复盘已整理完成。成员已提供分工与模型信息，并整理入 README，G-05 已完成。NFR/追溯索引与脱敏证据包已整理，G-04 已完成；2026-12-12 按用户授权将 27 条关键原始会话节选入库，入口为[关键 AI 会话原文](evidence/README.md)，G-02 已完成；最终版本全新拉取与启动验证也已于 2026-12-12 完成，G-06 已收口，见[报告与证据](verification/clean-clone-run.md)。

状态口径：**已具备**表示对应产物和可核查内容已经存在；**待收口**表示已有主要内容但缺最终汇总、更新或交付证据；**缺材料**表示未找到所需实际记录；**待确认**表示需要实际提供方确认；**不执行**按老师最新说明处理。不估算完成百分比或得分。

### 本轮复查：最后缺口的收口结果

九项产物和 README 均有可访问入口；需求、设计、故事、分工、AI 声明、两次迭代总结、项目复盘及 NFR/追溯证据已具备。GitHub 仓库已核实为公开，默认分支为 main。原始会话关键节选已入库；最后保留的 G-06 已按本轮用户授权，由 Codex 在 `K:\demo\campus-event-signup` 全新拉取并实际验证通过。执行人如实记录为 Codex，不表述为另一成员亲自操作：

| 优先级 / 编号 | 尚需补齐 | 具体内容 |
|---|---|---|
| 已完成 / G-06 | 最终版本全新拉取与启动验证记录 | 2026-12-12 从 GitHub 重新克隆提交 `ddeab1f` 到 `K:\demo\campus-event-signup`，新下载工具并生成随机配置、初始化真实 MySQL、构建和启动；真实 Edge 注册登录、创建发布、报名及正常应用重启验证通过。[完整报告与证据](verification/clean-clone-run.md)。 |

A-6 的“50 并发、每模式 20 轮”已于 2026-12-12 实际完成，另有 19 项交错复验通过，见[并发报告](verification/concurrency-2026-12-12/README.md)。该数量来自项目验证预算，不是课件硬性数量；G-06 全新拉取验证也已完成，见[报告](verification/clean-clone-run.md)。演示视频、实验 B、课堂汇报及联系使用者/收集反馈任务均不列为待补材料。

补充交付：已整理 [readMe Word 说明](../readMe.docx)，包含两位成员名单与分工、与 BMAD 智能体交互的实际过程，以及最终项目文件结构与阅读入口。

## 2. 选题与过程要求

2026-12-11 按发起人本次要求调整展示内容：只说明软件适用对象和范围，删除联系和使用反馈任务；未将这次材料调整表述为已开展调研或得到使用者认可。课件来源与本次材料口径分别说明。

| 要求与课件来源 | 现有证据 | 当前状态及缺口 |
|---|---|---|
| 软件适用对象与范围（按本次材料要求整理；目标用户依据第 32 页） | [产品简报](../_bmad-output/planning-artifacts/product-brief.md)、[PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md) | **已整理**：面向班级/社团活动发起者、参与者和匿名浏览者；用于电脑端小型校园活动发布、限额报名、审核、退出、名单、变更与通知。范围边界已列明，G-01 已完成材料调整。 |
| 至少 3 个史诗、12 个故事；至少 2 条可测 NFR；至少 1 个并发/一致性风险（第 32–33 页） | 3 个史诗、21 条故事、164 组 AC；PRD 有 FR-01–FR-23、NFR-01–NFR-04；有末席、队列、通知与状态回滚证据 | **已具备**：原先“Epic 3 backlog”“队列/通知尚未实现”均已过时；最终 NFR 交付口径见第 4 节。 |
| 说明规划深度及理由（第 34 页、规划材料） | [PRD 第 8 节](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md)、[实验 A 方案](experiments/a/protocol.md)、[项目最终复盘](../retrospective.md) | **已整理**：规划路径、共同规则的实际作用及规划成本收益判断均有说明；实验 A 差异、来源和“12 条故事”的外推局限见最终复盘第 5 节。 |
| 两次冲刺、真实状态流转和多次提交（第 32、33、37–39 页） | [冲刺计划与实际进展](sprint-plan.md)、[Sprint 1](sprint-1-review.md)、[Sprint 2 最终总结](sprint-2-review.md)、[实施状态](../_bmad-output/implementation-artifacts/sprint-status.yaml)与 Git 历史 | **已整理**：两次功能增量分别为 9 条和 12 条故事，全部合入 main；总结记录接力、验收、返工及最终集成。原建议日期和实际增量日期分开，未补写未记录的会议或工时。 |
| 决策体现人的判断，保留取舍和事后验证（第 36–37 页） | [决策日志](../decision-log.md)的实质修改索引及对应编号 | **摘要已整理**：70 条记录按实际性质保留。D-003、D-007–D-010 五项已有明确的原方案、人的修改、需求/架构关联和实现验证；D-061 另展示界面修改。采纳、批准、实质修改和验收分别归类，G-02 已增加可核查索引。 |
| AI 过程记录与来源说明（第 32、39 页） | [决策摘要](../decision-log.md)、[实验 A](experiments/a/comparison.md)、既有评审/修改记录 | **摘要与关键原文均已入库**：[原文索引](evidence/README.md)保留来源会话、记录行号及哈希，27 条可见消息与源日志逐条核对。原文未润色；不含系统指令、内部推理或工具执行输出，完整源日志不上传。 |

## 3. 十类必交产物逐项核对

以下目录遵循课件第 33 页允许的 `_bmad-output/` 结构；文件名以仓库实际路径为准，不因根目录没有同名副本判定缺失。

| 产物 | 实际入口与已具备内容 | 状态与剩余事项 |
|---|---|---|
| 1. product-brief.md | [产品简报](../_bmad-output/planning-artifacts/product-brief.md)：产品目标、适用对象、典型场景、成功度量与范围边界 | **已整理**：改为当前适用范围说明，移除联系、访谈和使用反馈任务；不声称已经完成外部使用验证。 |
| 2. PRD.md | [PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md)：23 条编号 FR、4 条 NFR、范围和关键决定 | **已具备**需求基线；A-6 预算已按 50 请求×20 轮/模式及实际交错范围验证，详见[并发证据](verification/concurrency-2026-12-12/README.md)，不改变课件要求或业务需求。 |
| 3. architecture.md 与 ADR | [架构入口](../_bmad-output/planning-artifacts/architecture.md)、[Spine](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/ARCHITECTURE-SPINE.md)、[8 条 ADR](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md) | **已具备**正式基线，各 ADR 包含备选方案、否决理由、代价和验证计划。实施后的证据见[最终追溯矩阵](requirements-traceability.md)，不覆盖历史规划时点。 |
| 4. epics.md 与故事卡 | [正式故事](../_bmad-output/planning-artifacts/epics.md)、[规划终验](../_bmad-output/planning-artifacts/epics-final-validation-2026-12-04.md)、[实施卡目录](../_bmad-output/implementation-artifacts/) | **已具备**3 个史诗、21 条故事和 164 个唯一 AC；所有故事已实现。164 组 AC 不等于 164 个自动化测试，不能混用计数。 |
| 5. project-context.md | [共同规则](../project-context.md)、[AGENTS.md](../AGENTS.md)、构建清单及锁文件 | **已具备**技术栈/版本和 PC-01–PC-17，超过课件要求的 8 条；已精简为技术栈、固定版本与共同实现规则，阶段进度另见实施状态和交接记录。 |
| 6. sprint-status.yaml | [状态文件](../_bmad-output/implementation-artifacts/sprint-status.yaml)、Git 历史及[两次冲刺总结](sprint-2-review.md) | **已具备**版本化和阶段变更，21 条故事 done。课程 Sprint/项目总结已形成；本次没有据此批量修改史诗专用 retrospective 的 optional 键。 |
| 7. 源码与测试 | [后端](../backend/)、[前端](../frontend/)、[运行脚本](../scripts/)、[最新验证](verification/epic-3-merge.md) | **已整理**：完整功能与历史全量测试已有证据；[NFR 报告](verification/nfr-validation.md)、[需求追溯](requirements-traceability.md)与[脱敏证据包](verification/final-evidence-2026-12-11/README.md)已整理；本轮由 Codex 按用户授权补齐最终版全新克隆、构建、启动和实际页面操作记录，见[G-06 报告](verification/clean-clone-run.md)。 |
| 8. decision-log.md | [日志](../decision-log.md)：70 条编号，五项业务实质修改的阅读索引，以及流程选择和界面修改 | **摘要已整理**：核心条目补齐原方案、人的判断、产物变化及真实验证；普通“通过”保持批准性质；关键原始节选已入库，可从日志末尾跳转至原文索引。历史规划复审记录保留，不仅凭计数认定评分。 |
| 9. retrospective.md | [项目最终复盘](../retrospective.md)、[Sprint 2 最终总结](sprint-2-review.md)、[实验 A](experiments/a/comparison.md) | **已整理**：包含最终度量、两人接力、人的实质修改、共同规则作用、实际问题及改进，回答规划收益/成本和实验 A 三个问题。未测工时/Token/费用保持未测，原始实验不回写；实验 B 按老师说明不执行。 |
| 10. README.md（交付入口） | [README](../README.md)：项目说明、成员身份与具体分工、AI 使用声明、九项产物导航和启动步骤 | **已整理**：组长雷龙（2601072172）、组员何欣阳（2601027173），具体职责和 Codex / GPT-6.1 Sol 声明已列出。按用户本轮明确说明，不列演示视频交付项。 |

## 4. 四项 NFR 的证据与缺口

四项最终证据已整理到[NFR 验证报告](verification/nfr-validation.md)，关联[23 条 FR/4 条 NFR 追溯矩阵](requirements-traceability.md)中的 55 个实际通过方法。原全量运行前端 197 项、后端 202 项未重复执行；12 月 11 日浏览器复现的真实 Edge 12 组检查单独记录，不与原样本相加。

| NFR | 已有实际证据 | 尚需收口的范围 |
|---|---|---|
| NFR-01 名额与状态一致性 | [报名验证](verification/story-2-1.md)、[参加审核](verification/story-2-4.md)、[模式切换/队列](verification/story-3-5.md)、[容量](verification/story-3-6.md)、[取消](verification/story-3-7.md)、[本机独立验证](verification/epic-3-merge.md)：真实 MySQL 末席、锁顺序、队列优先、并发迁移和注入故障回滚；历史直接报名有 10 请求×3 轮、审核有 2 请求×3 轮，本机另有 2 请求抢 1 席 | **规模已实测通过**：[新增并发报告](verification/concurrency-2026-12-12/README.md)保存 40 轮、2,000 条竞争请求和 19 项交错复验。每轮 1 成功、49 满额，原两名成功者保留、总人数 3/容量 3，0 意外响应、0 重复成功槽位；交错场景按各测试定义的并发度执行。 |
| NFR-02 身份与资源隔离 | [账号/会话](verification/story-1-2.md)、[参加管理](verification/story-2-3.md)、[退出审核](verification/story-2-8.md)、[通知](verification/story-3-1.md)、[取消后边界](verification/story-3-7.md)：Session、CSRF、owner/participant/recipient、私密理由和未授权路径；本机通知越权标记返回 403 | **已索引**：[NFR-02](verification/nfr-validation.md#nfr-02)关联允许/拒绝路径及通过用例；范围内的验收不等于完整安全审计。 |
| NFR-03 状态持久性与可复现 | [历史与重报](verification/story-2-9.md)、[组员累计回归](epic-3-final-handoff.md)、[本机正常重启](verification/epic-3-merge.md)：应用/MySQL 正常重启后数据和已读保留，旧会话失效 | **正常重启与全新拉取均有记录**：[NFR-03](verification/nfr-validation.md#nfr-03)保留历史应用/MySQL 重启证据；本轮另按用户授权，由 Codex 完成指定提交在新目录的独立初始化、构建和页面主流程，以及正常应用重启后的账号/报名持久化，见[G-06 报告](verification/clean-clone-run.md)。本次未重启 MySQL 进程。 |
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

**已执行，过程摘要和最终成本讨论已整理；X/Y 原始任务、报告与确认片段已另行入库，见[原文索引](evidence/README.md)。** [冻结方案](experiments/a/protocol.md)、[统一评审标准](experiments/a/evaluator-criteria.md)、[对照结果](experiments/a/comparison.md)、[X 指标](experiments/a/runs/x.json)、[Y 指标](experiments/a/runs/y.json)、源码/补丁与首评/返工证据均已入库。

- 用户确认 2026-12-06 本人同日、同宿主，全程使用 6.1 Sol / Extra High，Y→X，各 1 个实现聊天。模型和聊天数为用户报告，未自动识别。
- X 首评 1/1 通过，规则违反/ADR 冲突/首评后返工故事均为 0；Y 首评 0/1，通过一次返工完成，后三项各 1。Y 的两类冲突计数来自同一错误码根因，不算两个独立缺陷。
- 五项指标已有实测；本轮另将真实日志中的 X/Y 关键原文入库，见[原文索引](evidence/README.md)及 G-02。单样本、难度差异、顺序和既有代码惯例等局限已有说明。
- 第 34 页要求的五项指标差异、差异来源和规划投入判断已写入[项目最终复盘](../retrospective.md)第 5 节。单样本无法稳定外推 12 条故事的返工收益，全程 Token/费用/耗时未测，未补估为精确实测；X/Y 冻结指标和原始失败保持原样。

## 6. 材料整理状态与后续顺序

G-01 适用范围、G-02 决策摘要、G-03 迭代/项目复盘、G-04 NFR/追溯证据及 G-05 成员分工和模型声明均已整理。关键原始会话节选已按用户授权入库，G-02 已完成；G-06 最终版全新拉取验证已按本轮用户授权由 Codex 实际执行并通过，见[报告](verification/clean-clone-run.md)；不署名为组员人工操作。A-6 末席预算及 19 项交错复验已通过，见[并发证据](verification/concurrency-2026-12-12/README.md)。

| 编号/优先级 | 需要补齐的材料 | 谁能提供或协助 | 完成判据 |
|---|---|---|---|
| G-01 / 已整理 | 软件适用对象、典型场景和范围 | 已按本次用户要求整理 | 产品简报与 PRD 说明发起者、参与者、匿名浏览者及电脑端小型校园活动范围；联系使用者和使用反馈任务已移除。 |
| G-02 / 已整理并入库 | 关键人机决策的事实整理与可核查索引 | 已据当前沟通、文档与 Git 记录润色 | 五项明确业务修改及界面修改均有前后方案和验证链接；方案批准与实质修改分别归类。摘要保持整理稿性质；已按用户确认保留三份会话中的 27 条可见原文，四份阅读稿及逐条记录/哈希清单已入库，见[原文索引](evidence/README.md)。完整日志不上传，原文与摘要分开。 |
| G-03 / 已整理 | Sprint 2 最终收尾和课程项目最终复盘 | 已据现有沟通、Git 与验证记录整理 | [Sprint 2](sprint-2-review.md)记录 12 条交付、接力、验收和返工；[最终复盘](../retrospective.md)包含度量、规则作用、规划成本收益及实验 A 三个问题。当前计划摘要已更新，历史时点保留；没有代填全组会议或个人工时。 |
| G-04 / 已整理 | 最终 NFR/追溯索引与脱敏验证证据包 | 已据原实际运行及本轮脚本复现整理 | [4 项 NFR](verification/nfr-validation.md)、[23 FR/4 NFR 矩阵及 55 个通过方法](requirements-traceability.md)和[脱敏证据包](verification/final-evidence-2026-12-11/README.md)已入库；有来源、命令、范围及 SHA-256。保留原前两次脚本失败，新复现 12 组通过；A-6 规模另于 12 月 12 日实际补验；G-06 全新拉取验证已完成，见[报告](verification/clean-clone-run.md)。 |
| G-05 / 已整理 | 两人分工与 AI 工具/模型声明 | 用户于 2026-12-11 提供，已写入 [README](../README.md#成员分工) | README 列明：组长雷龙（2601072172）负责 Epic 1、Epic 2 的设计与功能开发，以及需求、总体架构、环境、迭代、实验 A、最终检查集成和材料整理；组员何欣阳（2601027173）参与选题与需求整理、PRD 编写、总体架构及共同实现规则制定的讨论和设计；负责 Epic 3 的设计与功能开发。AI 使用声明按用户本轮要求简写为 Codex / GPT-6.1 Sol。 |
| **G-06 / 已完成** | 最终版本全新拉取与启动验证 | **Codex**，按用户本轮明确授权实际操作，不冒写成员人工执行 | 源码基线 `ddeab1f3e2d386cefad88286fa69d74da753688d`；全新目录 `K:\demo\campus-event-signup`；新生成配置和真实 MySQL；独立构建 `BUILD SUCCESS`、启动 HTTP 200、真实 Edge 注册登录/创建发布/报名及正常重启持久化通过。报告记录环境、命令、范围及问题，并链接日志和截图：[clean-clone-run.md](verification/clean-clone-run.md)。两轮取证脚本失败记录保留，未改业务源码。 |

## 7. 不执行、待确认和未测事项

| 事项 | 当前处理 |
|---|---|
| 实验 B 及老师临时变更影响分析 | **不执行**，按老师最新说明；不把日常需求修订冒充实验 B，也不自行重分配原评分权重。 |
| 课堂汇报演示 | **不执行**，按老师补充说明。课件原四周课堂里程碑不作为本次补办课堂汇报的依据，仓库不声称已通过未记录的课堂验收。 |
| 全程 Token、费用、精确人时 | **未测量**。可讨论有证据的返工和过程代价，不能从 Git 时间或测试耗时反推全程成本。 |
| 原 bmb 自定义工作流/智能体加分项 | **未作为本次交付目标**。课件称最多 5 分加分，不属于核心 BMad Method 必交范围，不因存在官方技能目录就声称本组完成自定义扩展。 |

## 8. 本轮更新范围

2026-12-12 用户授权将已确认的关键会话节选上传 main。沿用现有 docs/evidence 目录，保留原来的首页、四份阅读稿、逐条 JSONL 和来源校验清单；共 27 条可见消息，原文正文不改写，只更新发布状态及链接。decision-log.md 末尾仅增加“部分原始会话日志”标题和跳转入口，不再附长篇原文。

G-02 已完成原始节选归档，相关当前说明同步更新；G-06 最终版本全新拉取验证已在本轮用户明确授权后实际执行，执行人为 Codex，见[报告](verification/clean-clone-run.md)。A-6 末席预算及 19 项交错复验已通过，见[并发证据](verification/concurrency-2026-12-12/README.md)。业务源码、实验 A 冻结指标和已有测试证据不变，原文归档部分只核对来源、敏感信息及链接；本轮另完成下述全新拉取验证，不重复历史全量业务测试。

2026-12-12 并发补验：真实 MySQL 上两模式各 20 轮，每轮 50 请求竞争最后 1 席，合计 2,000 条竞争请求；另有 19 项现有交错方法专项复验。全部通过，开发库核心条数未变，测试应用/MySQL 正常停止。首轮检查器误读名单字段的失败记录及修正保留；未改业务代码，也不把专项数量与旧 197/202 全量相加。

2026-12-12 全新拉取补验：由 Codex 按用户本轮授权，在 `K:\demo\campus-event-signup` 从 GitHub 克隆 `ddeab1f`，未复制旧 `.local`、数据库、依赖目录或构建产物。按 README 新下载锁定工具、随机生成配置并初始化 MySQL，构建和启动成功；最终真实 Edge 15 项检查通过，包含注册登录、创建发布、报名、名单和正常应用重启。完整报告、构建/启动日志、截图、两轮取证脚本失败及修正、范围边界见[clean-clone-run.md](verification/clean-clone-run.md)。G-06 已完成，服务保持运行；本次没有重新执行历史 197/202 全量或并发测试；账号操作脚本仅留本地忽略目录，公开证据只包含报告、日志、结果及截图。
