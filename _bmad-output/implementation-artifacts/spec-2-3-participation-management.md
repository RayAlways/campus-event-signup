---
title: 发起者查看参加申请和当前成功名单
type: feature
created: 2026-12-06
status: done
completedOn: 2026-12-06
route: inline-lightweight
baseline_commit: 95c269f6089f69eea1ccf336536e72981e00d58e
story_key: 2-3-发起者查看参加申请和当前成功名单
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="沿用D-025的9组AC及A-5、D-052契约；D-060免重复实施卡确认">

## Intent

让发起者从活动详情进入参加管理，以同一聚合响应切换申请记录和当前成功名单，掌握实际人数与名额。每次尝试独立保留，名单仅当前CONFIRMED；不实现通过/拒绝等未来写操作。

## Boundaries & Constraints

身份和owner只取会话及数据库；匿名401、他人已发布活动403、不可见/不存在404、本人草稿409 ACTIVITY_NOT_PUBLISHED。GET只读且no-store，不造回执、不锁活动、不改版本/指针/顺序。一次SQL读视图形成活动、汇总和集合，复用公开活动投影与数据库UTC时点。原submittedAt/applicationSeq数值升序由服务端排列，ID/版本/序号传字符串。成功名单用户可见字段仅用户名、昵称、状态；申请另显原提交时间和当前/历史标记。纯文本渲染，登出/切人/切活动清除私人数据和迟到响应；只做电脑端。无迁移/依赖、分页/导出、未来退出/通知结构或伪审核按钮。

## I/O & Edge-Case Matrix

| 场景 | 前置/输入 | 预期 |
|---|---|---|
| 空与真实报名 | 本人已发布，无记录/真实PENDING及CONFIRMED | 200，空集合或真实记录；只当前CONFIRMED入名单，PENDING不占位 |
| 历史与稳定顺序 | 同人多次、同刻序号2/10、未来状态仅SQL夹具 | 每轮独立；当前标记准确；人数不计终态历史，名单只三类可见字段 |
| 并发与快照 | 原子改变容量/状态的测试库事务并行真实HTTP读 | 容量、人数、余位和集合始终一致；不拼接多个HTTP或SQL快照 |
| 权限和参数 | 匿名/他人/本人草稿/私有草稿/ownerId参数 | 401/403/409/404/400，错误不泄露私人记录 |
| 时间与只读 | 截止/开始后重复查询 | 记录不变；开始后待审提示处理已截止，无自动批准/删除 |
| 网络/SQL失败 | 失败、401、切人/活动后的迟到响应 | 显示真实错误，不伪装空集合或保留上一私人名单；SQL503 |
| 刷新与重启 | 已有前置故事真实报名/申请 | 名单/尝试原ID时间顺序状态保留；旧Session失效需登录 |

</frozen-after-approval>

## Code Map

- `activity/PublicActivityReader.java`：复用当前字段/时间/名额投影，将project设包可见供管理单SQL复用。
- `activity/ParticipationManagementReader.java`、`web/ParticipationManagementController.java`：新增单SQL只读聚合及精确认证路由。
- `activity/EnrollmentService.java`、`components/ParticipationPanel.vue`：本人读取增canManage布尔能力，提供本人入口，不向公开DTO加owner身份或让每人下载管理列表。
- `frontend/src/views/ParticipationManagementView.vue`、`api/participationManagement.js`：加载、错误、两视图及私人数据生命周期；复用现有UI、Session、HTTP封装。
- `web/PageController.java`、`frontend/src/router/index.js`、`views/LoginView.vue`：真实SPA路径、受限站内登录返回。

## Tasks & Acceptance

- [x] `docs/api-contract.md`及后端reader/controller/security：记录canManage增量并实现同SQL聚合和资源权限，不新建业务结构。
- [x] 管理页、报名面板、路由/登录与样式：本人入口、申请/名单切换、空/失败/处理截止及私人数据清除。
- [x] `ParticipationManagementIntegrationTests.java`及对应前端测试：覆盖矩阵及只读/并发/字符串/隐私，保留原报名回归。
- [x] `scripts/verify-management.mjs`及验证记录：一次集中评审，最终完整Test，真实Edge及正常重启，保存指纹并推送分支。

Given前置1.1–2.2，when执行正式2.3的9组AC，then发起者读到同一快照的真实申请和当前成功名单，未产生未来审核或退出写能力。未来终态/重报仅独立测试库夹具，明确记录。

## Implementation Notes

D-060主代理实施与一次集中评审；基于已验证但未合并的2.2分支，不擅自合并main。Epic2上下文缓存有效。无意图缺口或不可逆迁移。canManage为现有私人投影的布尔能力，避免公开ownerId与额外管理权限探测请求。

## Review Triage Log

一次集中独立只读静态评审已核对9组AC、单SQL聚合/权限/排序、canManage、私人视图生命周期、测试夹具和真实浏览器前提，未发现确定缺陷，无defer。评审未运行测试。

## Verification

`scripts/app.ps1 -Action Test`一次最终完整；真实HTTP/MySQL并发读取和SQL故障，相关前端用例。测试库8081运行`node scripts/verify-management.mjs`，实际页面空态/申请/名单/权限/刷新和正常重启。测试、夹具与未完成项如实记录，不伪造使用者验收或实验A。

相关前端3文件39项已实际通过；尚待集中评审与最终完整Test/浏览器。自查在运行编译前修正测试HTML标记的字符串转义；无执行失败伪记为通过。

首次完整Test前端92项通过；后端77项中76通过、1失败、0错误/跳过：空管理页用例误把API路径作为HTML页面检查。已将测试请求改为真实SPA路径；生产实现未改，待复跑。首轮日志保留于K盘.local/run/story-2-3-first-tests.log。

最终完整前端92/真实HTTP与MySQL后端77、Vue/Maven构建通过；真实Edge入口、空态、申请/三列名单、单聚合请求、403及正常重启后两种稳定聚合相等通过。见[验证记录](../../docs/verification/story-2-3.md)。无新依赖/迁移或未来写能力，保留原main与待合并分支的区别。
