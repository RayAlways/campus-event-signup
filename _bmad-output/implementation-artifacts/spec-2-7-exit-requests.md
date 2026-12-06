---
title: 受限退出申请与本人撤回
type: feature
created: 2026-12-06
status: done
route: inline-lightweight
baseline_commit: 327617027956e00f184a837da7ac1793ee0295d4
story_key: 2-7-受限退出时提交理由并撤回待审退出申请
context: [project-context.md, docs/api-contract.md]
---
<frozen-after-approval reason="沿用D-029完整9组AC及D-060免重复实施卡确认">
## Intent
当前成功者在受限退出活动中填写理由申请退出，并可撤回未处理请求。请求期间始终CONFIRMED、占位且保留原参加记录；本人和发起者可私人查看真实记录。
## Boundaries & Constraints
理由纯文本，Unicode去首尾空白后1–500码点，只有本人/本活动发起者可读；名单/公开DTO不含理由。提交仅受限策略，撤回不要求策略仍受限；截止后开始前可操作。统一活动根锁、READ_COMMITTED、原回执优先、版本/当前指针、锁后和写前/回执后数据库UTC边界复核，跨界整体回滚。只实现PENDING/WITHDRAWN，审批在2.8，策略变更/取消/候补在Epic3；不伪造通知或释放名额。
## I/O & Edge-Case Matrix
| Given | When | Then |
|---|---|---|
| 当前CONFIRMED、受限、无待审请求 | 提交理由/尝试版本/原键 | 201新请求PENDING、父版本+1及待审指针；不改资格/名额/原顺序 |
| 本人当前成功且请求PENDING | 按请求版本撤回 | 200 WITHDRAWN/时点/请求与父版本+1，清待审指针；仍占位 |
| 空白/超长/非法字段、外人或开始后 | 新提交/撤回 | 400/401/403/404/409，原子不变；开始为EXIT_CLOSED |
| 双页、旧键/旧请求、撤回重提 | 并发/重试 | 最多一个待审；新键重复EXIT_REQUEST_PENDING，原成功回执优先，旧请求不清新指针 |
| 未知响应、SQL失败或重启 | 查询/原键恢复 | 真状态显示、无半写；正常重启保留请求/理由/时点/父资格 |
</frozen-after-approval>
## Code Map
- V8__exit_requests.sql：仅本故事退出请求表、父pending指针及必要唯一/FK约束，V1–V7不改。
- ExitRequestService/Reader/Controller：两POST和owner GET，复用CommandReceipts、统一错误/身份与DTO。
- EnrollmentService/ParticipationManagementReader：同SQL本人当前/最近请求、真实父指针；名单不加入理由。
- ExitRequestPanel/ExitRequestManagement：本人理由/撤回/原请求重试，管理页独立私人退出视图；无审批按钮。
## Tasks & Acceptance
- [x] 契约/V8/服务/身份入口及读取。
- [x] 本人和owner页面，隔离理由及账户生命周期。
- [x] 真实MySQL专项、前端生命周期/Unicode/冲突，最终一次完整Test/build。
- [x] 一次集中只读评审，真实Edge/正常重启，证据与GitHub开发分支。
Given正式AC-2.7-01～09，when运行适用场景，then提交/撤回与读取真实原子一致、期间名额不变、旧指针受保护；未来功能不计作已实现。
## Implementation Notes
PR #6已合并main，11故事done。无新业务待决；仅新增V8迁移，开发分支交付，不自动合并本批main。
## Review Triage Log
原评审代理在额度恢复后完成一次集中只读审查，未发现确定新增缺陷；没有补写未执行评审。
## Verification
专项真实HTTP/MySQL覆盖两种报名来源、两策略/资格、Unicode理由、时间/并发/回执/旧请求/权限/故障；一次完整Test；真实Edge和正常应用/MySQL重启，原始失败与最终结果如实留存。

实际验证：新增前/后端专项各13通过；前端完整142、后端完整125及打包通过，真实Edge及正常应用/MySQL重启通过。保留数据库未启动和四处旧表清单断言失败。故事review待PR合入main，审批仍由2.8实现，尚无本故事用户试用反馈。
