---
title: 'Story 3.1 修改已发布活动普通信息与原名单通知'
type: feature
created: '2026-12-08'
status: done
route: dispatch
baseline_commit: fc290128b4dc30d0e3e4e8f4bf907bbe74cf81fe
review_loop_iteration: 0
context: ['{project-root}/project-context.md', '{project-root}/docs/api-contract.md']
---

<frozen-after-approval reason="D-034、D-052 已批准业务和契约，D-060 免重复确认">

## 意图

发起者在活动开始前后均可修订标题、说明或地点，公众看到更新，原成功名单用户在个人收件箱收到附变更说明的通知。

## 边界

仅 Story 3.1。校验 owner、Session、CSRF、配置版本及原成功回执。不可变历史、通知、回执与信息更新共享活动锁及事务。无变化仅留回执。线上的 V1–V9 保持原样。界面沿用 D-061 桌面布局。真实浏览器预览后等本人验收与提交授权。

</frozen-after-approval>

## 代码地图

- `backend/src/main/java/io/github/rayalways/campuseventsignup/activity` 复用 DraftFields 文本规则、CommandReceipts、PublicActivityReader 和现有 JDBC 根锁模式。
- `frontend/src/views/ParticipationManagementView.vue` 提供发起者入口，收件箱与顶栏共享本人快照。

## 任务与验收

- [x] `backend/src/main/resources/db/migration/V10__activity_changes_and_notifications.sql` 追加变更与通知结构。
- [x] `backend/src/main/java/io/github/rayalways/campuseventsignup` 实现编辑、历史、本人收件箱及显式已读。
- [x] `frontend/src` 接入编辑、变更记录、收件箱、未读提示和原键恢复。
- [x] `backend/src/test` 和 `frontend/src/__tests__` 覆盖新增真实 HTTP/MySQL 集成与前端交互。
- [x] `docs/verification/story-3-1.md` 保留静态评审、失败修复、自动化、浏览器及重启证据。

按 epics.md 的 AC-3.1-01 至 06 验证。含并发顺序、回滚、版本重放、权限及不占用新名额。

## 实施记录

- 复用公开活动和现有配置版本，新增 V10 两张表，不改迁移历史。收件箱及未读数取同一查询结果。
- 结果未知的编辑按操作者和活动在当前标签页的会话存储保留原键和原载荷。查读失败时不发写请求。
- GitHub 只读核对确认 `main` 仍为本卡基线，未找到并行 Story 3.1 远程分支。实际工作目录为 E 盘，环境脚本使用已有 K 盘映射。
- 本轮由 Codex 主代理实现与静态评审。组员已准备本机环境、创建功能分支、提供基线运行结果及明确人工验收要求。精确模型档位未核实。

## 评审记录

- 数据库结构守卫仍预期 V9 表集合。四处断言加入 V10 的确切表名，保留对意外表的检查。
- 编辑器原布局依赖名单聚合的加载状态。将编辑区移到标题下并独立挂载，名单刷新不会卸载编辑器。
- 首轮全量 Maven 的会话超时测试在初始化时触及 MySQL 连接上限。共享测试数据源改为按需建立连接，生产设置、测试最大连接数和并发断言保持原值。

## 验证

前端在真实 E 盘执行 `npm run test:unit` 与 `npm run build`。后端在 K 盘加载项目环境后用真实 MySQL 测试与打包。用独立测试应用验证浏览器及正常重启，再启动 8080 开发预览。结果见 [验证记录](../../docs/verification/story-3-1.md)。

2026-12-08，用户完成 8080 Web Preview 人工验收并明确批准通过，未报告阻止交付的问题。前端全量 177 项、后端真实 HTTP/MySQL 全量 156 项、Vue 构建、Spring Boot JAR、Edge 和正常重启验证均通过。人工验收原话和机器证据见 [Story 3.1 验证记录](../../docs/verification/story-3-1.md)。功能分支提交与推送等待单独授权。
