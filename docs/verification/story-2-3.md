---
title: Story2.3 发起者申请与成功名单验证
created: 2026-12-06
status: merged
mergedOn: 2026-12-06
mergeCommit: f4849cb146c84c44474be2c46144d8dd3cd19699
branch: feature/2-3-participation-management
baseline: 95c269f6089f69eea1ccf336536e72981e00d58e
---

# 发起者查看申请和当前成功名单

2026-12-06更新：本阶段已通过[PR #5](https://github.com/RayAlways/campus-event-signup/pull/5)合并main；下文保留当时实现/验证时点的分支状态及限制，待合并描述由本次更新完成。用户试用反馈和实验准备见[Sprint1评审](../sprint-1-review.md)。

已实现[实施卡](../../_bmad-output/implementation-artifacts/spec-2-3-participation-management.md)及正式Story2.3九组AC。新增只读GET participation-management，复用V4与公开活动投影；本人状态增canManage能力，仅本人显示管理入口，无公开ownerId、审批/退出写操作、新依赖或迁移。当前分支承接尚未合并的2.2；main仍包含1.1–1.5及2.1，2.2/2.3故事review待合并。其余13故事、完整NFR、实验A、真实使用者反馈及冲刺评审复盘未完成。

## 实际验证

- 一次集中独立只读评审未发现确定缺陷，无defer；评审未执行构建或测试。相关前端3文件39项通过。最终完整`scripts/app.ps1 -Action Test`前端10文件92项、真实HTTP/MySQL后端10类77项，零失败/错误/跳过；Vue构建、Maven clean/package及交付夹具排除通过。[测试用例/源码/JAR指纹](story-2-3/tests.json)、[交付检查](story-2-3/delivery-jar.json)。
- 首次完整运行前端92通过，后端77项中1项失败：新空管理页测试错误把/api地址当HTML页面检查。仅修正测试的SPA路径后完整复跑通过，生产实现未因此改变。未将首轮写成全通过；首轮日志仅在K盘.local，失败摘要也保留于tests.json和实施卡。运行前自查另修正测试字符串转义，没有伪造编译或测试运行。
- 新增8个真实后台测试：空集合与canManage、实际先到先得/审核申请、终态/多轮SQL夹具与数值顺序、资源权限、时间推进/只读性、并发一致快照、未提交写不阻塞已提交快照、实际SQL故障503。新增14个前端用例（管理页11、入口2、登录返回1），验证视图复用、三列名单、纯文本、失败/空态、切人/活动及迟到响应清除。
- 同一SELECT形成活动、汇总、申请和名单；根活动数据、CONFIRMED子查询、用户记录、全部历史及当前指针同一InnoDB语句读视图。最终30次真实HTTP GET与持续原子SQL夹具事务并行，所有响应的容量、人数、余位与集合一致；实际提交次数见[并发快照记录](story-2-3/concurrent-snapshot.json)。夹具成对变更容量/状态，不将它写成生产审核或扩容能力。另验证持有未提交活动写时GET立即读取已提交容量；读取本身不锁根、不写回执。
- 独立测试库SQL夹具构造同人历史与当前尝试、PENDING/CONFIRMED/REJECTED/EXITED/WAITLISTED；同刻序号2、3、10、11、12按数值排序，版本9007199254740993保持字符串。名单仅当前CONFIRMED，历史不重复计数；未来状态是明确夹具，不冒充审核/退出/重报已实现。
- 原报名回归继续通过：先到先得最后一席10请求×3轮每轮仅1成功，[最终结果](story-2-3/direct-enrollment-races.json)；审核模式容量1已有1个成功夹具，3个并发申请均PENDING且不占位，[最终结果](story-2-3/pending-concurrency.json)。不是完整50×20/NFR验收。
- `CAMPUS_VERIFY_PORT=8081 node scripts/verify-management.mjs`已在实际Edge与测试库通过：本人详情入口→空申请/空名单；真实参与者先到先得201后发起者刷新显示成功1/余位1；申请与名单切换不再请求（初次1次聚合GET，主动刷新后累计2次）。另创建审核活动，真实201 PENDING，管理页待审1/成功0/余位2。参与者无管理入口，直接打开管理页的接口403且无名单。[浏览器结果](story-2-3/browser.json)、[成功名单](story-2-3/roster.png)、[待审申请](story-2-3/applications.png)。两张电脑端截图均已检查。
- 正常重启后旧Session401，页面清除名单并显示登录入口；真实登录及安全返回参加管理后，直接报名和审核申请两份聚合的稳定字段完全一致。仅剔除每次读取必然变化的activity.serverTime后比较，原ID/时间/序号/版本/状态/指针投影/人数均保持。

## AC对应

| AC | 实际覆盖 |
|---|---|
| 01 | ownerReadsEmptyPublishedActivityAndPrivateCapabilityWithoutLeakingOwnerId；真实本人入口、空集合及两视图 |
| 02、03 | realDirectRegistrationsAndPendingApplicationsProduceTheCorrectViews；testOnlyHistoryFixturesStayDistinctAndNumericallyOrderedWithPrivateFieldsExcluded；名单三可见列、PENDING不入名单 |
| 04 | oneStatementSnapshotStaysConsistentWhileTestOnlyTransactionsChangeCapacityAndState；managementReadsTheCommittedSnapshotWithoutWaitingForAnUncommittedActivityWrite；30次GET实际记录 |
| 05 | authenticationOwnershipDraftVisibilityAndForgedQueryControlsAreEnforced；匿名401、已登录他人403、未知/他人草稿404、本人草稿409；真实参与者管理页403 |
| 06 | closingAndStartingOnlyAffectDerivedHintsAndAllReadsLeaveBusinessRowsUntouched；同刻数值排序；前端处理已截止仍保留PENDING |
| 07 | 实际SQL错误503；业务行/版本/指针/回执不变；前端加载/失败/空、切人/切活动/登出与迟到响应，昵称纯文本 |
| 08 | 实际刷新、正常重启、重新登录和两种活动稳定聚合相等 |
| 09 | 最终77/92、实际并发与浏览器、原流程回归，无未来写入口或结构 |

## 实现与阶段边界

共用PublicActivityReader的字段、数据库UTC阶段和名额投影；在同一查询先核对owner及活动发布状态，再构建私人记录。成功人数仍为CONFIRMED计数，且与当前名单核对，异常数据明确失败不伪装空集合。申请与名单按服务器顺序展示，无客户端重新排序或身份参数。

前端同一响应切换两个视图；手动刷新、活动/身份变更先清理旧数据并递增请求序号，过时响应不能重新填入私人名单。本人GET的canManage布尔值只控制入口显示，服务端仍独立校验权限；登录返回严格限制站内活动数字ID及管理子路径。页面不新增尚未实现的通过/拒绝/退出/导出按钮。

退出待审与审核理由的实际写入由后续故事接入，本阶段对应引用明确null。当前只交付读取，不声称人类用户验收、真实组员贡献、冲刺复盘或实验A已完成。日志、凭据、Cookie及CSRF仅在K盘.local，提交的图片与身份均为合成测试数据。实施卡done，故事review，未自动合并main。
