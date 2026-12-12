# 最终 NFR 验证报告

更新日期：2026-12-12。按正式 PRD 的 NFR-01–NFR-04 汇总现有实现和实际验证。主代码验证基线 `5887dd6`（功能提交 `0b52c1b`），后续 `d8f0d9e` 合并保持相同 tree；本轮并发验证基线 `c0445fe` 的业务源码无差异。新复现脚本只调整输出目录、端口及环境提示，实际运行记录另存，未重跑相同源码的 197/202 全量测试。

## 1. 结论与证据入口

| NFR | 结论 | 主要证据 |
|---|---|---|
| [NFR-01 名额与状态一致性](#nfr-01) | 所列并发、一致性及回滚场景有通过证据；A-6 末席规模及 19 项交错复验已通过，见[并发报告](concurrency-2026-12-12/README.md) | [T-14](../requirements-traceability.md#t-14)、[T-20](../requirements-traceability.md#t-20)、[T-44](../requirements-traceability.md#t-44)、[T-27](../requirements-traceability.md#t-27)、[T-45](../requirements-traceability.md#t-45)、[T-46](../requirements-traceability.md#t-46) |
| [NFR-02 身份与资源隔离](#nfr-02) | 所列身份、权限、CSRF、私人数据与退出凭据边界有通过证据 | [T-01](../requirements-traceability.md#t-01)、[T-47](../requirements-traceability.md#t-47)、[T-03](../requirements-traceability.md#t-03)、[T-19](../requirements-traceability.md#t-19)、[T-48](../requirements-traceability.md#t-48)、[T-49](../requirements-traceability.md#t-49)、[T-31](../requirements-traceability.md#t-31)、[T-50](../requirements-traceability.md#t-50) |
| [NFR-03 状态持久性与可复现](#nfr-03) | 正常应用/MySQL 重启已验证；最终版本另一成员干净检出记录待 G-06 | [T-28](../requirements-traceability.md#t-28)、[T-51](../requirements-traceability.md#t-51)、[T-32](../requirements-traceability.md#t-32) |
| [NFR-04 变更与通知一致性](#nfr-04) | 所列变更类型、原名单、重复、隔离、故障回滚与已读持久性有通过证据 | [T-52](../requirements-traceability.md#t-52)、[T-41](../requirements-traceability.md#t-41)、[T-53](../requirements-traceability.md#t-53)、[T-54](../requirements-traceability.md#t-54)、[T-55](../requirements-traceability.md#t-55)、[T-46](../requirements-traceability.md#t-46)、[T-34](../requirements-traceability.md#t-34) |

原始独立全量运行于 2026-12-11 18:03:32（北京时间）完成：前端 18 文件 197 项、后端 17 个 JUnit suite 共 202 项，0 失败/错误/跳过，Vue 和 Boot JAR 构建成功。suite 数包含会话超时测试的派生类，不等于独立源码文件数。结果见[完整脱敏日志](final-evidence-2026-12-11/full-test.redacted.txt)和[按用例导出](final-evidence-2026-12-11/backend-cases.json)。

原始 Edge 12 组联动、0 页面错误，结果见[browser-results.json](final-evidence-2026-12-11/browser-results.json)。12 月 11 日新增的浏览器复现入口也已在相同业务版本实际运行，见[复现结果](final-evidence-2026-12-11/reproduction/browser-results.json)。两个运行分别保留，不合并为更大的样本数。

## NFR-01

**目标：名额和状态一致。** CONFIRMED 为唯一名额真值；参加待审/候补不占位，退出待审仍占位。活动根锁和共享事务保护报名、审核、真实退出、迁移、扩容与取消；原受理次序和数据库时间决定补录及处理边界。

实际通过的代表测试：[T-14](../requirements-traceability.md#t-14)、[T-20](../requirements-traceability.md#t-20)、[T-44](../requirements-traceability.md#t-44)、[T-27](../requirements-traceability.md#t-27)、[T-45](../requirements-traceability.md#t-45)、[T-46](../requirements-traceability.md#t-46)。包括直接报名 10 请求×3 轮争末席、参加审核最后一席三轮竞争、同 SQL 快照、直退与补录回滚、扩容与新报名竞争及取消故障回滚。具体断言及实际结果由矩阵链接到源测试和归档 testcase。

浏览器实际串联模式往返、队列保序、扩容录入队首、直退后录入下一位、取消后停止处理，并用两条真实报名请求竞争一个名额，仅一条 201。范围内未发现超额、重复释放或插队断言失败。2026-12-12 另以真实 HTTP 完成 A-6「50 并发、每模式 20 轮」：容量 3、预录入 2 人后争最后 1 席，40 轮共 2,000 条竞争请求，每轮 1 成功、49 满额，0 意外响应；API 和 MySQL 名额/名单一致。另复验 19 项交错用例全部通过。详见[新增并发证据](concurrency-2026-12-12/README.md)，不与旧两请求样本合并。

## NFR-02

**目标：身份、资源与私人信息隔离。** 使用服务端 Session/CSRF，密码 BCrypt；业务身份取当前会话，发起者仅管理自己的活动，参与者仅操作本人记录，通知仅收件人标记已读。

实际通过的代表测试：[T-01](../requirements-traceability.md#t-01)、[T-47](../requirements-traceability.md#t-47)、[T-03](../requirements-traceability.md#t-03)、[T-19](../requirements-traceability.md#t-19)、[T-48](../requirements-traceability.md#t-48)、[T-49](../requirements-traceability.md#t-49)、[T-31](../requirements-traceability.md#t-31)、[T-50](../requirements-traceability.md#t-50)。覆盖注册响应和日志不暴露秘密、注销后旧 Cookie 失效、管理权限和伪造参数、退出请求/审核归属、个人历史及编辑权限。允许和拒绝路径共同验证。

浏览器执行不同会话及匿名公开读取，验证其他用户标记通知返回 403；正常重启后的旧会话返回 401。公开详情按纯文本展示说明和公告，私人退出理由不进入公开 DTO。这里是所列角色与接口的实际验收，不宣称完成渗透测试、现实成员身份核验或全部安全场景审计。

## NFR-03

**目标：正常重启保存已确认业务状态并可按说明运行。** MySQL 持久化，Flyway 追加迁移，前端随 Boot 同源交付；重启后允许 Session 失效，业务数据保持。

状态读取、历史关联和页面直达的代表测试：[T-28](../requirements-traceability.md#t-28)、[T-51](../requirements-traceability.md#t-51)、[T-32](../requirements-traceability.md#t-32)。进程级持久性由实际 Edge 脚本验证：正常停止应用和 MySQL、重新启动、确认旧会话 401、重新登录，再逐项比较活动/公告、变更、成功名单、重报历史、通知及已读；不是用 Mock 响应模拟重启。

原始开发库由 V9 追加到 V12，用户/活动/报名条数保持，见[升级前后计数](final-evidence-2026-12-11/development-data-preserved.json)。本轮复现入口使用已有 K 盘工作副本及独立测试库；最终版本由另一成员从干净检出按 README 初始化的完整记录仍待 G-06。因此本项“正常重启”有通过证据，“另一成员最终干净检出”保持待完成。异常断电恢复不属于已确认范围。

## NFR-04

**目标：变更、通知与成功回执一致。** 锁内快照取变更前成功名单，包含退出待审和已报名发起者；仅参加待审者不收，本次新补录者不追收触发补录的同次通知。业务、历史、通知和回执在同一事务，通知按 change/recipient 唯一。

实际通过的代表测试：[T-52](../requirements-traceability.md#t-52)、[T-41](../requirements-traceability.md#t-41)、[T-53](../requirements-traceability.md#t-53)、[T-54](../requirements-traceability.md#t-54)、[T-55](../requirements-traceability.md#t-55)、[T-46](../requirements-traceability.md#t-46)、[T-34](../requirements-traceability.md#t-34)。覆盖普通信息、公告、模式/队列、容量和取消的原名单及故障回滚；原键重放、同值无变化与不同载荷冲突不重复形成业务变更/通知。

浏览器逐步检查原成功者收件、新补录者无该次追发、退出者不再接收后续取消、显式已读及越权拒绝；正常重启后收件箱和已读状态相同。截图辅助展示，实际集合、数量和状态以源测试及脚本断言为依据。

## 2. 运行与复现

完整全量入口沿用 README 的 `scripts/app.ps1 -Action Test`，需加载 K 盘环境、启动 MySQL，并在重新打包前正常停止本项目应用。完整源码/测试命令未被本轮改写。

浏览器复现入口为 [scripts/verify-final-flows.mjs](../../scripts/verify-final-flows.mjs)。先已有本版本构建（可由 Test 生成），在 PowerShell 7 中执行；脚本会正常重启项目 MySQL，所以先停止共享此实例的项目应用：

```powershell
Set-Location K:/campus-event-signup
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase
$env:CAMPUS_VERIFY_PORT = '8081'
node scripts/verify-final-flows.mjs
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Start -Port 8080
```

脚本先核对该端口使用独立测试库；每轮生成新目录 `.local/run/final-flows-<UTC时间>-<随机后缀>/`，输出 `EVIDENCE_RUN_DIR`，保存实际结果和截图。随机账号/口令只用于测试，口令不输出或写入证据。原 18:07 运行脚本的字节快照另见[原脚本](final-evidence-2026-12-11/verify-cumulative.source.mjs)，复现入口的环境/输出/端口调整与原业务断言分别说明。

## 3. 证据保存与完成边界

所有入库文件和 SHA-256 见[证据包说明](final-evidence-2026-12-11/README.md)及[清单](final-evidence-2026-12-11/manifest.json)。JUnit 只导出用例名/类/状态和计数，省略环境属性与系统输出；完整构建日志仅移除进程属主标签，测试结果未改。数据库、会话、CSRF、真实密码与未脱敏材料不入库。

本次完成 G-04 的证据汇总和发布入口；A-6 末席规模与 19 项交错复验已于 2026-12-12 完成；G-06 最终干净检出由用户稍后安排，关键原始会话节选已按用户确认入库，见[原文索引](../evidence/README.md)，后续以[最新核对表](../assignment-checklist.md)为准。业务源码、实验 A 原始指标和批准快照未改。
