# 并发性验证报告（2026-12-12）

**结果：通过。** 在真实 MySQL 独立测试库执行两模式各 20 轮、每轮 50 条并发竞争请求；40 轮共 2,000 条竞争请求全部满足名额和状态断言。另复验现有 19 项并发、幂等及队列交错用例，19 项通过，0 失败/错误/跳过。

## 1. 版本与环境

- 验证来源：main `c0445fe8df523ae7c251a77c6ddf831011959594`；backend/frontend 与此前已验证功能来源一致，本轮没有修改业务代码。
- 运行环境：win32 10.0.26200；AMD Ryzen 9 8940HX with Radeon Graphics        ，可用逻辑 CPU 32；内存 32 GiB；Node v22.22.2；MySQL 8.4.13。
- 应用：8081，明确选择 `campus_event_test`；JAR SHA-256 见 [environment.json](environment.json)，与此前构建指纹相同。没有用 Mock、H2 或假响应代替数据库一致性。
- HTTP 完整运行：2026-12-12 09:47:40 至 2026-12-12 09:47:55（北京时间），脚本用时 15.817 秒。该时间不是开发工时。

## 2. 50 请求争最后 1 席

每轮创建独立的新活动、报名槽位和申请，容量 3，先通过真实接口录入 2 名成功参与者，再竞争最后 1 席。两名原成功者必须一直保留。每轮初始业务状态独立，不截断整库；52 个合成账号跨轮复用，口令运行时随机生成、不输出。

先到先得模式让 50 个不同参与者同时报名；审核模式先收齐 50 条待审，再由发起者并发处理这 50 条申请。每个写请求有独立幂等键，CSRF 在竞争前取得；屏障后释放全部请求，客户端每轮最多 50 条未完成请求，客户端请求任务的最大启动时间跨度分别为 3.817 / 4.247 ms（不等同于服务端到达时间）。

| 场景 | 轮数 | 每轮并发 | 竞争请求 | 成功 | 409 CAPACITY_FULL | 意外响应 | 客户端 P95 |
|---|---|---|---|---|---|---|---|
| 先到先得报名 | 20 | 50 | 1000 | 20 | 980 | 0 | 69.9 ms |
| 发起者审核通过 | 20 | 50 | 1000 | 20 | 980 | 0 | 57.6 ms |

每轮都核对：

- 恰好 1 条成功、49 条明确满额，0 意外响应；首次报名成功为 201，审核通过为 200。满额 409 是预期业务结果。
- 公开详情、参加管理和真实 MySQL 都是容量 3、成功 3、余位 0；原两名成功者与唯一胜出者均在名单，用户名不重复。
- 先到先得只有 3 条真实报名尝试；审核模式共 52 条尝试，成功 3、剩余 49 条仍待审，未误批或丢失待审。
- SQL 直接计数确认：3 个当前成功槽位，0 个同槽位重复成功记录，0 候补。没有超额或负余位。

[逐轮结果和 2,000 条请求样本](load-results.json) · [实际控制台记录](load-console.log)

准备/断言请求另计：设置 1408 条、竞争 2000 条、断言读取 120 条，HTTP 合计 3528 条；不把这些请求混称为 2,000 个不同用户。P95 包含大量满额拒绝，仅反映本次本机末席场景，不作为生产吞吐或完整用户体验指标。

## 3. 交错竞争专项

19 个现有真实 HTTP/MySQL 集成方法单独复验，来源和用例名见 [targeted-cases.json](targeted-cases.json)，原控制台结论行见 [targeted-summary.log](targeted-summary.log)。未重复整套前端 197/后端 202 项；19 项是原有方法的专项复验，不能与旧全量数量相加为新覆盖数量。

- `EnrollmentIntegrationTests`：3 项。
- `ParticipationReviewIntegrationTests`：2 项。
- `ParticipationWithdrawalIntegrationTests`：1 项。
- `ParticipationExitIntegrationTests`：1 项。
- `PublicActivityIntegrationTests`：1 项。
- `ActivityInformationIntegrationTests`：11 项。

范围涵盖同人重复命令与幂等重放、跨活动键冲突、退出与新报名竞争、退出和审核/撤回竞争、退出批准后补录、候补撤回与补录、模式切换与旧页面、扩容与新报名/模式切换、缩容与审核、取消与报名/退出，以及公告首次发布和同 SQL 快照。各专项按原测试定义的并发度运行，不宣称所有交错组合均执行了 50×20。

## 4. 首次检查脚本问题与修正

第一次尝试的首轮实际竞争已经是一条成功、49 条满额，数据库成功人数和成功槽位均为 3。随后检查器误读不存在的 roster.userId，导致集合只有一个 undefined 值而断言失败。契约中的 RosterEntry 使用 username；只修正检查器的名单身份比对，业务代码未改。

[首次结果](attempt-1/load-results.json)、[首次控制台](attempt-1/load-console.log)、[当时脚本](attempt-1/verify-concurrency.source.mjs)及[修正说明与数据库复核](harness-correction.json)均保留。修正后重新完整执行上述 40 轮，首次尝试不并入本次 2,000 条竞争样本。

## 5. 数据保护与复现

开发库 users/activities/registration_attempts 前后均为 2 / 1 / 0，见 [environment.json](environment.json)。8081 测试应用和 MySQL 已正常停止，数据保留；开发应用 8080 本轮未启动，见 [结束状态](runtime-closure.json)。完整旧全量 XML 事先备份到本地忽略目录；本报告只导出新专项的用例名/结果，不公开 XML 环境属性、密码、Cookie 或 CSRF。

复现前按根 README 准备 K 盘环境、依赖和同版本构建。专项集成测试会重置独立测试库夹具，先正常停止使用该测试库的 8081 应用。在 PowerShell 7 中执行：

```powershell
Set-Location K:/campus-event-signup
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/mysql.ps1 -Action Env
$selection = (Get-Content docs/verification/concurrency-2026-12-12/targeted-cases.json -Raw | ConvertFrom-Json).selector
Push-Location backend
./mvnw.cmd -B -ntp ("-Dtest=" + $selection) test
Pop-Location
./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase
$env:CAMPUS_VERIFY_PORT = '8081'
$env:CAMPUS_CONCURRENCY = '50'
$env:CAMPUS_CONCURRENCY_ROUNDS = '20'
node scripts/verify-concurrency.mjs
./scripts/app.ps1 -Action Stop -Port 8081
```

脚本默认使用新时间戳/随机目录保存结果，不覆盖原证据；两种模式均完成才返回通过。确认其他项目应用已经停止后，可用 mysql.ps1 的 Stop 正常停止数据库。入口见 [verify-concurrency.mjs](../../../scripts/verify-concurrency.mjs)。

## 6. 证据边界

[清单与 SHA-256](manifest.json)记录本包各文件及复现入口。保留实际执行脚本快照，仓库入口只规范 LF 换行，断言无变化。新证据补齐 A-6 的两种模式末席规模及上述交错范围；不代表异常断电恢复、互联网压力或所有竞争组合的穷尽证明。G-06 最终版由另一执行人干净检出仍待安排，本次在既有工作副本验证，不替代该项。
