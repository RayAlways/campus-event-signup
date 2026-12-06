---
title: 发起者审核退出申请
type: feature
created: 2026-12-06
status: done
route: inline-lightweight
baseline_commit: fea08d373638dfda71fbc7e1d5c588d159b2fea8
story_key: 2-8-发起者审核退出请求并由参与者查询结果
context: [project-context.md, docs/api-contract.md]
---
<frozen-after-approval reason="沿用D-030九组AC及D-060免重复实施卡确认">
## Intent
发起者在私人退出视图通过/拒绝已有请求，参与者读取真实处理结果；通过才退出和释放一次名额，拒绝后继续成功并可重提。
## Boundaries & Constraints
只处理本活动当前PENDING、版本及两个指针匹配的当前CONFIRMED。只允许本活动owner；不增加审核理由，原退出理由不改。截止后开始前可审，不额外要求当前策略仍受限。活动根锁、READ_COMMITTED、权限后原回执优先、DB UTC锁后/写前/回执后边界复核，失败全回滚。未来重报、策略/模式变更、取消与候补由2.9/Epic3交付，不自动审批/通知。
## I/O & Edge-Case Matrix
| Given | When | Then |
|---|---|---|
| 有效待审退出与两个指针 | owner通过 | APPROVED/请求版本+1/审核人时点，父EXITED/版本+1/退出时点；清两个指针，仅释放1名额 |
| 同上 | owner拒绝 | REJECTED/版本+1/审核人时点，父仍CONFIRMED/版本+1、清退出指针，参加指针和名额不变 |
| 撤回/另一审核/报名同时发生 | 竞争活动锁 | 同一请求只生效一个结果；不得超额、重复释放或覆盖终态 |
| 新请求、旧版本/原回执 | 旧请求重试 | 原键只重放旧结果，新键旧目标409，不能清新请求或新报名指针 |
| 开始边界/SQL失败/未知响应 | 审核或恢复 | EXIT_REVIEW_CLOSED/503且无半写；先查询再原键重试；正常重启保留审核/资格/回执 |
</frozen-after-approval>
## Code Map
- V9__exit_request_reviews.sql：只追加reviewer_id/reviewed_at及FK，V1–V8不改。
- ExitRequestReviewService/Controller：两个owner POST，复用回执/原子事务和ExitRequestReader DTO。
- ExitRequestReader/ExitRequestPanel：新增reviewedAt，显示通过已退出/拒绝仍成功。
- ExitRequestManagement/api/exitRequests：选择确认、原键恢复、旧页预读、账户切换清理；Roster不增加理由或审核字段。
## Tasks & Acceptance
- [x] 服务/安全入口/审核字段和单一契约。
- [x] owner审核交互及参与者结果/拒绝后重提。
- [x] 真实MySQL权限/并发/失败回滚与前端生命周期测试，一次完整回归/构建。
- [x] 一次集中只读评审、真实Edge及正常重启、证据和GitHub提交。
Given正式AC2.8-01～09，when验证通过/拒绝及竞争/恢复，then两指针、版本、审核信息、真实名额和回执一致，后续功能不冒充已交付。
## Implementation Notes
承接尚未合并的2.7，沿用现有开发分支并更新PR7，保留2.7原提交；本批不自动合main。无新增业务待决问题。
## Review Triage Log
一次集中只读评审发现1处medium：父刷新/切tab会卸载子组件并丢失未知审核原键。已用busy联动保护，新增父子组件测试通过，原评审者复核闭环。无其他确定新增缺陷。首轮两处测试夹具修正及真实失败记录见验证报告。

## Verification
真实HTTP/MySQL、前端单元及实际Edge；两报名来源、通过/拒绝、撤回竞争、重试/旧指针、拒绝重提、owner本人、边界/回滚/隐私及正常重启。记录实际轮次，不代替完整NFR。

实际结果：后端15类136通过；评审修补后前端14文件156通过，构建和最终包装通过；真实Edge两来源通过/拒绝/重提/未知恢复/旧页/隐私及正常重启均通过。2.8进入review待PR7合并，未合main、无新用户试用记录。详见[验证报告](../../docs/verification/story-2-8.md)。
