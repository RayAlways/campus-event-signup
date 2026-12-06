---
title: 发布活动与公开详情
type: feature
created: 2026-12-05
status: done
completedOn: 2026-12-05
route: inline-lightweight
baseline_commit: b750f1ea5309a0ed904139ce736a1108871048a5
story_key: 1-4-发布活动并选择初始报名模式和退出策略
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="沿用D-020故事与D-052契约">

## Intent

实现Story1.4的9组AC：本人发布已保存的完整草稿，提供最小公开详情。

## Boundaries & Constraints

复用Session/CSRF、活动根锁、READ_COMMITTED事务及成功回执；服务端时间在锁后与最终提交前复核。只追加当前activities字段，不建报名/通知表、不改变V1/V2与固定依赖。两种报名模式与退出策略独立，公开投影无账号秘密，纯文本展示。未保存编辑先保存；发布不自动报名。

## I/O & Edge-Case Matrix

| 场景 | 结果 |
|---|---|
| 完整本人草稿、四种设置组合 | 200原ID、PUBLISHED、版本加一、DB发布时间及详情链接 |
| 缺项/伪造字段 | 400字段错误，草稿不变 |
| 已截止/等待锁或处理中跨截止 | 409并回滚，不产生发布/回执 |
| 他人/匿名/CSRF | 他人404；匿名401；无效CSRF403 |
| 重试/旧版本/保存发布竞争 | 原成功回执优先重放；冲突409，无重复发布或覆盖 |
| 公开详情/重启 | 已发布200、草稿/不存在404；无假人数/报名按钮；重启后状态不变 |
| 数据库错误/锁超时 | 503，状态/版本/发布时间/回执整体回滚 |

</frozen-after-approval>

## Code Map

- activity/DraftService：复用包内owner读取/根锁及规范摘要；CommandReceipts复用事务回执。
- 新PublishService及ActivityController；V3仅增加published_at；SecurityConfiguration只保护publish写路径。
- DraftsView.vue：脏表单提示、发布/未知结果原键重试、真实成功详情链接。
- 新PublicActivityView.vue与/api/activities.js；PageController/Router增加实际详情路径。

## Tasks & Acceptance

- [x] 发布事务、字段与实时边界检查、回执及最小公开投影。
- [x] Vue发布入口、未保存保护、未知结果重试和匿名详情。
- [x] 真实HTTP/MySQL边界/权限/并发/回滚及关键前端测试。
- [x] 一次集中评审、最终完整Test、真实浏览器/正常重启及简短证据，阶段推送GitHub。

Given已有身份和草稿，when执行矩阵及正式AC，then全部有实际运行证据；不把发布故事当作公开列表/报名已实现。

## Implementation Notes

沿用用户D-060轻量授权；已批准业务不重复确认，主代理实施，一次集中独立评审、修补后完整Test，必要时仅补跑相关检查。不自动合并main。Story1.4最小PublicActivity暂不返回confirmedCount/availableSeats及未来公告/取消字段，避免在尚无相应结构时伪造数据；契约明确阶段边界。

## Review Triage Log

一次集中独立静态评审：核对权限、事务与回执、跨截止回滚、未知结果重试和公开字段，未发现确定缺陷。未声称评审代理执行测试，无defer。

## Verification

scripts/app.ps1 -Action Test；独立测试库上的真实Edge发布/匿名详情及一次正常重启。

最终验证：定向发布后端12项、页面2文件14项均通过；随后一次完整Test前端51项/真实HTTP与MySQL后端40项，真实Edge与正常重启通过。见[验证记录](../../docs/verification/story-1-4.md)。本轮无应用返工，未另建干净源码副本。
