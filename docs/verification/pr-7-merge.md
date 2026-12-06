# PR #7 合并核对

日期：2026-12-06（Asia/Shanghai）。用户明确要求“先合并至main”，本次仅执行合并与状态同步，未开始Epic3。

- PR：[完成受限退出、本人报名历史与重新报名（Story 2.7–2.9）](https://github.com/RayAlways/campus-event-signup/pull/7)。
- 合并方式：merge，保留四条原始实现/修复提交及原始证据。
- 已核对并锁定的PR head：`897314a5eb5732923d080dc750e7782420519f07`。
- 合并前main：`327617027956e00f184a837da7ac1793ee0295d4`。
- GitHub返回合并成功，merge commit：`120af69fafafb0ad8871c6cd0a07c88358cd5ec3`。
- 合并提交tree：`6924f3cfefa434c8d902b58ceb8f7e43f0da47fd`，与合并前已验证的PR head完全相同。本地main已从origin/main正常快进，没有改写或删除原开发分支。

沿用[2.9最终验证](story-2-9.md)：完整前端172项、真实HTTP/MySQL后端148项通过，另有1项页面直接访问/刷新与API边界专项通过；实际Edge六条重报路径及正常应用/MySQL重启通过。本次没有业务源码变化，没有将历史测试记为新一轮执行。PR head未返回状态检查或pull_request工作流运行，不把这一结果记为CI通过。

合并后2.7、2.8、2.9从review更新done，Epic2全部九条故事done。加上Epic1五条，main共14条done，Epic3七条backlog。README、共同上下文、课程核对表及Epic2覆盖同步到该状态，原证据目录与实验A冻结资料不改。没有新增用户试用或全组会议记录。

下一项为3.1：修改已发布活动普通信息并通知原名单。完整NFR、真实使用者、AI原始聊天归档及课程最终复盘仍按核对表补齐。
