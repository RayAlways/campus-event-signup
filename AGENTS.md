<!-- bmad:context -->
<!-- Verified 2026-12-04 against b0bc2bac7d269ad253c39bc521550ac6ee4c2019. -->

## campus-event-signup

两人协作的活动报名课程项目，Vue＋Spring Boot＋MySQL。业务代码任务先读 project-context.md、docs/api-contract.md 和 _bmad-output/planning-artifacts/epics.md；已批准规范不等于已实现。

## Policy

- 阶段成果提交并推送 GitHub；先核对远程并保留组员更新。准确说明所在分支，合并 main 按当前任务授权执行。
- 业务规则变更保留决定及追溯；不伪造用户发言、测试、冲刺或实验 A 证据，不将第三方 BMAD 代码计作本组实现。

## Running and verifying

- 依赖固定到已确认种子；在实际 README/构建清单核对启动与测试命令，不把未执行命令写成成功证据。
- 集成与并发验收用真实 MySQL 独立测试库；不得用 Mock/H2 或前端假响应代替一致性证据。

## Conventions that differ from defaults

- 已存在活动写先锁活动根，所有业务/历史/通知/回执共享一个事务；禁止 REQUIRES_NEW、持锁外部调用或提交后补写。
- CONFIRMED 计数是唯一名额真值，退出待审仍占位；容量与人数同一 SQL 快照读取，取消成功记录仅作历史。
- 队列保留原提交时间与活动内序号；退出/扩容/模式迁移同事务优先补录旧队列，新报名不得插队。
- 重报新建 attempt；旧请求只操作原对象及当前指针，退出请求独立，不复用历史终态。
- 活动锁后另取数据库 UTC 时间并最终复核；不得用客户端时间放行，已截止不因改期重开。
- Session 身份与资源所有权由服务端核对，保留注册/登录等写操作 CSRF；公告和说明按纯文本展示。
- 变更前快照原成功名单；本次新补录者不追加入同次通知，业务/通知失败整体回滚。
- 身份及目标权限通过后先重放原成功回执，再做新执行的时限/版本检查；同键异命令拒绝。
- BIGINT ID/版本/序号传 JSON 字符串；公告与活动配置版本分开，字段与枚举只采用共同 API 契约。
- Flyway 按故事需要迁移；不改写共享过的迁移、不启动清库，不提交真实密码、Cookie 或私人理由。

<!-- /bmad:context -->
