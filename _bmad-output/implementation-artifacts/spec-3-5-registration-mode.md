---
title: 'Story 3.5 切换报名模式并按原申请顺序补录'
type: 'feature'
created: '2026-12-09'
status: 'done'
route: 'dispatch'
review_loop_iteration: 0
baseline_commit: 5eb5997f58cf26085041fb764190fcb1c2021672
context: ['{project-root}/project-context.md', '{project-root}/docs/api-contract.md']
---

<frozen-after-approval reason="D-041、D-042 和本轮实施授权">

## Intent

发起者可在开始前切换报名模式。切换与退出时保留成功资格以及旧申请的公平顺序。

## Boundaries & Constraints

按正式 Story 3.5 六组 AC、D-060、D-061、D-063、D-064 实施。活动根锁、数据库时限、名额、历史、原名单通知和回执共享事务。容量编辑和取消由对应故事交付。人工验收后再另行授权提交推送。

## I/O & Edge-Case Matrix

| 情况 | 预期 |
|---|---|
| 双向切换 | 按原提交时间、数值序号分配。有效记录保留原键并升版本，成功者及历史不变。 |
| 直退或审核退出 | 先到先得同步补录，截止后仅补录旧候补。补录失败时相关退出、关闭记录和回执整体回滚。 |
| 撤回和竞争 | 候补撤回保留历史，补录先成功则旧撤回无效。新报名按锁下实际模式并守候补优先。 |
| 通知和边界 | 开始后拒绝，无变化只存回执。有效修改只通知变更前成功者。 |

</frozen-after-approval>

## Code Map

- 后端 `ActivityInformationService.java` 及控制器、安全配置复用设置写入。新增 `RegistrationQueue.java` 由现有活动事务调用，V4 已支持候补。
- `EnrollmentService.java`、`ParticipationExitService.java`、`ExitRequestReviewService.java` 和 `ParticipationWithdrawalService.java` 连接队列和实际报名、退出、撤回。
- `ActivityInformationEditor.vue`、`ParticipationManagementView.vue` 复用设置编辑及私人名单。本人面板和历史展示候补。

## Tasks & Acceptance

- [x] 接入 `ActivityInformationService.java` 的模式端点、按序迁移与原名单通知。
- [x] 在报名、退出和撤回服务接入队列约束。
- [x] 在活动设置、管理名单和本人页面呈现新行为。
- [x] 使用真实 MySQL、前端专项、最终全量、Edge 及正常重启验收。

## Implementation Notes

从已验收的 Story 3.4 创建独立分支。BMAD 入口重新核对缓存成功。按 D-060 沿用既有批准和主代理集中评审。

前端 193 项、真实 MySQL 后端 187 项通过，Vue 和 Spring Boot JAR 构建成功。Edge 在独立测试库验证真实版本冲突、候补顺序、退出补录、撤回与正常重启。用户通过 8080 Web Preview 完成人工验收，确认通过且未提出修改，并授权仅提交和推送本功能分支。冲刺状态为 `done`，收尾文档沿用同一份功能代码的机器验证证据。[运行证据与验收记录](../../docs/verification/story-3-5.md)。

## Spec Change Log

## Review Triage Log

- 已修复：新报名抢先在活动锁后核对预期模式，已锁定模式不需要随时间复核重复比较。保留权限后的成功回执优先序。增加模式切换与旧页面并发、旧回执重放验证。
- 已补齐：并发撤回测试单次只能覆盖一个胜负顺序。增加截止后候补实际撤回、跳过已撤回旧记录及模式命令等锁跨开始的确定性验证。

## Verification

真实 E 盘运行前端测试和构建，K 盘运行后端独立 MySQL 测试、打包及应用管理。真实 Edge 验证和正常重启后提供 8080 开发库预览。
