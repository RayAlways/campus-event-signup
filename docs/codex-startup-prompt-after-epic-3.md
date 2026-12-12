# Epic 3 开发完成后的 Codex 启动提示词

在 Codex 中打开实际仓库根目录。按 [Epic 3 最终开发交接](epic-3-final-handoff.md) 核对工作区和证据，再将以下提示词完整复制到新会话。

~~~text
我是 campus-event-signup 课程项目的协作者。请先恢复已交付的项目上下文。后续维护、额外测试、评审、提交、推送和合并按我在新会话中的明确授权执行。

## 当前基线和 Git 协作

仓库为 RayAlways/campus-event-signup，Vue＋Spring Boot＋MySQL，同源交付，蓝白电脑端。
2026-12-11，用户在本机独立功能检查通过后授权合并 Epic 3。Epic 1–3 共 21 条故事已合入 main，冲刺追踪均为 done；原功能提交及历史分支保留。见 docs/verification/epic-3-merge.md。
当前 main 包含合并提交 d8f0d9e875bf5eb6cddb948cf4fbd4684c8aff8c；其第二父提交为已独立检查的 codex/story-3-7-cancel-activity 分支 5887dd67dab780d7b44370ff06be82b5b78c10fd，业务代码基线为 0b52c1baa85ac04b3d740e6604fbeabe66ea4f06。原 main 基线 fc290128b4dc30d0e3e4e8f4bf907bbe74cf81fe 仅供历史追溯。七条依次继承：0d2bd34、92fc9e3、e5c84a8、5eb5997、695e436、5f085a1、0b52c1b。
先核对 git status、HEAD、当前分支和 GitHub 远程引用，保留所有现有改动。交接文档可能已另行提交，以实际 Git 状态和最新授权为准。保留历史功能分支和提交，避免强推、回退和覆盖组员成果。后续接手从最新 main 恢复，先同步远程并确认本地改动；不要重复合并已交付的 Epic 3。新的维护、提交或合并按新会话授权执行。

## 优先读取的项目材料

1. docs/epic-3-final-handoff.md、AGENTS.md、project-context.md、README.md、docs/local-environment.md。
2. _bmad-output/implementation-artifacts/sprint-status.yaml、docs/api-contract.md、decision-log.md。
3. _bmad-output/planning-artifacts/epics.md 中 Epic 3 的 40 组验收标准；从最终交接报告进入相关 PRD、架构 Spine 和 ADR。
4. _bmad-output/implementation-artifacts/spec-3-*.md 和 docs/verification/story-3-*.md，按任务选择相关实施、评审和验收记录。
5. 如任务涉及课程交付，读取 docs/assignment-checklist.md、docs/verification/nfr-validation.md、docs/requirements-traceability.md、docs/verification/final-evidence-2026-12-11/README.md 和 docs/experiments/a/comparison.md。保留 docs/handoff.md、docs/epic-3-handoff.md 及原启动提示词的历史时点。

## 已交付能力与共同约束

- 3.1 修改已发布活动的普通信息，保留不可变历史并通知原成功名单。本人收件箱显式标记已读。
- 3.2 首发和更新活动公告。配置版本与公告版本分别校验，详情读当前正文及发布时间，发起者可查历史。
- 3.3 在活动开始前按实际变化字段改期，保持报名截止事实及原申请顺序，支持省略或清空可选结束时间。
- 3.4 切换退出策略，保持仍有效的旧待审请求。直退同事务关闭原请求与当前指针，只释放一次名额。
- 3.5 切换报名模式，按原提交时间及活动内数值序号优先补录有效旧候补。真实退出和退出获批同步补录，旧申请可撤回。
- 3.6 调整容量不低于实际成功人数。退出待审继续占位；先到先得扩容补录，审核模式依然待审。
- 3.7 开始前取消并保留历史。待审、候补及待审退出关闭，原成功记录及其历史指针保留。公开全量列表将已取消活动排在最后；已取消详情和按权限读取的历史、通知仍可用。

对既有活动写先锁活动根，锁后用数据库 UTC 及最终复核裁决时间。容量和成功人数在同一 SQL 快照读取，CONFIRMED 是唯一名额真值。退出待审保持占位；重报有新 attempt，旧命令只作用于原目标。配置、申请、通知、历史、回执共享事务；通知快照取变更前成功名单，含退出待审及已报名发起者。失败整笔回滚。
身份、所有权和 CSRF 由服务端确认。权限后先查原成功回执，同键异载荷拒绝。客户端未知结果先读，再沿原键和原载荷恢复。所有 BIGINT ID、版本和序号传十进制字符串。公告、说明和理由按纯文本显示，私密原因只对有权用户可见。Flyway 追加迁移，共享版本不改写。公开列表目前返回全量，已取消后不显示可报名剩余名额。

## 流程、运行与最近验证

使用仓库实际 .agents/skills 中的 BMAD 技能。D-060 采用主代理实施、一次集中评审、必要专项和最终验证，保存真实失败与修复；已批准规则无需重复规划。D-061 沿用蓝白桌面设计，D-063 和 D-064 保持按钮对齐、成功收起和提示、失败保留输入及改期结束时间可空。人工验收和机器验证各自记录。
标准环境按 README 和 docs/local-environment.md 的 K 盘项目根目录、PowerShell 7、固定工具及本地配置操作。首次安装按文档供应工具；每个终端执行 . ./scripts/dev-env.ps1，再用 ./scripts/mysql.ps1 -Action Start。构建前正常停止项目旧应用。./scripts/app.ps1 -Action Test 使用独立 MySQL 测试库并完成前端测试、Vue 构建及后端打包。./scripts/app.ps1 -Action Start -Port 8080 启动开发库；在 8081 使用 -TestDatabase 可独立验证。需要正常重启数据库时先停止本项目实例。
累计代码此次回归前端为 18 个文件 197 项，真实 MySQL 后端为 202 项，Vue 构建和 Boot JAR 打包通过。真实 Edge 跨故事流程及应用和 MySQL 正常重启通过，核对了取消后的历史、名单、通知和已读状态。证据见 docs/epic-3-final-handoff.md。测试只在独立 MySQL 库执行，不能用前端假响应、H2 或 Mock 替代一致性证据。密码、Cookie、CSRF、真实个人资料、开发库、BMAD 生成缓存和未经脱敏的原始会话不进入交付。证据截图中的合成账号只用于独立测试库，不附可登录口令。

## 后续边界

Epic 3 的七条故事及逐故事人工验收已完成。先按最终交接报告核对累计代码和整体回归的结果。本机独立检查和 Epic 3 合并已完成，合并记录保存验证范围及源码一致性；后续按新会话的具体目标继续。
按 D-070，产品介绍只整理适用对象、场景和范围，不再联系使用者或收集反馈。决策日志已有五项明确实质修改索引，普通批准不改成否决；过程摘要与原始会话分别说明；27条关键原文已按用户确认入库，入口为docs/evidence/README.md。Sprint 2 最终总结（docs/sprint-2-review.md）与项目最终复盘（retrospective.md）已据现有材料整理，G-03已完成。两位成员的姓名学号、具体分工及 Codex / GPT-6.1 Sol 声明以最新 README 为准，G-05已整理。G-04已整理：NFR报告、23 FR/4 NFR追溯及55个通过方法、脱敏日志/截图/结果和SHA-256清单已入库。scripts/verify-final-flows.mjs只调整原业务断言的环境、端口和独立输出，已实际跑通12组和正常重启；197/202全量沿用同源码原运行，不冒充新全量。后续优先G-06：最终版由另一成员干净检出并按README实际初始化、启动和记录，当前既有工作副本复现不代替该项；A-6建议规模已于2026-12-12实际完成：两模式各20轮、每轮50请求，共2000条竞争请求，另有19项交错复验通过。证据位于docs/verification/concurrency-2026-12-12/README.md；业务代码未改，首轮检查脚本的字段误读和修正保留。不要把这19项与旧197/202相加当作新全量。2026-12-12用户授权将此前确认的27条原文节选发布main，首页及四份阅读稿、逐条记录和校验清单位于docs/evidence，decision-log.md末尾已设跳转链接。完整源日志仍只在本机保留，不属于此次入库范围。后续仅保留G-06干净检出，用户会稍后安排实际执行人。实验 A 既有证据冻结。未经我明确授权，保持已有功能和 main，等待我给出新的具体任务。
~~~
