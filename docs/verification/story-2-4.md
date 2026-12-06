---
title: Story2.4 参加申请通过与拒绝验证
created: 2026-12-06
status: merged
mergedOn: 2026-12-06
mergeCommit: f4849cb146c84c44474be2c46144d8dd3cd19699
branch: feature/2-4-review-applications
baseline: 3d002fda5e7cd6e459ef7674353570a91fc98c11
---

# 发起者通过或拒绝参加申请

2026-12-06更新：本阶段已通过[PR #5](https://github.com/RayAlways/campus-event-signup/pull/5)合并main；下文保留当时实现/验证时点的分支状态及限制，待合并描述由本次更新完成。用户试用反馈和实验准备见[Sprint1评审](../sprint-1-review.md)。

已实现[实施卡](../../_bmad-output/implementation-artifacts/spec-2-4-review-applications.md)及正式Story2.4的9组AC。管理页对明确尝试确认通过/拒绝，参加者可在原详情读取成功或最近拒绝/理由。新增V5仅给现有attempts加审核人FK、审核时间及可选理由；原迁移/依赖不改，无退出/通知/重报结构。当前分支承接2.2/2.3，三条故事review待合并；main仍是1.1–1.5及2.1。剩余12条故事及完整NFR、真实使用者、实验A和冲刺评审复盘未完成。

## 实际验证

- 一次集中独立只读静态评审未发现确定缺陷，无defer；评审未运行任何测试或构建。已有页面相关32项通过，新增场景后相关前端44项通过；一次最终完整`scripts/app.ps1 -Action Test`：前端10文件104项、真实HTTP/MySQL后端11类88项，零失败/错误/跳过，Vue构建与Maven clean/package通过。[用例及源码/JAR指纹](story-2-4/tests.json)、[交付夹具排除](story-2-4/delivery-jar.json)。
- 新增11个真实后台审核用例与12个前端用例。V5实际由Flyway迁移，已验证真实字段/FK、原数据未审核时null、审核人只取owner会话、审核版本+1及原提交时间/序号和活动配置版本保持。
- 通过仅对当前PENDING且版本匹配生效；发起者可手动申请并审核自己的申请，仍受名额和时限限制。满额不能通过，但可拒绝；拒绝清指针保留REJECTED历史，不改变成功人数，不允许拒绝移除已CONFIRMED者。
- 拒绝理由缺省/null、Unicode空白、500个emoji边界实际通过；501码点、类型非法、原始JSON孤立代理项、伪造审核人/状态/时间或非法版本为400且无变更。仅owner/本人投影返回理由，公开与成功名单不含理由；CapturedOutput未记录测试理由。运行前自查修正测试用的Unicode/JSON转义，没有把未执行代码记作通过。
- 最后一席对两份真实PENDING并行审核，最终2请求×3轮：每轮1个200 CONFIRMED、1个409 CAPACITY_FULL，失败申请仍PENDING且无审核信息，成功名单1行。[审核竞争结果](story-2-4/review-races.json)。同一尝试通过/拒绝竞争仅一个200、另一个STATE_CONFLICT；同键同载荷并发重放一份结果。跨活动同actor/key竞争，失败一方的状态/审核信息/指针/名额整体回滚，无第二个成功回执。
- 报名截止后仍可审核，活动开始等于边界由生产共用函数拒绝；真实活动锁等待跨开始、慢回执写后跨开始均REVIEW_CLOSED并整体回滚（慢写探针确认已执行）。真实SQL故障分别验证通过和拒绝回滚，2秒锁超时503后同key恢复。原成功回执在模式/开始/状态变化后仍200重放，同键异载荷/动作拒绝。
- 未来新轮次/模式变化使用明确SQL夹具，仅验证旧审核不影响新指针及原回执优先，不将其当作撤回、重报或模式切换已实现。
- 原流程回归包括先到先得末席10请求×3轮[结果](story-2-4/direct-enrollment-races.json)、满额审核提交3个PENDING[结果](story-2-4/pending-concurrency.json)、管理聚合30次并发快照[结果](story-2-4/management-snapshot.json)。均为本轮最终实测，不声称50×20完整NFR验收。
- `CAMPUS_VERIFY_PORT=8081 node scripts/verify-review.mjs`已在实际Edge/测试库通过：创建容量1审核活动、两人真实PENDING；owner手动选后提交者通过，实际POST已提交200后故意中断响应，管理聚合查询恢复真实成功，只有一次审核POST；另一个通过请求满额409，页面仍允许拒绝。
- 真实页面对另一人填写带HTML标记的测试理由并拒绝200；本人刷新显示REJECTED与裁剪后的字面文本，无img执行；另一参加者、公开DTO及成功名单无理由。原提交顺序保持。正常重启后owner及两申请人重新登录，当前成功与最近拒绝的完整私人投影、稳定管理聚合（仅剔除每次serverTime）一致；两个原审核key/body均200回放，不再占位或提版本。[浏览器结果](story-2-4/browser.json)、[成功名单](story-2-4/approved-roster.png)、[本人拒绝结果](story-2-4/rejected-result.png)。两张桌面截图已检查。

## AC对应

| AC | 实际覆盖 |
|---|---|
| 01 | ownerMayReviewTheirOwnPendingApplicationAndPreservesOriginalOrderAndConfiguration；真实选中后申请通过、名单及本人成功 |
| 02 | rejectingAtFullCapacityKeepsHistoryAndPrivateOptionalUnicodeReasons；invalidReasonsAndForgedControlsLeaveEveryReviewFieldAndReceiptUntouched；真实满额拒绝及理由 |
| 03 | cutoffAllowsExistingReviewButStartedModeAndOldPointerRejectFreshCommands；exactStartBoundaryRejectsWhileThePreviousInstantAllowsReview；锁等待/最终写跨开始 |
| 04 | lastSeatConcurrentReviewsAcrossThreeRoundsOnlyConfirmOneApplicant；sameAttemptConflictsAndIdenticalReceiptsNeverApplyTwice；后提交者手动通过不强制FIFO |
| 05 | 同键/异意图/跨活动竞争、原回执优先模式/状态/时间；明确未来轮次SQL夹具与前端原请求保留 |
| 06 | 当前成功与无当前指针的最新REJECTED/理由/时间；旧拒绝不遮盖新当前；报名未知响应后已被拒绝也能结束不确定提示 |
| 07 | csrfOwnershipTargetMembershipAndPrivateReasonBoundariesRemainEnforced；401/403/404、伪造字段400，真实理由可见范围与纯文本 |
| 08 | sqlFailuresAndLockTimeoutRollBackBothApprovalAndRejection；lockWaitAndSlowReceiptCrossingStartRollBackAllReviewWrites；实际正常重启及两种原回执 |
| 09 | 最终88/104与原报名/管理/身份/草稿/发布回归；真实SQL/HTTP/Edge，无未来写能力 |

## 实现与阶段边界

审核先锁活动根、核实owner及attempt活动归属，再查成功回执；新执行还要求当前指针/PENDING/expectedVersion、当前审核模式、未开始。锁后、分配前、回执写后独立取DB UTC；尝试、审核人/时间/理由、拒绝清指针和成功回执在同一READ_COMMITTED事务，配置版本不变。跨活动唯一回执冲突先整体回滚，再独立校验原回执。成功人数仍仅CONFIRMED计数。

本人/管理查询沿用原单SQL快照补审核字段，未向公开或RosterEntry加理由；审核人ID只持久化不对外增加账号资料。管理页面须选明确尝试并确认，未知结果先读当前聚合，查询失败不再POST；原key/body在未知及CSRF失败后保留。成功回执后仍读真实状态，切身份/活动清理私人输入与迟到响应。本人当前记录优先，最近拒绝不等于未曾申请；本阶段无重报按钮。

测试账号、理由和图片均为独立测试库合成数据；凭据、Cookie、CSRF及日志仅在K盘.local。没有虚构人的验收、组员工作、冲刺评审或实验A。实施卡done、故事review，未自动合并main。Sprint1候选功能现已形成发布→报名/申请→名单/审核→本人结果闭环，建议下一步先阶段合并与真实冲刺小结，再落实实验A的2.5/2.6操作者/顺序/模型和计量，尚未编码这两条对照任务。
