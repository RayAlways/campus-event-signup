---
title: 'Story 3.4 修改退出策略并保障旧退出请求只处理一次'
type: 'feature'
created: '2026-12-09'
status: 'done'
route: 'dispatch'
review_loop_iteration: 0
baseline_commit: e5c84a82f0f72d9cc52361b772c08fe617831f0a
context: ['{project-root}/project-context.md', '{project-root}/docs/api-contract.md']
---

<frozen-after-approval reason="已批准的 D-039、D-040 与本轮实施授权">

## Intent

发起者可在活动开始前双向修改退出策略。策略变更保留现有退出申请。已成功参与者按锁内生效策略直退时，同事务关闭本轮原待审请求。

## Boundaries & Constraints

遵循正式 Story 3.4 六组验收及 D-060、D-061、D-063、D-064。沿用活动锁、数据库 UTC、原成功名单、回执与对象版本。只交付 3.4，人工验收和 Git 提交推送须用户另行确认。

## I/O & Edge-Case Matrix

| 情况 | 行为 |
|---|---|
| 双向切换 | 有效变化升一版，原名单各一条通知，原退出请求继续有效。无变化只保存成功回执。 |
| 原待审后直退 | 结束本轮、清两个指针、关闭原请求为 CLOSED_PARTICIPATION_ENDED，只释放一个名额。 |
| 审核或撤回交错 | 校验实际当前指针、目标版本和开始边界。拒绝或撤回后可用当前版本直退。重报后原命令仅能重放原结果。 |
| 回滚与重启 | 业务、历史、通知、回执一起提交。关闭请求或清指针失败整体回滚。重启后保留真实历史及已读状态。 |

</frozen-after-approval>

## Code Map

- `ActivityInformationService.java`、`ActivityInformationController.java`、`SecurityConfiguration.java` 提供现有变更命令、收件人快照与权限入口。
- `ParticipationExitService.java`、`ExitRequestService.java`、`ExitRequestReviewService.java` 共享活动锁。V8 已支持关闭终态。
- `ActivityInformationEditor.vue`、`ParticipationManagementView.vue` 复用管理页编辑与提示。本人面板、历史和退出审核视图使用现有私人投影。

## Tasks & Acceptance

- [x] `ActivityInformationService.java` 及控制器和安全配置接入 POST /exit-policy，历史保存同形策略快照。
- [x] `ParticipationExitService.java` 保护旧请求、当前参加和原成功回执。
- [x] `ActivityInformationEditor.vue` 及管理页、退出面板、历史和收件箱展示策略、当前入口与准确关闭状态。
- [x] `ActivityInformationIntegrationTests.java`、`ParticipationExitIntegrationTests.java` 及相关前端套件验证边界、原名单、回执、锁顺序与回滚。
- [x] `docs/verification/story-3-4.md` 记录集中评审、完整测试、构建、Edge 与重启证据。

## Implementation Notes

沿用 D-060 的现有批准，免除重复实施卡审批。宿主重新生成并读取 BMAD 工作流和清单。原生成缓存因 Windows 权限无法读取，用户通过管理员 PowerShell 将目录改名保留，腾出了原路径。

集中评审修补后，前端 190 项、真实 MySQL 后端 177 项通过，Vue 构建和 JAR 打包成功。独立测试库上的 Edge 验证和应用及 MySQL 正常重启通过。用户使用 8080 Web Preview 完成人工验收并明确批准通过，未提出人工修改，同时授权提交和推送本功能分支。冲刺状态为 `done`。收尾仅更新交付文档，沿用同一份功能代码的机器验证结果。完整证据见 [Story 3.4 验证记录](../../docs/verification/story-3-4.md)。

## Spec Change Log

## Review Triage Log

| 判断 | 证据与处理 |
|---|---|
| 中，已修复 | 管理页设置保存后清空聚合会卸载正在处理的旧退出请求面板。保存后刷新期间保留已加载面板，刷新失败仍清除过期数据。 |
| 中，已覆盖 | 并发胜负由真实活动锁决定，单次并发用例不保证覆盖审核或撤回先执行。补充确定性顺序和跨开始边界测试，均通过真实 MySQL 专项。 |
| 低，已修复 | 浏览器路由回调中的断言失败可能提前中断结果写入。统一在用例主体校验实际 HTTP 和重放响应头。 |

## Verification

真实 E 盘运行前端测试及构建。K 盘运行真实 MySQL 测试和 Maven 打包。在独立测试应用使用 Edge 验证并正常重启，最终在 8080 提供开发库预览。
