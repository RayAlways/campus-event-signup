# 课程作业要求核对表

依据为用户提供的课程讲义第 32–39 页及用户转述的老师补充说明。发生冲突时按最新明确说明处理；未说明的事项不自行视作取消。

## 最新说明

- 全部产物放入一个 GitHub 项目，截止日前提交仓库链接。
- 不再下发临时变更，继续按需求推进。
- 实验 B 可以不做。
- 课上不需要汇报演示。
- 用户确认实际团队为 2 人，截止日为 2026 年 12 月 9 日，发起人熟悉 Java。

## Epic 3 最终开发核对

2026-12-10，累计功能分支已完成 Epic 3 七条故事的开发、逐故事人工验收和独立分支交付。整体回归前端 197 项、真实 MySQL 后端 202 项、构建、真实 Edge 跨故事流程及正常重启均通过。逐故事记录覆盖本史诗全部 40 组 AC。项目决策日志有 69 条编号记录，Epic 3 的实质人工修改为规划 7 轮、开发 2 轮，前期索引单独保留。主分支合并、原始会话脱敏归档、外部实际使用者反馈和 A-6 建议规模仍待下一步处理。[最终开发交接](epic-3-final-handoff.md) [启动提示词](codex-startup-prompt-after-epic-3.md)

## Epic 2 交接时的历史完成度

| 要求 | 对应产物或证据 | 当前状态 |
|---|---|---|
| 真实小问题与明确使用者 | 产品简报、需求沟通与试用记录 | 领域已选，具体使用者尚未联系 |
| 产品简报包含目标用户、成功度量与范围边界 | product-brief.md | 已有初稿，业务假设待验证 |
| 说明规划深度及选择理由 | PRD 第 8 节 | 已说明完整方案设计路径及两人规模裁剪，后续按实际过程执行 |
| 功能需求编号、至少 2 条可测非功能需求 | [PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md) | 已形成当前基线，23 条 FR、4 条 NFR；少量保留项在故事及测试计划前复核；软件尚未完整实现验证 |
| 至少 1 个并发或一致性风险点 | PRD、架构与并发测试 | 活动根锁/共享事务、末席竞争和同SQL快照已实际验证；队列/通知与完整NFR仍待实现/验证 |
| 至少 5 条架构决策，每条包含被否决的备选方案及理由 | [架构说明](../_bmad-output/planning-artifacts/architecture.md)、[ADR](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md) | 已有 8 条初稿，均含备选、理由、代价和验证计划；高层组合与故事采用约定已确认，架构/SPINE 与本轮契约已由 D-052 确认定稿，已实现阶段的运行证据见Story1.1–2.4，其余机制待相应故事 |
| 至少 3 个史诗、12 个故事，可测试的验收标准 | [epics.md](../_bmad-output/planning-artifacts/epics.md)、[最终验证](../_bmad-output/planning-artifacts/epics-final-validation-2026-12-04.md)与批准快照 | 3 个史诗、21 条规范/164 组 AC 已批准；Step 04 检查通过，D-048 确认工作流完成、epics.md 定稿为 final，Epic1/2共14条故事已合并main并done（含PR #7），另7条Epic3 backlog |
| 技术栈版本与至少 8 条具体实现规则 | [project-context.md](../project-context.md)及[开发准备记录](development-preparation-2026-12-04.md) | 17条共同规则及技术种子已定稿；AGENTS.md已按D-052创建，K盘工具/数据库环境与脚本已验证，main已包含2.7–2.9，172与148业务测试、补充路由专项、构建、真实浏览器及正常重启通过；main历史验证记录保留 |
| 两个冲刺，状态持续更新，多次真实提交 | [冲刺计划](sprint-plan.md)、[sprint-status.yaml](../_bmad-output/implementation-artifacts/sprint-status.yaml)与 Git 历史 | Sprint1于12月5日实际开始；Story1.1–1.5及2.1已实现、评审、验证并合并main、标done，最新阶段见[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)；Epic1全部故事完成；Story2.2–2.4已通过[PR #5](https://github.com/RayAlways/campus-event-signup/pull/5)合并并done，用户试用通过，Sprint1评审/技术小结已记录；Sprint2本轮整合2.5/2.6及用户试用已记录，已通过PR #6合入，见[Sprint2评审](sprint-2-review.md)；2.7–2.9已通过PR #7合入main，Epic2全部done，另7条Epic3 backlog |
| 源码可按 README 运行，每条 NFR 有测试证据 | 源码、测试、结果记录 | Story1.1/1.2历史干净源码复现通过；当前含Story2.4的完整Test前端104/后端88、真实通过/拒绝/理由隐私/未知恢复与重启通过；审核最后一席2×3、原管理快照与报名回归通过；末席实测10×3每轮唯一成功，完整50×20/NFR未执行；本批2.5/2.6整合129/112及真实Edge/重启通过，见[整合验证](verification/story-2-5-2-6.md)；Story2.7本批142/125及真实页面/重启通过，见[证据](verification/story-2-7.md)；2.9最终172/148、真实六条重报来源与正常重启通过，见[2.9证据](verification/story-2-9.md)及[Epic2覆盖](epic-2-implementation-check.md)；全项目与每条NFR完整证据仍待完成 |
| 需求、ADR、故事、测试之间可追溯 | 编号引用、最终验证报告与实际测试记录 | FR/NFR→AD/ADR→故事/AC 的规划追溯已核对；已实现故事已有AC→实际测试/结果引用；未实现及完整NFR继续补齐 |
| 至少 15 条决策，至少 5 条否决或实质修改 AI 输出 | decision-log.md 与原始会话证据 | 62 条真实决定；原 D-003/D-007 至 D-010 五条与 Epic 3 七次复审修改分别索引；流程恢复/批准不计实质修改，原始证据仍待保存，软件效果待验证 |
| 实验 A，对照可比、控制条件、相同评审标准 | [执行方案](experiments/a/protocol.md)、[复盘](../retrospective.md) | 同基线Y→X已实际执行，操作者/日期/模型用户确认；原始快照、统一首评及Y返工留存，见[对照报告](experiments/a/comparison.md)；原始聊天归档仍待补 |
| 实验 A 五项指标及可信结论，说明局限 | [对照报告](experiments/a/comparison.md)、[X记录](experiments/a/runs/x.json)、[Y记录](experiments/a/runs/y.json) | 五项实测已填：聊天各1，X首评1/1、Y0/1；Y同一根因的规则/ADR冲突各1、返工1，X各0；单样本/难度与顺序等限制保留，未测成本仍null |
| 度量与复盘：规划成本收益、项目规则作用与改进 | [retrospective.md](../retrospective.md) | Sprint1技术事实、用户反馈和改进已记录；实验结果与Sprint2用户试用已记录；完整成本度量和课程最终复盘待完成 |
| 启动步骤、分工、AI 工具与模型版本声明 | README.md | 实际启动/验证入口已记录；用户与Codex顺序实施，未预填组员贡献；12月6日实验模型按用户报告6.1 Sol / Extra High，过去阶段版本不倒填 |
| 关键 AI 会话记录 | 匿名化导出或截图 | 待保存原始证据 |
| GitHub 仓库链接与老师访问权限 | [RayAlways/campus-event-signup](https://github.com/RayAlways/campus-event-signup) | 已创建公开仓库，老师可直接访问 |

## 不执行与待核实事项

实验 B 和课堂汇报演示按老师最新说明不执行。实验 B 取消后的评分调整尚未说明，不自行重分配原评分表。

课件原定 3–4 人组队，与实际两人存在差异，需要核实人数是否获准调整。课件原列演示录屏，最新说明仅明确无需课上汇报演示，录屏是否仍需提交尚未单独说明。

## 实验 A 记录口径

从项目中选择难度相当的故事 X 和 Y，并解释可比性。X 使用 PRD、架构、ADR、项目规则与故事卡；Y 使用干净会话，只描述需求而不提供上游产物。按课件要求保持同一操作者、同一天、同一宿主与模型，采用相同代码评审标准。

五项指标为会话轮数、代码评审首轮通过率、违反项目规则的次数、与 ADR 冲突的实现次数、返工故事数。课件度量表将首项解释为从开始到 done 开了几次对话；实施前应记录统一口径，并可另外保存会话内往返数。只有一个故事时，通过率与返工故事数的取值有限，应在报告中说明，不夸大差异。

另建议记录规划、实现、评审与返工耗时，用于讨论成本收益。样本量小、没有随机化，以及先做任务带来的熟悉效应等限制应如实说明；不为得到正结果改变评审标准。
