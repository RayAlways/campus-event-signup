---
title: 'Story 3.6 调整活动容量并优先补录旧候补'
type: 'feature'
created: '2026-12-10'
status: 'done'
route: 'dispatch'
baseline_commit: '695e436c2c9c8f956b6bd4206c111a19cb2d4374'
review_loop_iteration: 0
context: ['{project-root}/docs/api-contract.md', '{project-root}/project-context.md']
---

<frozen-after-approval reason="D-043、D-044 和本轮实施授权">

## Intent

发起者在已发布活动开始前调整容量，详情与管理页显示实际人数，先到先得活动扩容后优先录入旧候补。

## Boundaries & Constraints

按 Story 3.6、D-060、D-061、D-063、D-064 实施。活动根锁串行处理，容量、补录、历史、原名单通知和成功回执共享事务。已截止仍可调整且报名保持关闭。交付阶段等候人工验收和 Git 授权。

## I/O & Edge-Case Matrix

| 场景 | 输入 | 结果 |
|---|---|---|
| 缩容 | 合法整数及说明 | 保留成功者和退出待审；小于已占时拒绝 |
| 扩容 | 先到先得且有旧候补，含截止后 | 按原时间和受理序号填位；通知快照只含原成功者 |
| 扩容 | 审核模式或空名单 | 增加可用名额，待审仍待审 |
| 命令边界 | 非法、陈旧、无权、开始后、无变化、重复提交 | 沿共同契约校验及恢复原回执 |
| 写入故障 | 补录、历史、通知或回执失败 | 整笔回滚 |

</frozen-after-approval>

## Code Map

- `ActivityInformationService`、`ActivityInformationController`、`SecurityConfiguration` 在原配置命令链上接入容量。
- `DraftFields` 共用容量解析。`RegistrationQueue` 共用有效候补过滤、原序与版本推进。现有 V1–V11 支持变更。
- `ActivityInformationEditor.vue`、`ParticipationManagementView.vue` 复用保存反馈和原请求恢复，`activityDisplay.js` 增加通知名称。

## Tasks & Acceptance

- [x] 增加容量端点，在活动根锁和最终时限复核内保存变更。
- [x] 参加管理接入容量编辑，刷新名单和汇总。
- [x] 真实 HTTP/MySQL 验证输入、容量一致性、并发、通知、原回执和回滚；前端验证输入保留与请求恢复。
- [x] 真浏览器核对管理、个人结果和通知，并在正常重启后复核持久化。

## Implementation Notes

按本轮授权复用已批准规范，由主代理直接实施及集中评审。

2026-12-10，组员完成 Web Preview 人工验收，确认容量校验、候补补录、原成功资格、剩余名额、审核待审状态、容量变更通知、无变化提交及前端交互符合预期，批准当前功能分支提交及推送。无人工修改要求。[人工验收结果](../../docs/verification/story-3-6.md#人工验收结果)

## Spec Change Log

## Review Triage Log

| 发现 | 判定及处理 |
|---|---|
| 旧页提交的容量恰等于打开时的默认值，收到版本冲突后会被共同设置加载逻辑替换成服务器新值。 | 中。冲突重读时容量编辑保留本次实际提交值，新增前端用例。 |
| 容量校验与转数值一度使用不同的空白规则。 | 低。容量输入统一按前端数字输入的空白规则解析，说明继续沿用既有 Unicode 校验。 |
| 管理工具栏多一个按钮后，默认 flex 收缩可能把宽屏入口挤到下一行。 | 低。给工具栏保留宽屏按钮所需空间，并保留窄屏原有换行。 |

## Verification

- E 盘执行 `npm run test:unit` 和 `npm run build`。
- K 盘后端执行 `mvnw.cmd -B -ntp clean package`，使用独立 MySQL 测试库。
- 前端 195 项、真实 MySQL 后端 194 项全量通过，Vue 构建及 Spring Boot 打包成功。Edge 及应用/MySQL 正常重启验证通过。[运行记录与人工验收](../../docs/verification/story-3-6.md)
