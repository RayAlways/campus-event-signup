---
title: 发起者通过或拒绝参加申请
type: feature
created: 2026-12-06
status: done
completedOn: 2026-12-06
route: inline-lightweight
baseline_commit: 3d002fda5e7cd6e459ef7674353570a91fc98c11
story_key: 2-4-发起者通过或拒绝参加申请
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="沿用D-026的9组AC、D-023自申请及D-052契约；D-060免重复实施卡确认">

## Intent

在现有管理页通过/拒绝明确的当前PENDING尝试，参与者在原详情看到真实成功或最近拒绝结果。审核由发起者手动选择，不按列表顺序自动批准；拒绝不占位或释放名额，不提前实现撤回/退出/重报。

## Boundaries & Constraints

READ_COMMITTED同一事务先锁活动根，核实owner和目标属于活动；先重放原成功回执，再检查当前指针/PENDING/expectedVersion、当前审核模式和开始时限。锁后、写前及回执写后独立取DB UTC，跨开始整体回滚；只通过需要CONFIRMED计数小于容量，截止不阻止既有申请审核。审核版本+1，保留原时间/序号、活动配置版本，保存服务端审核人/时点；拒绝清当前指针并保留历史。理由纯文本Unicode去首尾空白后≤500码点，未填/null/空白为null，仅owner/本人可见。CSRF、Session、no-store、ID/版本字符串及原key/body重试沿用已有约定。只做电脑端，不能把回执当当前事实。

## I/O & Edge-Case Matrix

| 场景 | 前置/输入 | 预期 |
|---|---|---|
| 通过与自审核 | 有位、当前PENDING和版本、本人owner | 200 CONFIRMED/version+1/原指针，唯一占位，审核人/时点落库 |
| 拒绝与满额 | 当前PENDING，理由无/空白/合法500码点 | 200 REJECTED/version+1，指针清除，资格false，人数不变且不顺带通过 |
| 非法理由/伪造字段 | 超长、类型、孤立代理项、用户/状态/审核时间 | 400，所有业务/审核/回执不变 |
| 时限与模式 | 截止后开始前、等于/跨开始、非审核模式 | 截止后可审核；开始409 REVIEW_CLOSED；模式/状态409 |
| 并发与原回执 | 最后一席不同申请、同对象通过/拒绝、同键异意图/跨活动 | 最多一生效；不足409 CAPACITY_FULL仍待审；旧回执优先时限/状态；冲突整体回滚 |
| 权限与旧指针 | 匿名、他人owner、错误活动/目标、旧版本/旧尝试 | 401/403/404/409；不允许修改另一活动或新轮次 |
| SQL/锁故障、未知响应 | 写入/回执失败、超时/响应丢失 | 503无半写；先读管理聚合再原key/body重试，查询失败不再POST |
| 本人/管理/重启 | 审核后刷新或重新登录 | 真实当前或最近拒绝/时间/理由可查；公开/名单无理由；重启保留业务及原回执 |

</frozen-after-approval>

## Code Map

- `backend/.../activity/ParticipationReviewService.java`、`web/ParticipationReviewController.java`：两个POST、根锁事务/回执/DB时间；复用CommandReceipts及DraftService.Result。
- `backend/src/main/resources/db/migration/V5__participation_reviews.sql`：仅给attempts追加审核人FK、审核时间及可选理由，不改旧迁移或预建退出/通知。
- `EnrollmentService.java`、`ParticipationManagementReader.java`：在原单SQL中投影审核时间/理由，保留当前与最近尝试语义；审核人ID仅存储，不对外扩展账号资料。
- `frontend/src/views/ParticipationManagementView.vue`、`api/participationReviews.js`：当前待审选择、确认通过/拒绝、理由输入、实际聚合核对与原请求重试；沿用私人数据生命周期。
- `frontend/src/components/ParticipationPanel.vue`：真实最近拒绝与理由展示，当前记录优先，禁止假重报入口。

## Tasks & Acceptance

- [x] 共同契约、V5迁移、审核service/controller/security：实现矩阵，保持全部写在活动根事务中。
- [x] 管理页审核表单、未知结果核对/重试、本人拒绝及纯文本理由；不添加退出/重报/通知。
- [x] 真实HTTP/MySQL权限/边界/并发/回滚/隐私及前端生命周期测试，回归两种报名与管理读取。
- [x] 一次集中静态评审、最终完整Test、真实Edge和正常重启、证据/指纹与GitHub分支提交。

Given已有1.1–2.3，when执行正式2.4九组AC，then只有当前owner对当前PENDING生效一次，名额/指针/审核信息/回执原子一致，申请人可独立查真实结果。未来重报/模式变化仅测试库夹具，明确标记。

## Implementation Notes

D-060主代理实施与一次集中评审，承接未合并的2.2/2.3；不擅自合并main。无新业务疑问。必要增量为V5加列，旧数据字段为null；不删除数据或改依赖。保留原成功回执内容兼容旧记录；新Attempt增加participationReviewedAt/participationReviewReason，可为null。

## Review Triage Log

一次集中独立只读评审核对事务/锁、权限及回执顺序、指针/版本、跨开始与跨活动竞争、Unicode理由隐私、当前/最近结果和前端原请求重试，未发现确定缺陷，无defer；未运行测试/构建。

## Verification

相关前端测试；最终完整`scripts/app.ps1 -Action Test`，真实HTTP/MySQL；8081测试库`node scripts/verify-review.mjs`真实通过/拒绝/理由隐私/未知响应与正常重启。只在失败/变更后复测，不伪造完整NFR、真实使用者/组员、冲刺复盘或实验A。

已有页面定向32项、增加审核场景后相关前端44项通过；后台尚待实际完整执行。运行前自查修正理由夹具Unicode空白/孤立代理项JSON转义，未将未运行代码记作通过。本人结果核对扩展为最近拒绝也可结束原报名未知状态；2.9接入重报时须按新轮意图复核该逻辑。

最终完整前端104/真实HTTP与MySQL后端88、Vue/Maven构建及交付夹具排除通过；真实Edge通过/拒绝、满额规则、实际响应丢失恢复、理由隐私/纯文本、原顺序及正常重启/两个原回执通过。V5仅追加审核字段，旧迁移与依赖不改。见[验证记录](../../docs/verification/story-2-4.md)。
