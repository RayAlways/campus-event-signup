---
title: Story1.4 发布活动验证
created: 2026-12-05
status: merged
mergedOn: 2026-12-06
mergeCommit: 48a8ec07c30f5016d8f0f369a1ceae19d0f57066
branch: feature/1-4-publish-activity
baseline: b750f1ea5309a0ed904139ce736a1108871048a5
---

# 发布活动与最小公开详情

2026-12-06更新：本阶段已通过[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)合并main。下文保留12月5日验证时点的分支、进度及测试记录；其中“待合并”描述已由本次合并完成，不代表新的测试或冲刺评审。

已实现[实施卡](../../_bmad-output/implementation-artifacts/spec-1-4-publish-activity.md)及正式9组AC。当前分支基于草稿阶段，包含Story1.2–1.4，尚未合并main。新增V3仅为activities.published_at；旧迁移/依赖不改，没有报名/通知表或公开列表。

## 实际验证

沿用D-060轻量流程：主代理实施，一次集中独立静态评审未发现确定缺陷；定向测试通过后，一次完整Test构建和一次真实浏览器/正常重启检查，无重复干净目录重建。本轮没有应用返工或延期项。

- `scripts/app.ps1 -Action Test`：前端7文件51项、真实HTTP/MySQL后端7类40项，零失败/错误/跳过；含注册、会话、草稿回归、Vue构建及Maven clean/package。[测试用例、源码与JAR指纹](story-1-4/tests.json)。
- 独立测试库 `CAMPUS_VERIFY_PORT=8081 node scripts/verify-publish.mjs`：实际Edge注册/登录、空草稿发布400、未保存修改阻止发布、完整保存/发布200、原ID/版本、公开链接、匿名草稿404与已发布200、纯文本及私人信息隔离。
- 同一脚本正常重启测试库应用：旧会话401，匿名公开详情完全保持；重新登录后原成功回执200，新的重复发布409、原草稿404、草稿列表不再包含已发布活动。[浏览器及重启结果](story-1-4/browser.json)、[真实匿名页面](story-1-4/public.png)。
- [交付JAR](story-1-4/delivery-jar.json)：同源前端存在，含本轮PublicationFixture在内的测试处理器/夹具未交付。

## AC对应

| AC | 实际证据 |
|---|---|
| 01、04 | allFourIndependentCombinationsPublishSameIdAndExposeOnlyPublicFields：四种模式/策略组合、DB发布时间、原ID与版本；真实页面发布 |
| 02 | everyMissingRequiredFieldIsAFieldErrorAndLeavesTheDraftUntouched；前端未保存保护、400保留输入；真实空草稿400 |
| 03 | expiredDraftsStayEditableAndOpenOrFutureRegistrationCanPublish；waitingForTheRootAcrossDeadlineRechecksRealDatabaseTime；finalDeadlineCheckRollsBackAWriteThatCrossedDuringReceiptInsert（探针确认实际进入慢回执插入后再跨截止） |
| 05、07 | publicationRequiresOwnerSessionAndCsrfAndAcceptsOnlyControlFields；公开字段白名单、草稿/不存在404；真实匿名详情及纯文本 |
| 06 | successfulReceiptReplaysBeforeNewStateAndDeadlineChecks；savedVersionAndCommandKindArePartOfThePublicationIntent；并发同/异键、保存与发布竞争、跨活动同键的3项测试；前端未知结果经过CSRF失败仍保持原key/body/版本 |
| 08 | sqlFailureAndActualLockTimeoutLeaveNoPartialPublicationAndOriginalKeyCanRetry；最终截止检查回滚；真实正常重启/原回执 |
| 09 | 完整40项后端及51项前端回归、最小表集合、交付JAR和真实浏览器链 |

最小公开详情暂不返回人数/未来公告取消字段，不显示假报名按钮或剩余名额。接口时间UTC微秒，页面北京时间；身份取Session、owner权限先于成功回执，回执先于新执行的状态/截止/版本检查。跨活动同键唯一冲突在失败事务结束后另行读取回执；错误/锁超时/最终跨截止均整体回滚。

源码及交付JAR与Test记录一致，后续只有文档/证据收尾。日志、Cookie、CSRF、真实数据库密码仅在K盘.local；公开证据使用随机测试账号。其余17条故事、完整NFR、实验A、真实使用者及课程复盘仍未完成。实施卡done、冲刺故事review待审阅合并。
