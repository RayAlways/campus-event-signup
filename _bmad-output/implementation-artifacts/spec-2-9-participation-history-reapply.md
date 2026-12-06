---
title: 本人报名历史与重新报名
type: feature
created: 2026-12-06
status: done
route: inline-lightweight
baseline_commit: 8fc2c876c871e3f0f9e3086a6fb70ed80ac4f976
story_key: 2-9-查看本人报名历史并在允许时重新报名
context: [project-context.md, docs/api-contract.md]
---
<frozen-after-approval reason="D-031十组AC已批准，D-060轻量实施免重复确认">
## Intent
集中查看本人参加和退出历史，在报名仍开放时明确重新申请；当前资格由服务端指针提供，历史保留原事实。
## Boundaries & Constraints
仅会话本人，无userId/筛选/分页；列表最近报名时间倒序、同刻活动数值ID倒序；活动内原时间/受理序号倒序，退出请求原时间/数值ID倒序。
重报仅无当前申请且最近REJECTED/WITHDRAWN/EXITED，expectedPreviousAttemptId必须匹配该最近终态；首次缺省/null只在无历史时受理。新ID、时间、序号和版本，不复活历史或新建第二槽位。当前PENDING/CONFIRMED不能重报，退出请求被拒/撤回仍成功者同样不能重报。
活动根锁、READ_COMMITTED、数据库UTC锁后/分配前/回执后复核、唯一名额真值、原成功回执权限后优先全部保留。原摘要的expectedPreviousAttemptId:null不改变。过时前次ID不得在新一轮结束后创建第三轮；旧操作不能改新对象。
复用现有表，不添加未来通知/候补/变更；取消真实交错随Epic3接入，历史查询保留对未来CANCELLED的读取范围。仅电脑端。
## I/O & Edge-Case Matrix
| Given | When | Then |
|---|---|---|
| 本人有多轮、多活动记录 | 集中列表/展开历史 | 稳定服务端排序，当前指针独立；退出理由仅附所属attempt，空记录200、读取失败非空状态 |
| 三种允许终态、无当前、开放 | 带最近前次ID明确重报 | 201新attempt/时间/seq/version，复用slot；先到先得CONFIRMED/审核PENDING |
| 有当前/退出待审/退出被拒仍成功 | 重报 | 409 ALREADY_PARTICIPATING，无增写 |
| 满额/截止/未开放/模式变更 | 新执行 | 沿用CAPACITY_FULL/REGISTRATION_CLOSED/REGISTRATION_NOT_OPEN/STATE_CONFLICT，历史不变 |
| 旧前次ID/旧首次请求、同键异载荷 | 到达 | 409 STATE_CONFLICT/IDEMPOTENCY_CONFLICT；合法旧回执原样重放，不再新建 |
| 旧参加/退出操作与新轮并存 | 新键或原键重试 | 新执行409且不碰新指针；原键仅回旧结果，页面重读当前 |
| 并发/写失败/未知响应/正常重启 | 重报及恢复 | 同前次至多一轮；无半写，先查再原键重试；重启保留全部关联和当前资格 |
</frozen-after-approval>
## Code Map
- EnrollmentService：只扩展历史资格校验，原canonical摘要/根锁/事务/回执/时间流程保留；抽取单行本人投影供新Reader同SQL复用。
- ParticipationHistoryReader、ParticipationHistoryController：两条GET，一个SQL快照组装列表/完整历史；复用PublicActivityReader及ExitRequestReader投影。
- PageController：加入精确/my/participations SPA路径，保持API404；追加直接访问/刷新专项。
- enrollments.js、ParticipationPanel.vue：支持冻结的前次ID、新一轮按钮与旧页预读；未知结果不因已有旧历史丢原键。
- MyParticipationsView.vue、App.vue、router/index.js、styles.css：导航入口、独立当前资格、按需展开历史、详情重报入口；账户/查询生命周期隔离。
## Tasks & Acceptance
- [x] 契约与服务端资格、新查询/安全入口，不改V1–V9。
- [x] 本人页面、明确重报、历史关联与未知恢复。
- [x] 真实MySQL十组AC专项、前端相关验证、一次最终全量构建。
- [x] 一次集中静态评审、真实Edge/正常重启、证据与GitHub同步。
Given正式AC2.9-01～10，when验证多轮历史/重报/旧操作/竞争/隐私/恢复，then所有实际边界与不变量有可追溯证据；未执行预算不冒充通过。
## Implementation Notes
无新业务待决问题；沿用D-060主代理实现+一次集中评审。承接PR7未合入的2.7/2.8，暂沿同分支，本次不合main。完整历史由新页面查询，明确重报操作在详情中；endedAt按既有契约仅取withdrawnAt/exitedAt，拒绝参加另展示participationReviewedAt。
## Review Triage Log
medium：已有未知重报遇403 CSRF_INVALID会丢原键；已保留该分支原命令，新增回归并通过172项前端；原评审者只读复核闭环，未发现其他确定新增缺陷。

## Verification
专项真实HTTP/MySQL及Vue；最终全量Test、真实Edge多轮/原因关联/重报未知恢复及正常应用/MySQL重启。真实班级使用者和完整NFR仍单独待补。

结果：新增12项真实HTTP/MySQL与16项Vue验证，最终后端16类148/前端16文件172通过；构建、真实Edge六路径和正常应用/MySQL重启通过。完整证据见[验证报告](../../docs/verification/story-2-9.md)。故事review待PR7合入，无新用户试用记录，未进入Epic3。

主代理收尾发现新页面直接GET404（客户端跳转正常），已补PageController精确路由及1项HTTP专项；Vue源不变。真实Edge脚本补直接访问/刷新，并重新执行六路径和重启。原148后端全量/172前端结果保留，不将单项路由验证写为149项全量。
