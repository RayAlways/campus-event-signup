---
title: 'Story 3.7 取消整场活动并保留历史'
type: 'feature'
created: '2026-12-10'
status: 'done'
route: 'dispatch'
baseline_commit: '5f085a1f9b9e04e47047f49de952451f66d8f275'
review_loop_iteration: 0
context: ['{project-root}/docs/api-contract.md', '{project-root}/project-context.md']
---

<frozen-after-approval reason="D-045、D-046 和本轮实施授权">

## Intent

允许发起者在活动开始前说明原因并取消活动，停止处理报名和退出，保留公开详情、私人历史及原名单通知。

## Boundaries & Constraints

按 AC-3.7-01 至 06、共同契约及 D-060 至 D-064 适用要求实施。所有取消写入共享活动根锁和事务。人工验收及 Git 交付待单独授权。

## I/O & Edge-Case Matrix

| 场景 | 结果 |
|---|---|
| 已发布且开始前，含空名单或报名截止 | 配置版本递增一次，保存原因和取消时间 |
| 待审、候补、待审退出 | 同事务关闭并解除相应指针，原成功状态和指针作为历史保留 |
| 并发、无权、陈旧或跨开始边界 | 以根锁下状态裁决，失败整笔回滚 |
| 取消后公开及私人视图 | 原链接可读，排序全局沉底，历史保留，剩余名额不可用 |
| 原成功名单与回执 | 原名单每人一条通知，重放原回执，异键重复返回 409 |

</frozen-after-approval>

## Code Map

- `ActivityInformationService` 复用根锁、版本、原名单快照、历史、通知和回执。V12 追加活动原因及时间。
- `PublicActivityReader` 全局排序并投影取消状态；参加及退出读模型保留历史，资格结合活动状态。
- `EnrollmentService` 与 `ParticipationExitService` 对已取消的可见目标继续校验权限并重放，再拒绝新执行。
- `ActivityInformationEditor.vue`、`ParticipationManagementView.vue` 复用提交与恢复；公开详情、活动广场及本人记录展示取消。

## Tasks & Acceptance

- [x] 完成事务、状态迁移和取消后写入保护。
- [x] 完成发起者确认与取消后的只读视图。
- [x] 真实 HTTP/MySQL 验证并发、全部写入口、排序、幂等与失败回滚。
- [x] 从 E 盘构建前端，K 盘构建后端；用 Edge 与独立测试库验证并正常重启。

## Implementation Notes

主代理按 D-060 实施并集中评审。现有公开列表返回全量，不增加分页参数。

2026-12-10，组员完成 Web Preview 人工验收，确认取消、原报名历史、待审报名及候补关闭、旧退出申请关闭、原名单通知、取消后操作限制、公开列表排序和前端交互符合预期。组员批准人工验收及当前功能分支提交、推送，未提出人工修改。[人工验收结果](../../docs/verification/story-3-7.md#人工验收结果)

## Spec Change Log

## Review Triage Log

| 发现 | 判定与处理 |
|---|---|
| 报名和直接退出原先按已发布状态加载活动，取消后会在查回执之前返回不可见。 | 高。允许查已取消的目标，直接退出仍校验报名归属。由回执处理后的状态检查拒绝新执行。 |
| 退出申请管理组件持有独立读取结果，父页面取消成功后可能继续显示本次读取的待审数据。 | 中。活动切为已取消时重读退出历史，并立即禁止发起新审核。 |
| 历史成功的物理指针继续存在，复用普通资格和名单标签可能误显示为当前成功。 | 中。资格按取消状态关闭，管理和本人视图把这些记录标示为历史。 |
| 首轮全量发现未取消活动多输出两个空值字段，影响已有发布和公开列表契约。 | 中。取消字段仅在已取消时输出，沿用原字段断言。 |

## Verification

- E 盘执行 `npm run test:unit` 与 `npm run build`。
- K 盘独立测试库执行 `mvnw.cmd -B -ntp clean package`。
- 前端全量 197 项及真实 MySQL 后端全量 202 项通过，构建、Edge 和正常重启验证通过。人工验收已通过。[验证记录](../../docs/verification/story-3-7.md)
