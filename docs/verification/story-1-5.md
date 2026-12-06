---
title: Story1.5 公开活动发现验证
created: 2026-12-05
status: merged
mergedOn: 2026-12-06
mergeCommit: 48a8ec07c30f5016d8f0f369a1ceae19d0f57066
branch: feature/1-5-public-activities
baseline: 19f594840c8b7258058e4879e42883cab803f80e
---

# 公开活动列表、阶段和真实名额

2026-12-06更新：本阶段已通过[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)合并main。下文保留12月5日验证时点的分支、进度及测试记录；其中“待合并”描述已由本次合并完成，不代表新的测试或冲刺评审。

已实现[实施卡](../../_bmad-output/implementation-artifacts/spec-1-5-public-activities.md)及原9组AC。匿名可由首页进入活动广场，按服务器顺序打开详情；只公开PUBLISHED，保留截止/开始/结束活动。当前分支含Story1.2–1.5及电脑端界面，尚未合并main；其他16条故事及完整NFR/实验A尚未完成。

## 实际结果

- 一次集中独立静态评审未发现确定问题；修正定向测试后执行一次完整 `scripts/app.ps1 -Action Test`，前端8文件58项、真实HTTP/MySQL后端8类50项全部通过，零失败/错误/跳过，含Vue和Maven clean/package。[用例及源码/JAR指纹](story-1-5/tests.json)。
- 独立测试库 `CAMPUS_VERIFY_PORT=8081 node scripts/verify-activities.mjs`：真实Edge注册、登录、保存/发布、退出，再用过期Cookie匿名从首页发现活动、刷新和打开详情；私有草稿过滤、真实0成功/16余位、两模式满额提示正确。浏览器纽约时区，阶段只使用服务端结果。[浏览器结果](story-1-5/browser.json)、[实际列表](story-1-5/list-1440.png)、[实际详情](story-1-5/detail-1440.png)。
- 同一脚本正常重启测试应用后，列表顺序、持久化字段及人数完全一致，serverTime重新读取；对比时有意排除可随真实时间推进的阶段/开始结束标记。没有回写时间恢复旧阶段。
- [交付JAR](story-1-5/delivery-jar.json)：前端打包，测试夹具/处理器不交付；旧迁移及固定依赖未修改。

## AC与覆盖

| AC | 实际覆盖 |
|---|---|
| 01–02 | anonymousListUsesNumericStableOrderAndNeverExposesDraftsOrAccountFields；公开字段白名单、草稿/不存在404；真实浏览器发现/详情；旧四组合发布回归 |
| 03 | confirmedIsTheOnlySeatTruthAndSlotsEnforceActivityUserOwnership；真实各状态记录与无记录0；capacityAndCountAlwaysShareOneSqlSnapshotDuringAtomicFixtureChanges（SQL夹具事务并发，不是报名并发验收） |
| 04 | exactBoundaryFunctionUsesServerInstantAndPersistentClosureWinsBeforeStart；allPublishedTimePhasesStayVisibleAndServerTimeIsFromDatabase；页面用服务器标记优先结束/开始，伪造电脑时间不改变展示 |
| 05 | bothModesReadActualFullCapacityWithoutCreatingApplicationFlows；页面满额/审核提示及截止优先；浏览器读取实际SQL夹具的两种满额活动 |
| 06 | publicReadsWorkWithAnExpiredCookieWhilePrivateRoutesRemainProtected；只读DTO、纯文本、400/404 JSON及旧CSRF/身份回归 |
| 07 | emptyReadModelUsesRealMysqlTemporaryIsolationWithoutClearingStoredData；页面加载/空/失败/重试/刷新；readsDoNotChangeBusinessRowsVersionsOrClosureFacts；不一致超额数据明确500，不伪造名额 |
| 08 | 正常重启后实际列表/详情持久化对比；原注册/会话/草稿/发布回归 |
| 09 | 最小V4、无对外报名/造数据接口；全部真实测试与交付检查 |

公开查询的容量、CONFIRMED计数和serverTime来自同一SELECT。读取registration_closed_at但不写入；slot/attempt的组合FK保证同活动及当前指针归属。新增结构只供当前读模型及未来写故事复用，不预建退出/通知。

## 真实失败与修复

后端首轮9项有7项通过：临时表同名LIKE导致别名冲突，改为带source别名的空CTAS隔离；CHECK约束确实拒绝非法状态，但当前驱动异常类型为UncategorizedSQLException，测试改为核对DataAccessException及真实ck_attempt_state原因。后续10项通过。页面首次10项有9项通过，加载断言早于Vue挂载后的渲染tick；等待实际渲染后10项通过。以上未修改业务读取结果或清库。

真实空结果通过私有连接的MySQL临时空表执行生产查询验证，结束后只移除TEMPORARY表，存量记录数量不变；不是清空共享测试库，也不将临时隔离说成另一个空数据库HTTP实验。空/失败页面使用客户端假响应验证交互，不能代替MySQL计数/快照证据。

SQL报名夹具不代表用户通过报名、审核或退出流程；末位名额并发、退出待审业务联动、取消沉底等仍由后续故事验收。当前没有报名按钮、搜索、筛选、分页或取消入口；不改变既有规划。日志与凭据只在K盘.local，截图为随机测试账号/活动和SQL测试夹具。实施卡done、冲刺故事review，无defer，未另建干净源码副本。
