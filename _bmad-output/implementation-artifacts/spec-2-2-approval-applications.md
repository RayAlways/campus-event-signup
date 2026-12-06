---
title: 提交参加审核申请并查看待审状态
type: feature
created: 2026-12-06
status: done
completedOn: 2026-12-06
route: inline-lightweight
baseline_commit: 75dd69d4981c7935a8a7179e5f5b0c6e147f4590
story_key: 2-2-提交参加审核申请并查看待审状态
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="沿用D-024的9组AC、D-023自申请及D-052契约；D-060免重复实施卡确认">

## Intent

在现有报名及本人查询中接通审核模式：明确提交参加申请，保存PENDING并展示尚未报名成功，满额仍受理且不占位。完整验收沿用正式Story2.2，不新增人工审核入口。

## Boundaries & Constraints

活动根锁及READ_COMMITTED事务中保存槽位、尝试、指针和回执；锁后、分配前、回执写后取数据库UTC复核，所有失败回滚。原成功回执优先新模式/时限，重放后查询当前事实。Session/CSRF、服务端身份、BIGINT字符串、原受理时间/序号及配置版本不变规则沿用2.1。复用V4无迁移；不增加申请材料、审核/撤回/退出/重报/通知。只做电脑端。

## I/O & Edge-Case Matrix

| 场景 | 输入/前置 | 预期与失败 |
|---|---|---|
| 正常/满额/自申请 | 两种退出策略、当前审核模式 | 201 PENDING、hasParticipation=false；人数和余位不变，无自动通过 |
| 重复/重试 | 同人并发、同/异key、跨活动key | 唯一当前；异key409 ALREADY_PARTICIPATING；同key原201，异意图409且无残留 |
| 新申请边界 | 未开放/截止/开始/持久关闭/模式意图不符 | 409；锁等待或最终写跨截止全部回滚 |
| 已有待审读取 | 截止后、开始后、原回执重放 | PENDING保留；processingClosed按开始派生，当前事实不被旧回执覆盖 |
| 权限/非法字段 | 匿名、伪造CSRF、代人/指定状态、草稿 | 401/403/400/404，私人no-store，无他人泄露 |
| 故障/未知响应 | SQL失败、锁超时、响应丢失 | 无半写；503可重试；本人GET核对，保留原key/body |
| 恢复与兼容 | 正常重启/重新登录、先到先得 | 原ID/时间/序号/回执不变；原直接报名及末席竞争仍通过 |

</frozen-after-approval>

## Code Map

- `backend/src/main/java/io/github/rayalways/campuseventsignup/activity/EnrollmentService.java`：同一enroll分支选择PENDING/CONFIRMED；复用根锁、回执和单SQL mine，不改变先到先得排队保护。
- `frontend/src/components/ParticipationPanel.vue`：模式按钮、满额审核提交、PENDING与processingClosed；现有未知结果恢复需将当前申请作为已受理依据。
- `frontend/src/api/enrollments.js`、`frontend/src/activityDisplay.js`：已支持两种模式控制字段和公开提示；保持契约。
- `backend/src/test/java/io/github/rayalways/campuseventsignup/EnrollmentIntegrationTests.java`：复用真实会话/MySQL与SQL故障/慢回执探针，增加审核模式验收；V4已允许PENDING。
- `scripts/verify-enrollment.mjs`：复用真实Edge、测试库保护及正常重启方式，新增审核验证脚本。

## Tasks & Acceptance

- [x] `docs/api-contract.md`、`EnrollmentService.java`：先记录2.2增量再实现模式分支，复用原事务且不改变直接报名回执。
- [x] `ParticipationPanel.vue`：审核模式入口、待审/处理截止展示与未知结果核对，沿用桌面样式。
- [x] `EnrollmentIntegrationTests.java`、`frontend/src/__tests__/ParticipationPanel.spec.js`：覆盖矩阵，保留先到先得回归。
- [x] `scripts/verify-approval.mjs`及验证文档：一次集中评审、最终完整Test、真实浏览器和重启，更新进度并推送分支。

Given已有2.1，when执行2.2的9组AC及矩阵，then两种模式正确分流，待审不占位且不被自动通过。满额用真实MySQL夹具构造现有成功名单，不声称未来审核/退出已实现。

## Implementation Notes

D-060采用主代理实施与一次集中静态评审。无意图缺口、不可逆迁移或依赖变更；新端点为零，复用原报名/本人读取。当前只新增PENDING路径及页面，测试夹具保留测试作用域。

## Review Triage Log

一次集中独立静态评审未发现确定缺陷；复核PENDING分支、根锁/回执/时限、本人查询、前端恢复和新增用例，无defer。评审未执行任何测试。

## Verification

最终完整`scripts/app.ps1 -Action Test`，实际HTTP/MySQL并发/故障；测试库8081运行`CAMPUS_VERIFY_PORT=8081 node scripts/verify-approval.mjs`，真实表单、丢失响应恢复与正常重启。仅变更或失败后补对应检查；不冒充完整NFR、真实使用者反馈、冲刺评审或实验A。

定向检查首轮误用npm test，仓库无该命令，未执行任何测试；改用既有test:unit入口。

最终实际结果：定向前端19项、完整前端78/真实HTTP与MySQL后端69项，Vue/Maven构建及交付夹具排除通过；真实Edge普通/满额PENDING、响应丢失恢复、正常重启和原回执通过。见[验证记录](../../docs/verification/story-2-2.md)。没有业务规则变更、依赖/迁移或未来审核写入口；不自动合并。
