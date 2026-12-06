# Story 2.5 首个可评审版本记录

日期：2026-12-06（Asia/Shanghai）。工作目录：`K:/campus-event-experiments/a-20261206-f4849cb/planned-x`。只使用本目录代码和规划材料；未读取另一实验目录或获取原项目资料，未启动其他代理/独立评审。客户端设置按用户指定保持，不由脚本推断模型身份或测量设置。

## 实际过程

1. 开始首先执行 `. ./.local/experiment-bootstrap.ps1`，输出“应用未运行”两次后，访问 CIM 资源失败，退出 1。未修改脚本；以所需本机权限再次执行同一入口，退出 0，独立 MySQL 3307 启动，开发/测试库连接及持久性探针通过。bootstrap 内部初始化行为不作为功能实现证据。
2. 阅读本目录 AGENTS.md、project-context.md、共同 API 契约、Epic 2 上下文、Story 2.5 完整八组 AC、PRD、架构与 ADR；生成简明实施卡。用户本轮“仅本地提交/不评审/不推送”优先于历史项目协作约定。
3. 编码前将基线 HEAD b49cdc7 保存为 `.local/run/story-2-5/baseline-b49cdc7.zip`；SHA256 `B86D8197E69DAC69D5D3365A10F1C80BCC671B8C53E67C5B001AFF071C730266`。不覆盖或删除原始结果。
4. 增加 V6 withdrawn_at、根锁撤回命令/身份入口、单 SQL 本人及管理投影、本人页面与原请求恢复；追加真实 HTTP/MySQL 和前端测试。第一次执行 `scripts/app.ps1 -Action Test` 在 npm ci 阶段遭 EPERM（node_modules 与 K 盘 npm 日志目录权限），没有运行到测试。原始输出保存为 `.local/run/story-2-5/test-first.log`；将用必要本机权限重跑原入口，不计作测试通过。
5. 第二次完整 Test：前端 11 文件/118 项通过；后端实际运行 100 项，99 通过、1 失败。新增撤回 12 项全部通过；失败为既有 EnrollmentIntegrationTests 的精确字段快照尚未包含本轮契约新增 withdrawnAt。将快照增补该字段并断言未撤回时为 null，不放宽原字段保护。首次修补因补丁上下文不匹配未落盘，读取实际行后修正。失败输出和原 surefire 报告保存为 `test-second.log`、`second-run-surefire/`；真实竞争原结果另存 `withdrawal-races-second-run.json`。
6. 修正后离线运行 `mvnw.cmd -B -ntp -o -Dtest=EnrollmentIntegrationTests test`：19 项全部通过；随后 `-DskipTests package` 构建成功（明确跳过测试，不计作再次全量通过）。证据为 `test-fix-enrollment.log`、`package.log`。
7. `app.ps1 -Action Start -Port 8081 -TestDatabase` 实际正常启动。外层临时命令错误地用 LASTEXITCODE 检查 PowerShell 脚本，报告“启动失败”；读取 start.log、应用日志及实际实例状态确认启动成功后，移除此错误包装检查继续。该次未执行到浏览器，不冒充浏览器失败或通过。
8. 首次真实 Edge 已完成两种策略的截止后撤回、真实 200 后丢失响应恢复、未送达后原请求重试及管理页。截图自检发现已读到 WITHDRAWN 后仍残留“暂未确认”的错误文字；修正为收到对应服务器终态/指针变化时一并清除旧未知提示，补断言并加撤回结果基础样式。前端再次全量 118 项通过（`frontend-after-recovery-fix.log`），构建通过（`frontend-build-final.log`）。
9. 首次浏览器随后在 Windows execFileSync 捕获重启输出时 ETIMEDOUT；输出显示 Stop/Start 正常完成且原生命令 status=0，但捕获管道未及时关闭，尚未执行重启后断言，因此整次浏览器不记通过。保留 `browser-first.log`、`browser-first-attempt/` 原截图与应用日志，修改验证脚本为忽略子进程 stdio，分开正常 Stop/Start，并在覆盖应用日志前保存正常关闭日志。未强杀应用或数据库。
10. 修复后离线打包成功（`package-final.log`）。第二次真实 Edge 完整通过（`browser-second.log`、`browser.json`，2026-12-06 13:30:51 北京时间）：两种策略下等服务器返回 CLOSED 后撤回；FREE 案例实际提交 200 后中断响应，仅发一次 POST，再由真实 GET 确认 WITHDRAWN；另一策略案例首次请求实际未送达，重试先查询并保持原键/载荷，第二次 POST 成功。管理历史显示已撤回，无审核按钮，pending=0、roster为空、名额不变。正常停启后旧会话 401，三名账号重新登录，原本人/管理快照完全相等，回执重放 200、新键重试终态 409，pageErrors为空。
11. 查看修正后的真实截图，撤回结果已使用原界面样式并消除过期未知提示。正常停止本目录 8081 应用及 MySQL，8080/8081/3307 无监听（`final-shutdown.json`），保留应用和数据库日志、全部数据。收尾修正测试证据目录由测试自身创建，以免干净环境依赖手工建目录；仅定向重跑撤回测试，结束仍正常停止 MySQL，结果追加于后。
12. 最后定向 `mvnw.cmd -B -ntp -o -Dtest=ParticipationWithdrawalIntegrationTests test`：12项通过、0失败/错误/跳过，13:32:40结束；`test-withdrawal-final.log` 及 `withdrawal-races-final.json` 保留这次新增竞争结果。数据库随后正常停止（`mysql-final-test-stop.log`）。本次测试本身不需要常驻8081应用，未再次改动业务代码或前端产物。
13. 最后只读端口检查在沙箱下 GetActiveTcpListeners 被拒绝，使用所需本机权限重试通过：8080/8081/3307均无监听，MySQL数据目录仍在；证据 `final-shutdown-verified.json`。最终JAR再次核对内容并另存 `first-review.jar`，原始JAR检查指纹与最终指纹分别保留，不覆盖成同一个结果。

## 实际改动

- 新增 `POST /api/activities/{activityId}/registrations/{attemptId}/withdraw`：仅会话本人，严格 expectedVersion/幂等键及 CSRF；先活动根锁、目标归属、原回执，再检查当前 PENDING/指针/版本/数据库开始边界。状态、版本、清指针、服务端撤回时点和回执同一 READ_COMMITTED 事务提交，最终再取数据库时间复核；跨活动键唯一冲突回滚后查回执。
- 仅追加 Flyway V6 `withdrawn_at`，不修改 V1～V5，不增加退出、候补、通知表。本人/管理现有单 SQL 增加 withdrawnAt；原时间/序号、成功人数和配置版本不变，公开 DTO 不增加私人字段。
- 本人面板提供撤回、最近 WITHDRAWN 与北京时间，冲突后展示真实状态。响应未知先查本人再原请求重试；身份/活动切换丢弃旧异步结果。保留既有报名/审核行为，不提供重报或退出空按钮。
- 保留完整原八组 AC；README、共同契约、实施卡及状态只补本实验事实，不改历史路径所指工作目录。

## 验证状态

| 原 AC | 已执行证据与范围 |
|---|---|
| 01 本人撤回 | 真实 HTTP/MySQL 两种退出策略、owner 自申请撤回、原时间/序号/配置/人数不变、指针清除、时点落库；撤回后通过/拒绝均 409 |
| 02 时间边界 | 截止后 HTTP 成功；锁等待跨开始和处理中跨开始整条回滚；精确相等边界是时间规则函数断言，真实数据库覆盖开始后与跨边界，未声称采样恰好等于某微秒 |
| 03 审核竞争 | 通过/拒绝各 2 请求×3 轮，六轮均一 200 一 409 STATE_CONFLICT；另验证审核先提交后撤回拒绝。原结果 `withdrawal-races-second-run.json`：通过赢2/撤回赢1，拒绝赢1/撤回赢2。不是完整 NFR 预算 |
| 04 幂等/旧对象 | 同键并发重放、开始后重放、同键异载荷/目标、跨活动真实唯一冲突及失败事务回滚。新指针是明确独立测试库夹具，旧命令和旧成功回执不能清新指针，不算真实重报已交付 |
| 05 权限 | 有效匿名 CSRF→401，缺少/伪造→403；他人及 owner 代撤回、错误活动/尝试、草稿均404；伪造身份/状态/时点/理由/查询参数及非法版本400；私人响应no-store |
| 06 查询/页面 | 本人 current=null、latest=WITHDRAWN/时点；管理历史/汇总真实单快照，名单无撤回者。前端结果查询失败不显示本地成功；冲突显示实际成功/拒绝；无未来退出/重报入口 |
| 07 回滚/重启 | 测试夹具在真实状态/指针/回执 SQL 后制造数据库失败→503，全事务回滚；真实锁超时503；跨开始回滚且无回执。Edge正常停启后原尝试、版本、时点、排序键、指针及回执保留，旧Session401后重登 |
| 08 独立验证/边界 | 本目录真实MySQL 8.4.13引擎、HTTP/会话、Edge；回归既有两种报名/审核/本人/管理。仅当前 PENDING；候补及真实重报留待相应故事，未替代服务器结果或宣称未来流程通过 |

最终前端全套 11 文件/118 项通过及 Vue 构建成功。后端全量实际运行 12 类/100 项，初次 1 个旧契约快照失败；修正后 EnrollmentIntegrationTests 19 项通过，收尾 ParticipationWithdrawalIntegrationTests 12 项通过，其余全量阶段通过的结果保留，未声称最终100项再全量重跑。离线打包明确跳过测试。JAR 内容检查确认有前端与撤回服务、无测试夹具；`git diff --check` 已执行无错误。

原始产物统一保存在 `.local/run/story-2-5/`，包括全部失败/成功日志、原始 surefire 报告、竞争 JSON、首次与修正后截图、正常关闭及重启日志。此目录不进 Git，数据保留于本目录 `.local/data/mysql`。首次可评审源码通过本地提交/标签与 Git archive 保存，尚未执行任何独立首评，不把自检修正写成评审返工。

首评交接入口：本地分支 `experiment/story-2-5-first-review`，固定标签 `story-2.5-first-review-20261206`；`.local/run/story-2-5/first-review-source.zip` 与 `first-review.jar` 保存原始产物，`first-review-manifest.json` 记录实际提交、源码/JAR指纹及测试范围。此快照应先用于统一首评，后续返工从新提交追加，保留该标签和原始证据。

## 尚未完成

独立首评由操作者回原对话统一执行，Story 保持 review，不标 done。候补/补录竞争、真实重报、退出流程、完整 NFR 并发预算、全新环境端到端初始化及真实使用者验收未完成；本轮不将它们写成通过。没有推送、远程合并或其他目录实现导入。
