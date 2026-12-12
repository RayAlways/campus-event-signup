# 最终需求追溯矩阵

更新日期：2026-12-11。覆盖 PRD 的 23 条 FR、4 条 NFR，关联已批准 ADR、故事/AC、实际源码及 12 月 11 日全量运行通过的后端测试。表内测试为代表性入口，全部 202 条实际结果另见[脱敏用例导出](verification/final-evidence-2026-12-11/backend-cases.json)，前端 197 项结果见[完整运行日志](verification/final-evidence-2026-12-11/full-test.redacted.txt)。

功能源码验证基线为 `5887dd6`；当前 `main` 的 backend/frontend 与该基线一致。12 月 11 日整理未重新执行整套业务测试；12 月 12 日另完成 19 项既有方法的专项复验及 40 轮末席竞争，均按独立运行记录，不累计为新全量覆盖。新增浏览器复现入口使用单独目录，其本次实际运行与原始运行分别保存。范围和未完成条件见[NFR 验证报告](verification/nfr-validation.md)。

## 1. FR → ADR → 故事/AC → 实现 → 实测

每行列出代表 AC；正式规划的全量 FR/AC 对应见[规划终验](../_bmad-output/planning-artifacts/epics-final-validation-2026-12-04.md)。测试编号链接到本页方法清单，方法声明和通过记录均已逐项核对。

| 需求 | 架构 | 故事 / 代表 AC | 实现入口 | 实际通过的代表测试 | 阶段结果 |
|---|---|---|---|---|---|
| [FR-01 注册与登录](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-01-注册与登录) | [ADR-001](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-001-vuespring-bootmysql-的分层单体) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-008](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-008-迁移管理同源打包和真实-mysql-验证) | 1.1 / 1.2<br>AC-1.1-02、AC-1.1-03、AC-1.2-01、AC-1.2-02 | [RegistrationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/identity/RegistrationService.java)<br>[AuthController.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/web/AuthController.java)<br>[SecurityConfiguration.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/web/SecurityConfiguration.java) | [T-01](#t-01) / [T-02](#t-02) | [story-1-1](../docs/verification/story-1-1.md) / [story-1-2](../docs/verification/story-1-2.md) |
| [FR-02 退出登录](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-02-退出登录) | [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) | 1.2<br>AC-1.2-05、AC-1.2-06 | [AuthController.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/web/AuthController.java)<br>[SecurityConfiguration.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/web/SecurityConfiguration.java) | [T-03](#t-03) / [T-04](#t-04) | [story-1-2](../docs/verification/story-1-2.md) |
| [FR-03 创建与修改草稿](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-03-创建与修改草稿) | [ADR-001](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-001-vuespring-bootmysql-的分层单体) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) / [ADR-008](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-008-迁移管理同源打包和真实-mysql-验证) | 1.3<br>AC-1.3-01、AC-1.3-02、AC-1.3-09 | [DraftService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/DraftService.java) | [T-05](#t-05) / [T-06](#t-06) | [story-1-3](../docs/verification/story-1-3.md) |
| [FR-04 发布及报名模式](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-04-发布及报名模式) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 1.4 / 3.5<br>AC-1.4-01、AC-1.4-04、AC-1.4-07、AC-3.5-01、AC-3.5-02 | [PublishService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/PublishService.java)<br>[ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[RegistrationQueue.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/RegistrationQueue.java) | [T-07](#t-07) / [T-08](#t-08) | [story-1-4](../docs/verification/story-1-4.md) / [story-3-5](../docs/verification/story-3-5.md) |
| [FR-05 活动列表与详情](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-05-活动列表与详情) | [ADR-001](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-001-vuespring-bootmysql-的分层单体) / [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-008](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-008-迁移管理同源打包和真实-mysql-验证) | 1.5 / 3.7<br>AC-1.5-01、AC-1.5-02、AC-3.7-04 | [PublicActivityReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/PublicActivityReader.java)<br>[ActivitiesView.vue](../frontend/src/views/ActivitiesView.vue)<br>[PublicActivityView.vue](../frontend/src/views/PublicActivityView.vue) | [T-09](#t-09) / [T-10](#t-10) | [story-1-5](../docs/verification/story-1-5.md) / [story-3-7](../docs/verification/story-3-7.md) |
| [FR-06 修改已发布活动](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-06-修改已发布活动) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-006](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-006-站内通知与业务变更同事务) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 3.1 / 3.3 / 3.4 / 3.5 / 3.6<br>AC-3.1-01、AC-3.1-02、AC-3.3-01、AC-3.3-04、AC-3.4-01、AC-3.5-01、AC-3.6-01、AC-3.6-03 | [ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[ActivitySchedule.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivitySchedule.java) | [T-11](#t-11) / [T-12](#t-12) / [T-13](#t-13) | [story-3-1](../docs/verification/story-3-1.md) / [story-3-3](../docs/verification/story-3-3.md) / [story-3-4](../docs/verification/story-3-4.md) / [story-3-5](../docs/verification/story-3-5.md) / [story-3-6](../docs/verification/story-3-6.md) |
| [FR-07 先到先得报名](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-07-先到先得报名) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.1 / 2.9 / 3.5<br>AC-2.1-01、AC-2.1-03、AC-2.1-04、AC-2.9-04、AC-3.5-03 | [EnrollmentService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/EnrollmentService.java)<br>[RegistrationQueue.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/RegistrationQueue.java) | [T-14](#t-14) / [T-15](#t-15) | [story-2-1](../docs/verification/story-2-1.md) / [story-2-9](../docs/verification/story-2-9.md) / [story-3-5](../docs/verification/story-3-5.md) |
| [FR-08 提交审核申请](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-08-提交审核申请) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) | 2.2 / 3.5<br>AC-2.2-01、AC-2.2-02、AC-2.2-04、AC-3.5-02 | [EnrollmentService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/EnrollmentService.java)<br>[RegistrationQueue.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/RegistrationQueue.java) | [T-16](#t-16) / [T-17](#t-17) | [story-2-2](../docs/verification/story-2-2.md) / [story-3-5](../docs/verification/story-3-5.md) |
| [FR-09 发起者查看申请](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-09-发起者查看申请) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) | 2.3 / 3.5<br>AC-2.3-01、AC-2.3-02、AC-2.3-05、AC-3.5-04 | [ParticipationManagementReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationManagementReader.java) | [T-18](#t-18) / [T-19](#t-19) | [story-2-3](../docs/verification/story-2-3.md) / [story-3-5](../docs/verification/story-3-5.md) |
| [FR-10 审核通过](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-10-审核通过) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.4 / 3.5<br>AC-2.4-01、AC-2.4-03、AC-2.4-04、AC-3.5-05 | [ParticipationReviewService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationReviewService.java) | [T-20](#t-20) / [T-21](#t-21) | [story-2-4](../docs/verification/story-2-4.md) / [story-3-5](../docs/verification/story-3-5.md) |
| [FR-11 审核拒绝](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-11-审核拒绝) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.4<br>AC-2.4-02、AC-2.4-03、AC-2.4-06 | [ParticipationReviewService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationReviewService.java) | [T-22](#t-22) / [T-23](#t-23) | [story-2-4](../docs/verification/story-2-4.md) |
| [FR-12 撤回待审核申请](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-12-撤回待审核申请) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.5 / 3.5 / 3.7<br>AC-2.5-01、AC-2.5-02、AC-2.5-03、AC-3.5-04、AC-3.7-03 | [ParticipationWithdrawalService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationWithdrawalService.java) | [T-24](#t-24) / [T-25](#t-25) | [story-2-5-2-6](../docs/verification/story-2-5-2-6.md) / [story-3-5](../docs/verification/story-3-5.md) / [story-3-7](../docs/verification/story-3-7.md) |
| [FR-13 已入名单者退出](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-13-已入名单者退出) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.6 / 2.8 / 3.4 / 3.5<br>AC-2.6-01、AC-2.6-02、AC-2.8-01、AC-2.8-02、AC-3.4-02、AC-3.5-03 | [ParticipationExitService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationExitService.java)<br>[ExitRequestReviewService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ExitRequestReviewService.java)<br>[RegistrationQueue.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/RegistrationQueue.java) | [T-26](#t-26) / [T-27](#t-27) | [story-2-5-2-6](../docs/verification/story-2-5-2-6.md) / [story-2-8](../docs/verification/story-2-8.md) / [story-3-4](../docs/verification/story-3-4.md) / [story-3-5](../docs/verification/story-3-5.md) |
| [FR-14 再次报名与历史](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-14-再次报名与历史) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.9 / 3.5<br>AC-2.9-03、AC-2.9-04、AC-2.9-06、AC-2.9-07、AC-3.5-04 | [EnrollmentService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/EnrollmentService.java)<br>[ParticipationHistoryReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationHistoryReader.java) | [T-28](#t-28) / [T-29](#t-29) | [story-2-9](../docs/verification/story-2-9.md) / [story-3-5](../docs/verification/story-3-5.md) |
| [FR-15 查看本人记录](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-15-查看本人记录) | [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-008](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-008-迁移管理同源打包和真实-mysql-验证) | 2.9 / 2.7 / 2.8 / 3.5 / 3.7<br>AC-2.9-01、AC-2.9-02、AC-2.7-07、AC-2.8-07、AC-3.5-04、AC-3.7-04 | [ParticipationHistoryReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationHistoryReader.java)<br>[ExitRequestReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ExitRequestReader.java)<br>[MyParticipationsView.vue](../frontend/src/views/MyParticipationsView.vue) | [T-30](#t-30) / [T-31](#t-31) | [story-2-9](../docs/verification/story-2-9.md) / [story-2-7](../docs/verification/story-2-7.md) / [story-2-8](../docs/verification/story-2-8.md) / [story-3-7](../docs/verification/story-3-7.md) |
| [FR-16 查看活动成功名单](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-16-查看活动成功名单) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) | 2.3 / 2.8 / 3.7<br>AC-2.3-03、AC-2.3-04、AC-2.8-07、AC-3.7-02 | [ParticipationManagementReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationManagementReader.java)<br>[PublicActivityReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/PublicActivityReader.java) | [T-18](#t-18) / [T-32](#t-32) | [story-2-3](../docs/verification/story-2-3.md) / [story-2-8](../docs/verification/story-2-8.md) / [story-3-7](../docs/verification/story-3-7.md) |
| [FR-17 重复请求与失败反馈](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-17-重复请求与失败反馈) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-006](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-006-站内通知与业务变更同事务) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.1 / 2.4 / 2.8 / 2.9 / 3.1 / 3.7<br>AC-2.1-04、AC-2.4-05、AC-2.8-05、AC-2.9-06、AC-2.9-07、AC-3.1-05、AC-3.7-06 | [CommandReceipts.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/CommandReceipts.java)<br>[ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[EnrollmentService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/EnrollmentService.java) | [T-33](#t-33) / [T-34](#t-34) / [T-35](#t-35) | [story-2-1](../docs/verification/story-2-1.md) / [story-2-4](../docs/verification/story-2-4.md) / [story-2-8](../docs/verification/story-2-8.md) / [story-2-9](../docs/verification/story-2-9.md) / [story-3-1](../docs/verification/story-3-1.md) / [story-3-7](../docs/verification/story-3-7.md) |
| [FR-18 设置退出策略](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-18-设置退出策略) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 1.4 / 2.6 / 2.7 / 3.4<br>AC-1.4-04、AC-2.6-02、AC-2.7-01、AC-3.4-01、AC-3.4-03 | [PublishService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/PublishService.java)<br>[ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[ParticipationExitService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationExitService.java) | [T-07](#t-07) / [T-36](#t-36) | [story-1-4](../docs/verification/story-1-4.md) / [story-2-5-2-6](../docs/verification/story-2-5-2-6.md) / [story-2-7](../docs/verification/story-2-7.md) / [story-3-4](../docs/verification/story-3-4.md) |
| [FR-19 提交和审核退出申请](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-19-提交和审核退出申请) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 2.7 / 2.8 / 3.4 / 3.7<br>AC-2.7-01、AC-2.7-04、AC-2.7-07、AC-2.8-01、AC-2.8-02、AC-2.8-04、AC-3.4-02、AC-3.7-02 | [ExitRequestService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ExitRequestService.java)<br>[ExitRequestReviewService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ExitRequestReviewService.java)<br>[ExitRequestReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ExitRequestReader.java) | [T-37](#t-37) / [T-38](#t-38) | [story-2-7](../docs/verification/story-2-7.md) / [story-2-8](../docs/verification/story-2-8.md) / [story-3-4](../docs/verification/story-3-4.md) / [story-3-7](../docs/verification/story-3-7.md) |
| [FR-20 活动公告](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-20-活动公告) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-006](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-006-站内通知与业务变更同事务) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 3.2<br>AC-3.2-01、AC-3.2-02、AC-3.2-03、AC-3.2-05、AC-3.2-06 | [ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[Announcement.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/Announcement.java) | [T-39](#t-39) / [T-40](#t-40) | [story-3-2](../docs/verification/story-3-2.md) |
| [FR-21 站内通知](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-21-站内通知) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-006](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-006-站内通知与业务变更同事务) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 3.1 / 3.2 / 3.3 / 3.4 / 3.5 / 3.6 / 3.7<br>AC-3.1-03、AC-3.1-04、AC-3.1-05、AC-3.2-04、AC-3.5-06、AC-3.6-04、AC-3.7-05 | [Notifications.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/notification/Notifications.java)<br>[ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[NotificationsView.vue](../frontend/src/views/NotificationsView.vue) | [T-11](#t-11) / [T-41](#t-41) | [story-3-1](../docs/verification/story-3-1.md) / [story-3-2](../docs/verification/story-3-2.md) / [story-3-5](../docs/verification/story-3-5.md) / [story-3-6](../docs/verification/story-3-6.md) / [story-3-7](../docs/verification/story-3-7.md) |
| [FR-22 发起者取消活动](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-22-发起者取消活动) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-006](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-006-站内通知与业务变更同事务) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 3.7<br>AC-3.7-01、AC-3.7-02、AC-3.7-03、AC-3.7-04、AC-3.7-05、AC-3.7-06 | [ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[PublicActivityReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/PublicActivityReader.java)<br>[ParticipationHistoryReader.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationHistoryReader.java) | [T-32](#t-32) / [T-35](#t-35) / [T-10](#t-10) | [story-3-7](../docs/verification/story-3-7.md) |
| [FR-23 切换模式与按序补录](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md#fr-23-切换模式与按序补录) | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-006](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-006-站内通知与业务变更同事务) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | 3.5 / 3.6 / 3.7<br>AC-3.5-01、AC-3.5-02、AC-3.5-03、AC-3.5-04、AC-3.5-05、AC-3.5-06、AC-3.6-02、AC-3.6-04、AC-3.7-03 | [RegistrationQueue.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/RegistrationQueue.java)<br>[ActivityInformationService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ActivityInformationService.java)<br>[ParticipationExitService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationExitService.java)<br>[ExitRequestReviewService.java](../backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ExitRequestReviewService.java) | [T-08](#t-08) / [T-42](#t-42) / [T-43](#t-43) | [story-3-5](../docs/verification/story-3-5.md) / [story-3-6](../docs/verification/story-3-6.md) / [story-3-7](../docs/verification/story-3-7.md) |

## 2. 四项 NFR 的证据状态

| NFR | 架构 | 已执行测试入口 | 实际范围与剩余条件 |
|---|---|---|---|
| NFR-01 名额与状态一致性 | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-004](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-004-在命令内同步补录并持久化截止事实) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) / [ADR-008](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-008-迁移管理同源打包和真实-mysql-验证) | [T-14](#t-14) / [T-20](#t-20) / [T-44](#t-44) / [T-27](#t-27) / [T-45](#t-45) / [T-46](#t-46) | 所列并发、一致性及回滚场景有通过证据；50 请求×20 轮/模式及 19 项交错复验已通过，见[并发报告](verification/concurrency-2026-12-12/README.md)；详见[NFR 报告](verification/nfr-validation.md#nfr-01) |
| NFR-02 身份与资源隔离 | [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) | [T-01](#t-01) / [T-47](#t-47) / [T-03](#t-03) / [T-19](#t-19) / [T-48](#t-48) / [T-49](#t-49) / [T-31](#t-31) / [T-50](#t-50) | 所列身份、权限、CSRF、私人数据与退出凭据边界有通过证据；详见[NFR 报告](verification/nfr-validation.md#nfr-02) |
| NFR-03 状态持久性与可复现 | [ADR-003](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-003-当前槽位报名尝试及退出请求分别建模) / [ADR-008](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-008-迁移管理同源打包和真实-mysql-验证) | [T-28](#t-28) / [T-51](#t-51) / [T-32](#t-32) | 正常应用/MySQL 重启已验证；最终版本另一成员干净检出记录待 G-06；详见[NFR 报告](verification/nfr-validation.md#nfr-03) |
| NFR-04 变更与通知一致性 | [ADR-002](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-002-活动行锁共享事务名单计数) / [ADR-005](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-005-服务端-session同源与-csrf) / [ADR-006](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-006-站内通知与业务变更同事务) / [ADR-007](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-007-单一接口契约版本检查与幂等回执) / [ADR-008](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md#adr-008-迁移管理同源打包和真实-mysql-验证) | [T-52](#t-52) / [T-41](#t-41) / [T-53](#t-53) / [T-54](#t-54) / [T-55](#t-55) / [T-46](#t-46) / [T-34](#t-34) | 所列变更类型、原名单、重复、隔离、故障回滚与已读持久性有通过证据；详见[NFR 报告](verification/nfr-validation.md#nfr-04) |

## 3. 实际测试方法目录

每项的 passed 来源为归档 JUnit testcase 结果。这里的来源行是方法声明位置；完整断言请打开相应测试文件。方法相同且涉及多个需求时复用一个编号，不累计为多条独立用例。

### T-01

- 方法：[RegistrationIntegrationTests.successPersistsNormalizedUserWithUnmodifiedBcryptPasswordAndNoAuthentication](../backend/src/test/java/io/github/rayalways/campuseventsignup/RegistrationIntegrationTests.java#L63)。
- 实测：**passed**；匹配原报告 testcase：`successPersistsNormalizedUserWithUnmodifiedBcryptPasswordAndNoAuthentication`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-02

- 方法：[SessionIntegrationTests.realRegistrationLoginRotatesSessionAndRestoresOnlyTheSessionIdentity](../backend/src/test/java/io/github/rayalways/campuseventsignup/SessionIntegrationTests.java#L38)。
- 实测：**passed**；匹配原报告 testcase：`realRegistrationLoginRotatesSessionAndRestoresOnlyTheSessionIdentity`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-03

- 方法：[SessionIntegrationTests.logoutInvalidatesOldCookieAndProtectedWriteRejectsAnonymousIdentitySeparately](../backend/src/test/java/io/github/rayalways/campuseventsignup/SessionIntegrationTests.java#L113)。
- 实测：**passed**；匹配原报告 testcase：`logoutInvalidatesOldCookieAndProtectedWriteRejectsAnonymousIdentitySeparately`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-04

- 方法：[SessionIntegrationTests.loginAndLogoutRequireCurrentCsrfAndGetNeverLogsOut](../backend/src/test/java/io/github/rayalways/campuseventsignup/SessionIntegrationTests.java#L89)。
- 实测：**passed**；匹配原报告 testcase：`loginAndLogoutRequireCurrentCsrfAndGetNeverLogsOut`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-05

- 方法：[DraftIntegrationTests.emptyDraftIsPrivateNullableAndSameTitleDoesNotImposeUniqueness](../backend/src/test/java/io/github/rayalways/campuseventsignup/DraftIntegrationTests.java#L29)。
- 实测：**passed**；匹配原报告 testcase：`emptyDraftIsPrivateNullableAndSameTitleDoesNotImposeUniqueness`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-06

- 方法：[DraftIntegrationTests.receiptsReplayOriginalResultsBeforeVersionChecksAndCanonicalizeTimes](../backend/src/test/java/io/github/rayalways/campuseventsignup/DraftIntegrationTests.java#L87)。
- 实测：**passed**；匹配原报告 testcase：`receiptsReplayOriginalResultsBeforeVersionChecksAndCanonicalizeTimes`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-07

- 方法：[PublishIntegrationTests.allFourIndependentCombinationsPublishSameIdAndExposeOnlyPublicFields](../backend/src/test/java/io/github/rayalways/campuseventsignup/PublishIntegrationTests.java#L30)。
- 实测：**passed**；匹配原报告 testcase：`allFourIndependentCombinationsPublishSameIdAndExposeOnlyPublicFields`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-08

- 方法：[ActivityInformationIntegrationTests.modeMigrationUsesOriginalNumericOrderAndOnlyNotifiesThePreviousRoster](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L938)。
- 实测：**passed**；匹配原报告 testcase：`modeMigrationUsesOriginalNumericOrderAndOnlyNotifiesThePreviousRoster`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-09

- 方法：[PublicActivityIntegrationTests.anonymousListUsesNumericStableOrderAndNeverExposesDraftsOrAccountFields](../backend/src/test/java/io/github/rayalways/campuseventsignup/PublicActivityIntegrationTests.java#L32)。
- 实测：**passed**；匹配原报告 testcase：`anonymousListUsesNumericStableOrderAndNeverExposesDraftsOrAccountFields`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-10

- 方法：[ActivityInformationIntegrationTests.cancellationListGloballySortsCancelledActivitiesByPublicationTimeAndNumericId](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1594)。
- 实测：**passed**；匹配原报告 testcase：`cancellationListGloballySortsCancelledActivitiesByPublicationTimeAndNumericId`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-11

- 方法：[ActivityInformationIntegrationTests.editsAllFieldsOnceAndNotifiesOriginalSuccessfulMembersIncludingAwaitingExitAndOwner](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L58)。
- 实测：**passed**；匹配原报告 testcase：`editsAllFieldsOnceAndNotifiesOriginalSuccessfulMembersIncludingAwaitingExitAndOwner`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-12

- 方法：[ActivityInformationIntegrationTests.rescheduleNormalizesActuallyChangedFieldsAndDistinguishesOmittedAndClearedEnd](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L444)。
- 实测：**passed**；匹配原报告 testcase：`rescheduleNormalizesActuallyChangedFieldsAndDistinguishesOmittedAndClearedEnd`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-13

- 方法：[ActivityInformationIntegrationTests.capacityValidatesIntegerPermissionsAndReplaysBeforeNewExecutionChecks](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1294)。
- 实测：**passed**；匹配原报告 testcase：`capacityValidatesIntegerPermissionsAndReplaysBeforeNewExecutionChecks`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-14

- 方法：[EnrollmentIntegrationTests.lastSeatTenUsersAcrossThreeRealHttpRoundsNeverOversells](../backend/src/test/java/io/github/rayalways/campuseventsignup/EnrollmentIntegrationTests.java#L76)。
- 实测：**passed**；匹配原报告 testcase：`lastSeatTenUsersAcrossThreeRealHttpRoundsNeverOversells`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-15

- 方法：[EnrollmentIntegrationTests.historyNeedsExplicitPreviousAndOldQueueCannotBeBypassed](../backend/src/test/java/io/github/rayalways/campuseventsignup/EnrollmentIntegrationTests.java#L115)。
- 实测：**passed**；匹配原报告 testcase：`historyNeedsExplicitPreviousAndOldQueueCannotBeBypassed`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-16

- 方法：[EnrollmentIntegrationTests.fullApprovalActivityAcceptsMultiplePendingRequestsWithoutUsingAnySeats](../backend/src/test/java/io/github/rayalways/campuseventsignup/EnrollmentIntegrationTests.java#L134)。
- 实测：**passed**；匹配原报告 testcase：`fullApprovalActivityAcceptsMultiplePendingRequestsWithoutUsingAnySeats`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-17

- 方法：[ActivityInformationIntegrationTests.switchingBackStopsAutomaticApprovalAndInvalidatesOldVersionsEvenAfterRoundTrips](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L988)。
- 实测：**passed**；匹配原报告 testcase：`switchingBackStopsAutomaticApprovalAndInvalidatesOldVersionsEvenAfterRoundTrips`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-18

- 方法：[ParticipationManagementIntegrationTests.realDirectRegistrationsAndPendingApplicationsProduceTheCorrectViews](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationManagementIntegrationTests.java#L33)。
- 实测：**passed**；匹配原报告 testcase：`realDirectRegistrationsAndPendingApplicationsProduceTheCorrectViews`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-19

- 方法：[ParticipationManagementIntegrationTests.authenticationOwnershipDraftVisibilityAndForgedQueryControlsAreEnforced](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationManagementIntegrationTests.java#L53)。
- 实测：**passed**；匹配原报告 testcase：`authenticationOwnershipDraftVisibilityAndForgedQueryControlsAreEnforced`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-20

- 方法：[ParticipationReviewIntegrationTests.lastSeatConcurrentReviewsAcrossThreeRoundsOnlyConfirmOneApplicant](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationReviewIntegrationTests.java#L57)。
- 实测：**passed**；匹配原报告 testcase：`lastSeatConcurrentReviewsAcrossThreeRoundsOnlyConfirmOneApplicant`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-21

- 方法：[ParticipationReviewIntegrationTests.cutoffAllowsExistingReviewButStartedModeAndOldPointerRejectFreshCommands](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationReviewIntegrationTests.java#L51)。
- 实测：**passed**；匹配原报告 testcase：`cutoffAllowsExistingReviewButStartedModeAndOldPointerRejectFreshCommands`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-22

- 方法：[ParticipationReviewIntegrationTests.rejectingAtFullCapacityKeepsHistoryAndPrivateOptionalUnicodeReasons](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationReviewIntegrationTests.java#L37)。
- 实测：**passed**；匹配原报告 testcase：`rejectingAtFullCapacityKeepsHistoryAndPrivateOptionalUnicodeReasons(CapturedOutput)`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-23

- 方法：[ParticipationReviewIntegrationTests.csrfOwnershipTargetMembershipAndPrivateReasonBoundariesRemainEnforced](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationReviewIntegrationTests.java#L70)。
- 实测：**passed**；匹配原报告 testcase：`csrfOwnershipTargetMembershipAndPrivateReasonBoundariesRemainEnforced`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-24

- 方法：[ParticipationWithdrawalIntegrationTests.bothExitPoliciesAllowSelfWithdrawalAfterRegistrationClosesWithoutChangingSeatsOrOrder](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationWithdrawalIntegrationTests.java#L33)。
- 实测：**passed**；匹配原报告 testcase：`bothExitPoliciesAllowSelfWithdrawalAfterRegistrationClosesWithoutChangingSeatsOrOrder`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-25

- 方法：[ActivityInformationIntegrationTests.waitlistWithdrawalRacesPromotionAndCanReapplyOnlyWithANewAttempt](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1068)。
- 实测：**passed**；匹配原报告 testcase：`waitlistWithdrawalRacesPromotionAndCanReapplyOnlyWithANewAttempt`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-26

- 方法：[ParticipationExitIntegrationTests.twoPagesWithDifferentKeysReleaseOneSeatAndSameKeyReplaysAcrossStart](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationExitIntegrationTests.java#L106)。
- 实测：**passed**；匹配原报告 testcase：`twoPagesWithDifferentKeysReleaseOneSeatAndSameKeyReplaysAcrossStart`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-27

- 方法：[ActivityInformationIntegrationTests.directExitWithAnOldRequestAndPromotionRollBackAsOneThenFillBeforeNewEnrollment](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1010)。
- 实测：**passed**；匹配原报告 testcase：`directExitWithAnOldRequestAndPromotionRollBackAsOneThenFillBeforeNewEnrollment`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-28

- 方法：[ParticipationHistoryIntegrationTests.realReapplicationsAfterRejectionWithdrawalFreeAndApprovedExitUseNewAttemptAndSameSlot](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationHistoryIntegrationTests.java#L32)。
- 实测：**passed**；匹配原报告 testcase：`realReapplicationsAfterRejectionWithdrawalFreeAndApprovedExitUseNewAttemptAndSameSlot`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-29

- 方法：[ParticipationHistoryIntegrationTests.allOldParticipationCommandsAndReceiptsStayOnTheirOriginalAttempt](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationHistoryIntegrationTests.java#L123)。
- 实测：**passed**；匹配原报告 testcase：`allOldParticipationCommandsAndReceiptsStayOnTheirOriginalAttempt`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-30

- 方法：[ParticipationHistoryIntegrationTests.historyAndActivityGroupsUseStableNumericOrderAndExplicitCurrentPointer](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationHistoryIntegrationTests.java#L73)。
- 实测：**passed**；匹配原报告 testcase：`historyAndActivityGroupsUseStableNumericOrderAndExplicitCurrentPointer`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-31

- 方法：[ParticipationHistoryIntegrationTests.emptyPrivateReadsAndReasonsAreSessionOnlyReadonlyAndRemainAvailableAfterStart](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationHistoryIntegrationTests.java#L84)。
- 实测：**passed**；匹配原报告 testcase：`emptyPrivateReadsAndReasonsAreSessionOnlyReadonlyAndRemainAvailableAfterStart`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-32

- 方法：[ActivityInformationIntegrationTests.cancellationPreservesConfirmedHistoryAndClosesWaitingAndPendingExit](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1439)。
- 实测：**passed**；匹配原报告 testcase：`cancellationPreservesConfirmedHistoryAndClosesWaitingAndPendingExit`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-33

- 方法：[EnrollmentIntegrationTests.samePersonRacesAndIdenticalReceiptReplaysNeverUseTwoSeats](../backend/src/test/java/io/github/rayalways/campuseventsignup/EnrollmentIntegrationTests.java#L59)。
- 实测：**passed**；匹配原报告 testcase：`samePersonRacesAndIdenticalReceiptReplaysNeverUseTwoSeats`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-34

- 方法：[ActivityInformationIntegrationTests.unchangedAndEffectiveReceiptsReplayBeforeVersionAndRejectMismatchedCommands](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L174)。
- 实测：**passed**；匹配原报告 testcase：`unchangedAndEffectiveReceiptsReplayBeforeVersionAndRejectMismatchedCommands`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-35

- 方法：[ActivityInformationIntegrationTests.cancellationBlocksAllNewActivityCommandsButKeepsOriginalReceipts](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1525)。
- 实测：**passed**；匹配原报告 testcase：`cancellationBlocksAllNewActivityCommandsButKeepsOriginalReceipts`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-36

- 方法：[ActivityInformationIntegrationTests.exitPolicySwitchesAfterRegistrationClosesAndKeepsOldRequestAndOriginalRoster](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L690)。
- 实测：**passed**；匹配原报告 testcase：`exitPolicySwitchesAfterRegistrationClosesAndKeepsOldRequestAndOriginalRoster`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-37

- 方法：[ExitRequestIntegrationTests.reasonIsRequiredUnicodeCodePointsAreBoundedAndClientFieldsCannotOverrideState](../backend/src/test/java/io/github/rayalways/campuseventsignup/ExitRequestIntegrationTests.java#L55)。
- 实测：**passed**；匹配原报告 testcase：`reasonIsRequiredUnicodeCodePointsAreBoundedAndClientFieldsCannotOverrideState`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-38

- 方法：[ExitRequestReviewIntegrationTests.approveAndRejectBothSourcesAfterRegistrationCutoffPreserveAuditAndPrivateResults](../backend/src/test/java/io/github/rayalways/campuseventsignup/ExitRequestReviewIntegrationTests.java#L31)。
- 实测：**passed**；匹配原报告 testcase：`approveAndRejectBothSourcesAfterRegistrationCutoffPreserveAuditAndPrivateResults`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-39

- 方法：[ActivityInformationIntegrationTests.announcementPublishesAndUpdatesAfterStartWithoutRecipientsAndKeepsImmutableVersions](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L260)。
- 实测：**passed**；匹配原报告 testcase：`announcementPublishesAndUpdatesAfterStartWithoutRecipientsAndKeepsImmutableVersions`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-40

- 方法：[ActivityInformationIntegrationTests.parallelFirstPublicationsOnlyCreateOneVersionAndSameKeyCanReplayConcurrently](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L422)。
- 实测：**passed**；匹配原报告 testcase：`parallelFirstPublicationsOnlyCreateOneVersionAndSameKeyCanReplayConcurrently`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-41

- 方法：[ActivityInformationIntegrationTests.publicationAndUpdateBothUseOriginalRosterAndRecipientReadPermissions](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L368)。
- 实测：**passed**；匹配原报告 testcase：`publicationAndUpdateBothUseOriginalRosterAndRecipientReadPermissions`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-42

- 方法：[ActivityInformationIntegrationTests.capacityIncreaseAfterClosePromotesInOriginalOrderAndNotifiesOnlyThePriorRoster](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1260)。
- 实测：**passed**；匹配原报告 testcase：`capacityIncreaseAfterClosePromotesInOriginalOrderAndNotifiesOnlyThePriorRoster`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-43

- 方法：[ActivityInformationIntegrationTests.exitApprovalAfterRegistrationClosesPromotesOldQueueAndDenialOrWithdrawalDoesNot](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1042)。
- 实测：**passed**；匹配原报告 testcase：`exitApprovalAfterRegistrationClosesPromotesOldQueueAndDenialOrWithdrawalDoesNot`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-44

- 方法：[PublicActivityIntegrationTests.capacityAndCountAlwaysShareOneSqlSnapshotDuringAtomicFixtureChanges](../backend/src/test/java/io/github/rayalways/campuseventsignup/PublicActivityIntegrationTests.java#L120)。
- 实测：**passed**；匹配原报告 testcase：`capacityAndCountAlwaysShareOneSqlSnapshotDuringAtomicFixtureChanges`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-45

- 方法：[ActivityInformationIntegrationTests.capacityIncreaseRacingAnEnrollmentAndModeSwitchKeepsTheOriginalQueueFirst](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1333)。
- 实测：**passed**；匹配原报告 testcase：`capacityIncreaseRacingAnEnrollmentAndModeSwitchKeepsTheOriginalQueueFirst`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-46

- 方法：[ActivityInformationIntegrationTests.cancellationRollsBackMigrationsHistoryNotificationsAndReceiptOnFailure](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1664)。
- 实测：**passed**；匹配原报告 testcase：`cancellationRollsBackMigrationsHistoryNotificationsAndReceiptOnFailure`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-47

- 方法：[RegistrationIntegrationTests.realDatabaseFailureRollsBackAndAllPathsKeepSecretsOutOfResponsesAndLogs](../backend/src/test/java/io/github/rayalways/campuseventsignup/RegistrationIntegrationTests.java#L175)。
- 实测：**passed**；匹配原报告 testcase：`realDatabaseFailureRollsBackAndAllPathsKeepSecretsOutOfResponsesAndLogs(CapturedOutput)`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-48

- 方法：[ExitRequestIntegrationTests.sessionCsrfOwnershipAndDedicatedOwnerReadingCannotBeBypassed](../backend/src/test/java/io/github/rayalways/campuseventsignup/ExitRequestIntegrationTests.java#L69)。
- 实测：**passed**；匹配原报告 testcase：`sessionCsrfOwnershipAndDedicatedOwnerReadingCannotBeBypassed`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-49

- 方法：[ExitRequestReviewIntegrationTests.onlyOwnerWithSessionCsrfAndCorrectResourceMayReviewIncludingSelf](../backend/src/test/java/io/github/rayalways/campuseventsignup/ExitRequestReviewIntegrationTests.java#L59)。
- 实测：**passed**；匹配原报告 testcase：`onlyOwnerWithSessionCsrfAndCorrectResourceMayReviewIncludingSelf`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-50

- 方法：[ActivityInformationIntegrationTests.validatesPermissionScopeAndCsrfAndAllowsChangesAfterStart](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L131)。
- 实测：**passed**；匹配原报告 testcase：`validatesPermissionScopeAndCsrfAndAllowsChangesAfterStart`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-51

- 方法：[ParticipationHistoryIntegrationTests.historyPageSupportsDirectNavigationAndRefreshWithoutCatchingApi404](../backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationHistoryIntegrationTests.java#L180)。
- 实测：**passed**；匹配原报告 testcase：`historyPageSupportsDirectNavigationAndRefreshWithoutCatchingApi404`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-52

- 方法：[ActivityInformationIntegrationTests.eachFailingWriteRollsBackActivityChangeNoticesAndReceipt](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L204)。
- 实测：**passed**；匹配原报告 testcase：`eachFailingWriteRollsBackActivityChangeNoticesAndReceipt`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-53

- 方法：[ActivityInformationIntegrationTests.failedAnnouncementHistoryNotificationOrReceiptRollsBackBothVersions](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L400)。
- 实测：**passed**；匹配原报告 testcase：`failedAnnouncementHistoryNotificationOrReceiptRollsBackBothVersions`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-54

- 方法：[ActivityInformationIntegrationTests.failedModeChangesRollBackMigrationNotificationsAndReceiptsIncludingCrossingStart](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1134)。
- 实测：**passed**；匹配原报告 testcase：`failedModeChangesRollBackMigrationNotificationsAndReceiptsIncludingCrossingStart`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

### T-55

- 方法：[ActivityInformationIntegrationTests.capacityIncreaseRollsBackPromotionHistoryNoticesAndReceiptOnEachFailure](../backend/src/test/java/io/github/rayalways/campuseventsignup/ActivityInformationIntegrationTests.java#L1409)。
- 实测：**passed**；匹配原报告 testcase：`capacityIncreaseRollsBackPromotionHistoryNoticesAndReceiptOnEachFailure`。来源：[202 项运行结果](verification/final-evidence-2026-12-11/backend-cases.json)。

## 4. 核对方式与限制

本矩阵对应[机器可读索引](requirements-traceability.json)。整理时核对了全部 FR/NFR 编号、ADR、代表 AC、源码文件和测试声明；每个测试编号必须在真实 JUnit 导出中有通过记录。前端测试和浏览器联动作为另外两类证据，不把单一后端方法等同于整条需求的所有 UI、并发和时间边界均已穷尽验证。

A-6 的 50 并发/每模式 20 轮已于 2026-12-12 完成，另有 19 项交错复验通过，见[新增并发报告](verification/concurrency-2026-12-12/README.md)；最终版本另一成员干净检出仍待 G-06。实验 A 原始指标和批准快照保持原样。本矩阵完成 G-04 的材料索引，不替代上述剩余条件或老师验收。
