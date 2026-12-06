---
title: Story2.2 审核申请与待审结果验证
created: 2026-12-06
status: merged
mergedOn: 2026-12-06
mergeCommit: f4849cb146c84c44474be2c46144d8dd3cd19699
branch: feature/2-2-approval-applications
baseline: 75dd69d4981c7935a8a7179e5f5b0c6e147f4590
---

# 提交参加审核申请并查看待审状态

2026-12-06更新：本阶段已通过[PR #5](https://github.com/RayAlways/campus-event-signup/pull/5)合并main；下文保留当时实现/验证时点的分支状态及限制，待合并描述由本次更新完成。用户试用反馈和实验准备见[Sprint1评审](../sprint-1-review.md)。

已完成[实施卡](../../_bmad-output/implementation-artifacts/spec-2-2-approval-applications.md)及正式Story2.2的9组AC。相同报名端点按服务端模式创建CONFIRMED或PENDING，不新增端点、依赖或迁移。当前分支从最新main建立，包含2.2增量，尚未合并main。其他14条故事及完整NFR、真实使用者反馈、实验A与冲刺评审复盘仍未完成。

## 实际验证

- 一次集中独立只读静态评审未发现确定缺陷，未defer；评审代理没有运行测试。主代理执行报名面板定向测试19项通过，再执行一次最终完整`scripts/app.ps1 -Action Test`：前端9文件78项、真实HTTP/MySQL后端9类69项，零失败/错误/跳过。Vue构建、Maven clean/package及交付JAR夹具排除检查通过。[测试用例和源码/JAR指纹](story-2-2/tests.json)、[交付检查](story-2-2/delivery-jar.json)。
- 新增后端8个审核路径测试、前端8个UI用例。两种报名模式×两种退出策略均实际提交验证：直接报名CONFIRMED占位，审核申请PENDING不占位，发起者自申请也不自动通过。
- 真实MySQL中容量1、已有1个CONFIRMED夹具的活动，3个独立已登录用户同时通过真实HTTP提交：3个201 PENDING、原成功人数仍1、剩余0，原序号1之后分配互异序号2/3/4。[并发记录](story-2-2/pending-concurrency.json)。该CONFIRMED由测试夹具建立，不将其冒充未来审核功能。
- 同人异key并发2请求仅一条新申请，同key并发2请求仅一份原结果；跨活动同key并发2请求，失败目标无槽位/尝试残留，换新key后序号1。测试中模拟后续状态变化后，原PENDING回执仍201重放，而本人GET显示数据库当前CONFIRMED，不用旧回执覆盖当前事实；该变化是明确的测试夹具，不声称审核或模式切换已实现。
- 审核模式的真实SQL失败、2秒锁超时、锁等待跨截止、慢回执写后跨截止，均验证整条事务回滚。时间推进后新请求拒绝，原PENDING保留，processingClosed仅派生；本人读取不自动审核或删除。
- 回归原先到先得最后一席10请求×3轮，每轮1个201、9个CAPACITY_FULL、落库1个成功及槽位。[本轮回归原始记录](story-2-2/direct-enrollment-races.json)。此轮不是50×20完整NFR验收。
- `CAMPUS_VERIFY_PORT=8081 node scripts/verify-approval.mjs`已在真实Edge及独立测试库通过：页面创建/发布审核活动，发起者手动PENDING；第二人实际POST已提交201后故意中断响应，页面通过本人GET恢复PENDING，仅1次POST且不留重复申请按钮。普通活动成功人数0、剩余1；使用上述真实已满夹具的页面，过时直接报名意图409，合法申请201 PENDING后人数仍1、剩余0。[浏览器结果](story-2-2/browser.json)、[待审页面](story-2-2/pending.png)、[满额待审页面](story-2-2/full-pending.png)。截图已逐张检查，维持电脑端布局。
- 正常重启后旧Session401，分别重新登录并返回原活动，普通与满额申请的本人投影（ID、状态、原时间、序号、版本、指针投影）完全相同，原key/body回执201重放且无自动占位。

## AC对应

| AC | 实际覆盖 |
|---|---|
| 01、06 | bothExitPoliciesKeepApplicationsPendingAndDirectEnrollmentConfirmed；pendingSessionCsrfPrivacyAndForgedFieldsRemainProtected；浏览器发起者手动申请 |
| 02 | fullApprovalActivityAcceptsMultiplePendingRequestsWithoutUsingAnySeats；真实满额页面201且不占位；未将后续退出释放交错写成已测 |
| 03 | pendingNewRequestBoundariesAndReadOnlyExpiryKeepTheOriginalApplication；pendingLockWaitAndSlowReceiptCrossingDeadlineRollBackAllWrites；原精确边界函数测试保留 |
| 04 | pendingSamePersonRacesAndReceiptsKeepOriginalIntentAndCurrentReadTruth；pendingCrossActivitySameKeyRaceRollsBackLosingObjectsAndSequence；前端原请求恢复 |
| 05 | 两种按钮/状态、满额申请UI、开始后派生提示；服务端意图409及原回执之后重读当前状态 |
| 07 | pendingSqlFailureAndLockTimeoutLeaveNoPartialApplicationAndCanRetry；跨截止回滚；真实201后中断响应并GET恢复 |
| 08 | 真实正常重启、重新登录、普通/满额投影相等及原回执重放 |
| 09 | 最终69/78、原直接报名/末席竞争/身份/草稿/发布/发现回归、无依赖/迁移/未来端点 |

## 实现与限制

只有直接报名分支检查可用名额和旧候补保护；审核分支在同样根锁、时限和事务中写PENDING。原受理时间/活动内序号、唯一槽位、成功回执和配置版本规则保持。本人读取沿用原单SQL快照，PENDING始终hasParticipation=false，开始后只显示处理已截止。

前端将当前PENDING也视作申请已受理，未知结果及重试前查询不再因未成功占位而多发POST；旧命令仍保留key/body及原模式意图。所有展示状态从本人GET读取，原PENDING回执不能遮盖当前事实。无新审核/撤回/退出/重报/通知按钮或模拟数据。

首次定向检查误用npm test，仓库没有该命令，未执行测试；改用现有test:unit后19项通过。完整Test一次通过，没有重复干净重建。全部运行日志、凭据和会话值仅留K盘.local；提交的记录和图片均为合成测试账号。实施卡done，故事review，待合并main；不冒充人工使用者验收或冲刺评审。
