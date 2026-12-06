# 组员 Codex 启动提示词

先按[交接报告](handoff.md)克隆或正常快进到最新main，再在Codex中打开实际仓库根目录并确认可写。脚本要求K盘，建议 `K:/campus-event-signup`；已有修改先保留，使用自己的GitHub协作账号。

将下面代码框中的内容整体复制到组员的开发聊天。它是供组员实际发起下一项开发的模板；本文件的存在不会启动或证明任何新故事已完成。

~~~text
我是接手 campus-event-signup 的组员，请在现有项目上从 Story 3.1 接着开发，保持已批准的轻量实施方式，直接推进可执行工作。

仓库：https://github.com/RayAlways/campus-event-signup
建议本机路径：K:/campus-event-signup。先确认实际根目录和写权限；项目、数据库、工具、缓存、下载、浏览器配置和临时文件均放K盘。dev-env.ps1当前会拒绝非K盘根目录。若机器没有K盘或缺环境依赖，明确说明实际阻碍和最小处理方式，不擅自改成C盘项目。

先检查git status、当前分支、HEAD与远程更新，保留任何已有修改/提交。以最新main为基线；从main建立3.1功能分支前，确认组员没有已开始的同一故事。阶段成果提交并推送GitHub，合并main按当前任务另行授权，不强推或清空已有工作。

按这个顺序读取：
1. AGENTS.md、docs/handoff.md、project-context.md。
2. _bmad-output/implementation-artifacts/sprint-status.yaml、docs/api-contract.md。
3. _bmad-output/planning-artifacts/epics.md中Story3.1完整AC，相关PRD及架构Spine/ADR-002/006/007。
4. docs/local-environment.md、docs/verification/story-2-9.md、docs/epic-2-implementation-check.md。
随后按需要读取相关服务/组件和本仓库.agents/skills/bmad-build/SKILL.md，从技能入口执行，不重复做PRD/架构/故事规划。

交接事实：
- Epic1五条、Epic2九条共14故事done，全部在main；Epic3七条backlog，3.1尚未编码，没有遗留半成品功能或未合并PR。
- PR7已合并，merge commit 120af69fafafb0ad8871c6cd0a07c88358cd5ec3；业务来源897314a5eb5732923d080dc750e7782420519f07。交接前main核对点211084842c8e8feb701144625b786d7b4051999f，其后还有本次交接文档提交，请始终拉最新main。
- 已具备注册登录、草稿/发布/浏览、两种报名、参加审核、撤回、自由及受限退出、完整本人历史和明确重报。
- 前任最新前端172项全量、真实HTTP/MySQL后端148项全量及另1项路由专项通过；不要写成前任已跑149项完整一轮。真实Edge六条重报路径、直接访问/刷新和正常应用/MySQL重启通过；这是既有证据，本人机器仍需一次干净检出复现。
- .local不在Git，前任密码、账号、数据库和JAR不随克隆提供。每个新PowerShell先加载scripts/dev-env.ps1，工具脚本只供应JDK/Maven/MySQL，其他依赖先核对；正常启动MySQL后再Test。Windows改写JAR前正常停止本项目应用。

这次先完整交付Story3.1：
修改已发布活动普通信息title/description/location＋必填变更说明；不可变变更记录、原成功名单站内通知、本人收件箱/未读提示和显式标记已读一起实现并验证。API路径/DTO/版本/无变化语义沿docs/api-contract.md，不先开放编辑再把通知留给下一故事。
普通信息修改在活动开始前后都允许，取消后禁止；不要给3.1错误添加“必须开始前”门槛。无变化不增版本、不写变更或通知。多字段一次提交只增一次配置版本、生成一次变更，每名原成功者一条通知。
活动写先锁根行，READ_COMMITTED同事务写业务/变更/通知/回执；原名单先快照，包含退出待审成功者及已成功的发起者，不包括仅参加待审/候补者。通知已读只按收件人权限，不反向锁活动。严格Session/CSRF、纯文本、BIGINT字符串、原成功回执权限后优先及失败全回滚。

继续保护：
CONFIRMED名额真值、当前指针/版本、锁后数据库UTC复核、旧请求不碰新轮、expectedPreviousAttemptId和原摘要null兼容。未知结果先查再原key/body恢复，GET失败不写、CSRF或界面刷新不丢仍未知的原键。只追加必要迁移，V1–V9不改；新SPA路由检查直接访问/刷新并保留API404。
实验A已经完成，docs/experiments/a原证据和指标冻结，原本机X/Y目录不操作；只补原始聊天归档。模型与组员贡献据实记录。

按D-060执行：主代理实现、一次集中静态评审、必要专项测试、一次最终完整构建和真实浏览器/正常重启验证，保留真实失败与修复证据；不重复实施卡确认或三路长评审。D-061仅电脑端，不做手机适配。请集中读取当前任务所需文件，避免重复全仓扫描和无变更的全量测试。真正的新业务歧义再集中向负责人确认。

截止2026-12-09，具体时刻未知。完成3.1后更新实施卡、sprint-status、README/当前上下文及验证记录，推送功能分支并报告下一步3.2；不要把尚未实施的3.2–3.7标完成。真实使用者、完整NFR、关键AI聊天和最终复盘仍按交接清单补齐，不伪造反馈、会议、耗时、费用或已完成贡献。
~~~

如接手时main已有后续功能，先以实际代码、状态与最新授权修正上述时点事实，再选择真正的下一项；保留已完成工作。
