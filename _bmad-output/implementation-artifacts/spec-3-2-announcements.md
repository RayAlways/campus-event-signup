---
title: 'Story 3.2 发布和更新活动公告并通知原名单'
type: feature
created: '2026-12-08'
status: done
route: dispatch
baseline_commit: 0d2bd34f264d34cc88b221e70876c051ab8f685f
review_loop_iteration: 0
context: ['{project-root}/project-context.md', '{project-root}/docs/api-contract.md']
---

<frozen-after-approval reason="D-035、D-036 和 D-052 已确认，D-060 免重复实施卡审批">

## 意图

发起者发布或更新一则活动公告。浏览者在详情阅读当前版本，发起者查看保留的各版正文、时间和说明，原成功报名者收到站内通知。

## 边界

只做 Story 3.2。已发布活动开始前后均可操作。公告版本与配置版本分别校验，成功回执在权限校验后优先。有效修改同事务写入两种版本、历史、通知及回执。无变化保留原版本与原状态。V1–V10 保持原样。D-061 只做桌面。预览完成后等人工验收及 Git 授权。

</frozen-after-approval>

## 代码地图

- `ActivityInformationService` 延续 3.1 根锁、成功名单快照、历史、通知和回执事务。
- `PublicActivityReader` 从同一 SQL 快照读取当前公告对象。
- `PublicActivityView.vue` 展示公告，借用 `ParticipationPanel.vue` 已有服务端管理能力。复用普通信息编辑器的表单、历史和原请求恢复。
- `NotificationsView.vue` 沿用本人收件箱与显式已读，补公告类型显示。

## 任务与验收

- [x] `backend/src/main/resources/db/migration` 增量保存当前公告。
- [x] `backend/src/main/java/io/github/rayalways/campuseventsignup` 实现双版本发布/更新、公开投影和同事务通知。
- [x] `frontend/src` 接入详情入口、纯文本公告、版本历史和原请求恢复。
- [x] `backend/src/test`、`frontend/src/__tests__` 验证公告新行为，回归 Story 3.1。
- [x] `docs/verification/story-3-2.md` 保留评审、故障、实跑及验收指引。

## 实施记录

- 已对照 GitHub 核实 Story 3.1 的已验收提交 `0d2bd34f264d34cc88b221e70876c051ab8f685f`。以该提交创建 `codex/story-3-2-announcements`。远程 `main` 当时指向 `fc290128b4dc30d0e3e4e8f4bf907bbe74cf81fe`。
- V11 在 activities 存一则当前公告，历史仍用 3.1 的 activity_changes。沿用通知表、收件箱、已读与幂等回执。
- 详情复用服务端返回的发起者管理权限显示入口。公告和普通信息编辑共用表单组件，会话存储按命令类型、用户及活动分开。
- 用户明确批准继承 Story 3.1 开发并在预览后等待验收。主代理按 D-060 实施与评审，未要求重复确认既定规范。
- 首轮人工体验确认核心功能正常，提出 [D-063](../../decision-log.md#d-063调整公告按钮与保存后的编辑区域) 的两项实质界面修改。发起者入口复用管理按钮布局，成功提示由详情页保留。公告编辑区保留失败请求的正文和变更说明，重新打开时读取最新版本。用户于 2026-12-08 完成修改后预览验收并批准通过，同时授权提交和推送本功能分支。

## 评审记录

- 公开投影首次接入公告时，原发布接口的严格字段集合需纳入可空公告。补上字段及初始值为 null 的回归断言。
- 首轮全量中另一个公开详情测试仍使用旧字段集合。补充可空公告的断言，保留对草稿、账号和私人字段的隔离校验。
- 公告更新后复用原详情刷新入口，原错误提示只提名额。改为活动信息刷新失败，覆盖公告数据及原名额读取。
- 前端校验按后端的空白集合计算公告字符数，边界验证包含 5000 码点的补充平面字符。

## 验证

初版前端全量 181 项、后端真实 HTTP/MySQL 全量 161 项通过。D-063 修改后，前端全量 183 项通过，构建、重新打包、Edge 复验和应用及 MySQL 正常重启通过。后端业务类、迁移及配置与已验证的构建逐字节一致，沿用 161 项结果。8080 开发预览通过人工复验。验收原话与运行证据见[验证记录](../../docs/verification/story-3-2.md)。
