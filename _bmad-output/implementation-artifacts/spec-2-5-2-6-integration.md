---
title: 整合实验 A 的撤回与自由退出
type: feature
created: 2026-12-06
status: done
route: inline-lightweight
baseline_commit: 475cb186c989bcf86f13c3bda27fbbc2a85e9e8b
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="沿用已批准Story2.5/2.6及用户继续指令，D-060免重复确认">
## Intent

把已分别评审的X撤回与Y自由退出合为同一可运行版本；保存独立实验结果，再处理共享实现冲突，不重新开展需求访谈。

## Boundaries & Constraints

当前PENDING在开始前本人撤回；当前CONFIRMED仅FREE且开始前本人退出。截止后均可处理；撤回不释放名额，退出仅释放一次。继续使用活动根锁、READ_COMMITTED、数据库UTC取时/最终回滚、原键回执、Session/CSRF、私人投影。原17条PC和正式2.5八组/2.6九组AC不变，未来候补/受限退出/重报/通知不实现。

X/Y独立目录与原始首评/返工记录保持不变。根项目原V1–V5不改；采用V6撤回列、V7退出列，隔离实验数据库不得接入根项目。仅追加列，不删除数据。此编号映射只用于新的共同迁移序列，不重写两条件的V6。

## I/O & Edge-Case Matrix

| Given | When | Then |
|---|---|---|
| 当前待审或成功资格 | 读取本人页 | 分别只提供撤回或合法自由退出，终态保留不同结果/时点 |
| 相同actor/key已完成另一种命令 | 提交撤回/退出 | 409幂等冲突，无第二次业务变化；原操作仍可重放 |
| 根数据库已到V5 | 首次启动整合版本 | 追加V6/V7，旧业务和原迁移不被清空/改写 |
| 两项独立结果均保存 | 完整回归及真实页面/正常重启 | 两路径及原报名/审核真实有效；不把实验首评结果改为集成结果 |

</frozen-after-approval>

## Code Map

- `backend/.../ParticipationWithdrawalService.java`及controller：复用X已评审实现。
- `backend/.../ParticipationExitService.java`及controller：复用Y修复版，错误码EXIT_REVIEW_REQUIRED。
- `EnrollmentService.java`、`ParticipationManagementReader.java`：同一SQL兼容withdrawnAt/exitedAt，保留canExit。
- `frontend/src/components/ParticipationPanel.vue`：合并两操作、原请求重试、终态展示及账户隔离；复用两份API和既有样式。
- `backend/src/main/resources/db/migration/`：V6撤回、V7退出；不触碰共享旧迁移。
- `docs/experiments/a/`：原始快照、X首评、对照结果；`docs/verification/story-2-5-2-6.md`记录集成验证。

## Tasks & Acceptance

- [x] 保存X首评及对照指标，独立目录不改。
- [x] 导入源码，合并共享DTO/页面/安全入口/严格字段断言，更新共同契约。
- [x] 验证混合命令幂等隔离及同页状态切换，执行一次最终完整Test/build。
- [x] 真实Edge两项流程与正常重启，一次集中静态评审，整理证据并提交开发分支及PR。

Given已有独立证据，when整合后运行两故事所有适用AC，then撤回/退出各保留其规则，共享字段不遗漏，原功能回归通过；完整NFR与真实使用者反馈不由测试代填。

## Implementation Notes

用户已授权继续；无新增业务待决问题。按D-060主代理实施、一次集中评审。原始X为089c033，Y修复源码为0079d7c、记录74b32c6；均先保存完整版本标识及哈希。开发分支供评审，不自动合并main。

## Review Triage Log

一次集中只读评审未发现确定新增缺陷；无patch、defer或重新派发。

## Verification

一次scripts/app.ps1 -Action Test；真实MySQL独立测试库。真实Edge运行withdrawal/exit验证，正常应用与数据库重启。明确区分独立实验结果、集成测试、用户试用与完整课程验收。

阶段验证：完整Test首次执行通过（前端129、真实MySQL后端112、Vue/Maven构建）；两份真实Edge验证均通过并正常重启，尚待集中静态评审及GitHub提交。

集中静态评审未发现确定缺陷；用户实际试用反馈两项符合预期。代码已完成，故事保持review待PR合入；原始聊天归档、完整NFR及真实班级/社团使用者仍待补。
