---
title: Story1.3 活动草稿验证
created: 2026-12-05
status: merged
mergedOn: 2026-12-06
mergeCommit: 48a8ec07c30f5016d8f0f369a1ceae19d0f57066
branch: feature/1-3-activity-drafts
baseline: cf5aaa9ec2079417d27d03a498207ebc5d32e045
---

# 本人活动草稿验证

2026-12-06更新：本阶段已通过[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)合并main。下文保留12月5日验证时点的分支、进度及测试记录；其中“待合并”描述已由本次合并完成，不代表新的测试或冲刺评审。

已实现[Story1.3实施卡](../../_bmad-output/implementation-artifacts/spec-1-3-activity-drafts.md)及原9组AC。当前分支基于尚待合并的登录阶段，包含注册、登录退出和草稿；未合并main。其余18条故事、完整NFR、真实使用者验证及实验A尚未完成。

## 本轮执行与证据

按用户D-060采用轻量流程：直接实施、一次集中独立静态评审、修补后一次完整Test构建。没有另建干净源码副本，也没有重跑旧的整套Verify；不将此前故事的干净复现当作本轮结果。

- `./scripts/app.ps1 -Action Test`：前端6文件44项、真实HTTP/MySQL后端6类28项，零失败/错误/跳过；包含Vue构建、Maven clean/package及注册/会话回归。见[测试用例与源码指纹](story-1-3/tests.json)。
- 独立测试库上的 `CAMPUS_VERIFY_PORT=8081 node scripts/verify-drafts.mjs`：真实Edge注册/登录、空草稿201、非法编辑400保留输入、合法编辑200、列表与刷新恢复；浏览器采用纽约时区，输入/显示仍为北京时间，UTC往返一致；说明中脚本作为文本不执行。
- 同一脚本使用app.ps1正常重启测试库应用，旧会话401；重新登录后ID、字段、DRAFT状态和版本完全一致。见[浏览器及重启结果](story-1-3/browser.json)、[实际页面](story-1-3/drafts.png)。
- [交付JAR检查](story-1-3/delivery-jar.json)：前端已同源打包，包含本轮RollbackFixture在内的测试夹具均未进入交付。

仅新增activities、command_receipts；V1及固定依赖未修改，未清库。容量固定为数据库/DTO共同可表示的1–2147483647。私有草稿始终按Session/owner读取；当前没有发布/公开活动端点，不能据此声称未来公开列表已验证过滤草稿。

## AC与实际检查对应

| AC | 实际覆盖 |
|---|---|
| 01–02 | emptyDraftIsPrivateNullableAndSameTitleDoesNotImposeUniqueness；真实Edge空草稿、未命名占位、编辑和刷新 |
| 03–04 | invalidFieldsAndTimeCombinationsRejectEntireEditAndKeepVersion、fullFieldsUnicodeBeijingAndPastTimesRoundTripWithoutClosingDraft；页面400保留输入、北京时间往返与纯文本 |
| 05 | anonymousAndCsrfCannotReadOrMutateDrafts及跨用户404/伪造字段400；已非草稿的新写409 |
| 06 | receiptsReplayOriginalResultsBeforeVersionChecksAndCanonicalizeTimes、concurrentSameKeyCreationAndStaleEditsCommitOnlyOnce、duplicateKeyAcrossActivityTransactionsRollsBackTheLosingEdit；前端未知结果保留原请求 |
| 07 | failureAfterReceiptInsertRollsBackBothBusinessAndReceipt、realLockTimeoutReturnsRetryableFailureWithoutPartialWrite；验证真实SQL错误/锁超时503及无孤立回执 |
| 08 | 真实Edge刷新及正常重启重新登录后的完整对象相等 |
| 09 | onlyCurrentTablesExistAndMissingKeyIsRejected、当前全部身份回归和交付JAR检查 |

## 评审及真实返工

一次独立集中静态评审发现1项有效问题：首次保存结果未知后，再次重试若获取CSRF失败，原实现会丢掉原请求键。已改为在成功确认前持续保留原命令；前端测试实际执行“响应丢失→CSRF失败→成功”并断言三次key/body不变。无延期项。

首次Vue定向检查因option标签笔误不能编译，修正后发现一条测试误把null选项的DOM值当成空字符串；改为检查“未设置”显示及实际提交null。最终完整Test中的7项新增页面测试全部通过。

浏览器首轮页面检查通过，正常重启也完成，但Node同步等待子进程输出管道超时；仅调整验证脚本为忽略子进程输出后重跑浏览器并通过。该修补未改变应用或构建脚本，未重跑完整Test。最终提交核对业务backend/frontend子树与Test记录一致；验证脚本变更由实际浏览器运行验证。

日志、Cookie、CSRF、数据库密码仅保留在K盘.local，不提交。证据账号均为独立测试库中的随机测试账号；成功数据保留。实施卡done、冲刺故事review待审阅合并，不将一次故事验收写成整个项目完成。
