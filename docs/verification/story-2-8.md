# Story 2.8：发起者审核退出申请

日期：2026-12-06（Asia/Shanghai）。分支 `codex/story-2-7-exit-requests`，起点 `fea08d373638dfda71fbc7e1d5c588d159b2fea8`。承接2.7，实现发起者通过/拒绝及参与者结果读取。两故事同在[PR #7](https://github.com/RayAlways/campus-event-signup/pull/7)，均为review待合并；本次未合main。

## 完成行为

发起者在管理页“退出申请”查看理由，选择并确认通过或拒绝，不新增审核理由。通过时请求APPROVED、报名EXITED，清待审及当前参加指针，恰释放一个CONFIRMED名额；拒绝时请求REJECTED，保留CONFIRMED及名额，用户可刷新后提交新的退出申请ID。请求和报名各提升版本，原理由、报名/申请提交时间与序号保留。参与者明确看到“退出申请已通过，已退出活动”或“退出申请已拒绝，报名仍然有效”，区别于参加被拒。

V9只追加reviewer_id/reviewed_at、审核人FK与字段配对约束；V1–V8无改动。原活动根锁、READ_COMMITTED、权限后回执优先、数据库UTC锁后/写前/回执后复核保留。报名截止后仍可处理既有请求；活动开始后新执行409 EXIT_REVIEW_CLOSED；旧回执不重复执行。既有有效请求不以当前退出策略仍受限为额外条件。理由只供本人和owner私人读取，不进公开DTO/成功名单。

## AC与实测

| 正式AC | 实际证据 |
|---|---|
| 01/02 | 两种报名来源各通过/拒绝，父/请求版本、两个指针、审核人/时点、原排序、名单及真实名额；拒绝保留资格，通过只释放一次 |
| 03 | 截止后可审、当前策略FREE仍可处理既有请求（测试库夹具）；精确开始边界、锁等待和回执阶段跨开始均拒绝/回滚 |
| 04/05 | 撤回vs通过/拒绝，各2请求×3轮；同键/异键/相反审核各2请求×1轮；退出获批vs新先到先得报名、审核参加待审不自动获批；跨活动owner/key碰撞loser全回滚 |
| 06 | 拒绝后新ID重提、旧审核/撤回/回执不碰新请求；已退出不再申请退出；后来参加尝试仅测试库夹具验证隔离，不冒充2.9重报 |
| 07 | Session/CSRF、owner403/404及草稿边界、严格字段、发起者本人申请与审核；本人/owner真实结果，纯文本私人理由与公开/名单隔离 |
| 08 | 请求、父报名、槽位（通过时）和回执故障共7组回滚，锁超时503；正常应用/MySQL重启、旧Session401、重登、状态/版本/指针/时点/旧回执保留；重启后SQL核对4条审核记录的审核人等于owner |
| 09 | 回归现有注册/会话、草稿/发布/公开读取、两种报名、参加审核/撤回、自由退出、退出申请提交/撤回；未提前建通知或候补表 |

并发只代表上述实际小样本，未声称满足完整NFR/A-6负载预算。模式/策略变更、候补补录及取消随Epic3，真实重新报名随2.9。无本故事用户实际试用反馈，先前“两项符合预期”只用于2.5/2.6。

## 实际运行与评审

- 新增真实HTTP/MySQL测试11项；完整后端15类 **136项通过**，0失败/错误/跳过；`scripts/app.ps1 -Action Test`完成Vue构建和Maven clean package，见[全量运行](story-2-8/full-validation-before-ui-review.txt)及[后端汇总](story-2-8/backend-results.json)。
- 新增前端测试最终14项。集中评审修补后完整前端14文件 **156项通过**，见[最终前端](story-2-8/frontend-final.txt)。前端构建及后端`-DskipTests package`再次通过，最终JAR包含新静态资源；后端源文件未在该UI修补中改变，因此沿用已通过的136项结果，没有将跳过测试包装误记为重跑。
- 一次集中独立只读评审发现1处medium：父刷新或切换标签会卸载未知结果的审核组件、丢原键。用父子busy联动禁用这些入口直至取消选择或确认结果；新增真实父子组件回归证明GET失败时不卸载、后续保留原key/body。原评审者只读复核闭环，其余未发现确定新增缺陷，未写代码/运行测试/再分派。
- `node scripts/verify-exit-request-reviews.mjs`真实Edge两种来源各“拒绝→新请求→通过”，自然报名截止后审核，已提交200后丢失响应、未送达/失败GET/原键恢复、旧owner页面0次POST、私人理由纯文本、名单/名额及正常应用/MySQL重启均通过，0页面错误。见[浏览器结果](story-2-8/browser-results.json)、[重启后审核人/时点审计](story-2-8/audit-after-restart.json)。
- 已检查交付JAR含前端与V9、不含测试夹具；SHA-256见[jar.json](story-2-8/jar.json)。独立测试8081已正常停止，开发库8080预览已恢复，数据库保留在K盘。

保留实际首轮失败：[后端专项首轮](story-2-8/backend-targeted-first.txt)11项中1失败/1错误，均为新测试夹具问题：参加审核来源的父版本此前已增加，断言需基于原版本+2；故障注入SQL前缀过宽，误拦手工旧报名夹具。修正后完整136项通过。前端首次误用不存在的npm test脚本，按package.json改用test:unit；该次未执行测试，不计作测试失败。最终前端/构建证据单独保留，没有覆盖或改写实验A证据。

## 截图与原始证据

![发起者确认通过，并保留原拒绝记录](story-2-8/APPROVAL_REQUIRED-confirm.png)

![退出被拒后仍报名成功且可新申请](story-2-8/FIRST_COME_FIRST_SERVED-rejected.png)

![退出获批后名额释放及本人终态](story-2-8/APPROVAL_REQUIRED-approved.png)

目录内[manifest.json](story-2-8/manifest.json)记录文件原始字节SHA-256；未保存Cookie、CSRF、密码或真实私人理由。图中账号/理由为独立测试库合成数据。

合并补记（2026-12-06）：本故事已按用户指示随PR #7合入main，merge commit120af69fafafb0ad8871c6cd0a07c88358cd5ec3，sprint-status标done；上文保留实施时事实，原始证据不改。见[合并核对](pr-7-merge.md)。
