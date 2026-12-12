# 全新拉取与启动验证报告

## 结论与执行信息

**验证通过。** 2026-12-12 从 GitHub 全新克隆，在新目录下载固定版本工具、生成本机配置、初始化真实 MySQL、安装依赖、构建和启动，并通过真实 Edge 页面完成注册、登录、创建并发布活动、报名及名单核对。正常应用重启后，原账号可重新登录，原报名仍为 `CONFIRMED`。

| 项目 | 实际记录 |
|---|---|
| 实际执行人 | **Codex**，按本轮用户授权在本机执行命令和 Playwright 浏览器操作；没有另一成员人工操作的记录，不将自动化执行署名为雷龙或何欣阳。 |
| 日期与时区 | 2026-12-12，北京时间（Asia/Shanghai，UTC+08:00）；克隆约 10:34，初始快照 10:36:05，最终浏览器验证 10:43:09–10:43:21，最终构建于 10:44:15 成功。JSON 中带 `Z` 的时间为 UTC。 |
| 仓库 / 分支 | [RayAlways/campus-event-signup](https://github.com/RayAlways/campus-event-signup)，`main`。 |
| 被验证源码提交 | [`ddeab1f3e2d386cefad88286fa69d74da753688d`](https://github.com/RayAlways/campus-event-signup/commit/ddeab1f3e2d386cefad88286fa69d74da753688d)，`fix: remove drive restriction from project startup`。本次提交只补验证材料和核对表，不改业务源码或启动脚本。 |
| 全新拉取目录 | `K:\demo\campus-event-signup`。克隆前该目标不存在；不是 `K:\campus-event-signup` 等旧副本。 |
| 访问地址 | [活动广场](http://127.0.0.1:8080/activities)、[注册](http://127.0.0.1:8080/register)、[本轮最终活动](http://127.0.0.1:8080/activities/3)。仅绑定本机。 |
| 完成时运行状态 | MySQL `127.0.0.1:3307` 和应用 `127.0.0.1:8080` 保持运行，数据保留；最终 HTTP 200 和活动状态见[最终检查](clean-clone-run/10-final-status.json)。 |

## 电脑与软件环境

| 项目 | 实际环境 |
|---|---|
| 电脑 | Lenovo 83LT；AMD Ryzen 9 8940HX，16 核 / 32 线程；物理内存约 31.8 GiB。 |
| 系统 | Windows x64，25H2，Build **26200.9457**。Java 识别为 Windows 11；Windows 注册表 `ProductName` 仍返回 `Windows 10 Home China`，原始字段如实保留。 |
| 终端 / Git | PowerShell **7.7.0**；Git **2.54.0.windows.1**。 |
| Node / npm | **22.22.2 / 10.9.7**，使用本机预装版本。 |
| JDK / Maven | 脚本新下载的 Temurin **21.0.13.1+2-LTS**、Apache Maven **3.10.1**。 |
| MySQL | 新下载工具包 **8.4.13.1**；服务端 **8.4.13**，真实 MySQL，项目数据目录位于本次克隆的 `.local/data/mysql/`。 |
| 前后端 | 锁文件安装 Vue **3.5.46**、Vue Router **5.5.1**、Vite **8.3.8**、Playwright Core **1.65.2**；Spring Boot **4.2.0**。 |
| 浏览器 | 本机 Microsoft Edge **158.0.4370.61**，真实 Chromium 引擎、无头模式，1440×1000，时区 Asia/Shanghai。 |

来源：[初始环境快照](clean-clone-run/01-clean-clone.json)、[电脑原始环境](clean-clone-run/computer-environment.json)、[工具安装记录](clean-clone-run/02-tool-install.txt)、[数据库环境](clean-clone-run/mysql-environment.json)、[工具锁文件](../../scripts/tools-lock.json)。

## 全新目录与配置来源

全新 `git clone` 后、运行安装脚本前记录[初始快照](clean-clone-run/01-clean-clone.json)：`gitStatus` 为空，`.local`、`frontend/node_modules`、`frontend/dist`、`backend/target` 全部不存在。首轮浏览器还实测活动列表为空，见[首轮检查第一项](clean-clone-run/attempt-1/07-browser-checks.json)。

工具压缩包由 [install-tools.ps1](../../scripts/install-tools.ps1) 根据锁文件重新下载并校验；npm/Maven 依赖缓存在本次目录的 `.local/cache/`。没有从旧项目复制 `.local`、配置、数据库、依赖目录、`dist` 或 `target`。

[mysql.ps1](../../scripts/mysql.ps1) 首次初始化本次数据目录，随机生成 root、开发和测试账号的密码，创建 `campus_event_dev` 与 `campus_event_test`；配置和凭据只留在被忽略的 `.local/`。应用按 README 默认连接本次新建的开发库，由 Flyway 从空 schema 执行 **V1–V12 共 12 项迁移**，见[首次应用启动日志](clean-clone-run/application-first-start.txt)。本次没有执行并发或集成测试，不将开发库上的页面操作称为测试库一致性验收。

验证用账号均由页面新注册，密码在脚本内随机生成、只在进程内存中使用。两次脚本修正后均保留此前合成记录，没有清库：最终目录中有三轮验证产生的活动；最终通过的活动 ID 为 **`3`**，发起者用户 ID 为 `5`，参与者用户 ID 为 `6`，报名 attempt ID 为 `2`。

## 实际安装、构建与启动命令

在 PowerShell 7 中实际执行了以下 README 路径；目标目录是新建目录。

```powershell
New-Item -ItemType Directory -Path 'K:\demo' -Force
git clone https://github.com/RayAlways/campus-event-signup.git K:\demo\campus-event-signup
Set-Location K:\demo\campus-event-signup
git rev-parse HEAD
git status --porcelain

./scripts/install-tools.ps1 -Tool all
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Build
./scripts/app.ps1 -Action Start -Port 8080
```

安装和初始化记录：[工具安装](clean-clone-run/02-tool-install.txt)、[数据库初始化](clean-clone-run/03-database-init.txt)、[应用首次启动](clean-clone-run/05-app-start.txt)。

`Build` 实际调用：

```text
frontend: npm.cmd ci --no-audit --no-fund
frontend: npm.cmd run build
backend:  ./mvnw.cmd -B -ntp -DskipTests clean package
```

第一次构建于 10:40:16 输出 `BUILD SUCCESS`，但 PowerShell 转录遗漏了原生命令输出。为交付可复核的完整构建记录，正常停止应用后，再执行并重定向输出：

```powershell
./scripts/app.ps1 -Action Stop -Port 8080
& { ./scripts/app.ps1 -Action Build } *>&1 |
  Tee-Object -FilePath ./docs/verification/clean-clone-run/04-build.txt
& { ./scripts/app.ps1 -Action Start -Port 8080 } *>&1 |
  Tee-Object -FilePath ./docs/verification/clean-clone-run/09-final-start.txt
```

最终结果：npm 安装 **162** 个包；Vite 转换 **54** 个模块，生成生产资源；Maven 编译 **44** 个主源码文件和 **16** 个测试源码文件，打包后输出 **`BUILD SUCCESS`**，Maven 阶段耗时 **15.842 秒**。完整记录见[最终构建日志](clean-clone-run/04-build.txt)。JAR 包含 `static/index.html`，测试专用夹具未进入交付 JAR，见[JAR 检查](clean-clone-run/jar-check.json)；最终 JAR 的 SHA-256 见[最终状态](clean-clone-run/10-final-status.json)。

**`-DskipTests` 跳过了测试执行。** 本次没有运行 `app.ps1 -Action Test`，不声称重新通过历史 197/202 项测试、全量业务验收或并发验收。

## 实际操作和运行证据

页面注册、登录、保存草稿、发布、报名均由真实 Edge UI 提交；只用真实后端 GET 接口补充核对状态。未使用请求拦截、Mock、H2、前端假响应或 SQL 插入业务数据。最终检查共 **15 项通过**，逐项时间、状态和关联 ID 见[结果 JSON](clean-clone-run/07-browser-checks.json)，终端输出见[浏览器运行记录](clean-clone-run/08-browser-run.txt)。

| 实际检查 | 实际结果 | 截图 / 证据 |
|---|---|---|
| 发起者和参与者注册 | 两次 HTTP 201；提示注册成功、未自动登录；截图时已无密码输入框。 | [注册成功](clean-clone-run/screenshots/01-registration-success.png) |
| 两个账号分别登录 | HTTP 200，服务器用户 ID 与注册结果一致，页面显示当前账号。 | [登录成功](clean-clone-run/screenshots/02-login-success.png) |
| 创建完整活动草稿 | HTTP 201；填写标题、说明、地点、容量 3、先到先得、自由退出及报名/活动时间。匿名读取草稿返回 404。 | [草稿保存](clean-clone-run/screenshots/03-draft-created.png) |
| 发布活动 | HTTP 200，状态为 `PUBLISHED`，页面显示已发布。 | [发布成功](clean-clone-run/screenshots/04-activity-published.png) |
| 匿名浏览 | 活动出现在活动广场，点击可查看公开详情；报名人数初始为 0。 | [公开详情](clean-clone-run/screenshots/05-public-activity.png) |
| 参与者点击“报名参加” | HTTP 201；页面显示报名成功；服务器 `hasParticipation=true`、`currentAttempt.state=CONFIRMED`，成功人数 1。 | [报名成功](clean-clone-run/screenshots/06-enrollment-success.png) |
| 刷新和“我的报名” | 刷新后仍为同一 attempt；我的报名列出该活动。 | [我的报名](clean-clone-run/screenshots/07-my-participations.png) |
| 发起者查看当前成功名单 | 当前成功 1、剩余名额 2；名单中的用户名与参与者一致。 | [发起者名单](clean-clone-run/screenshots/08-owner-roster.png) |
| 正常应用重启 | `app.ps1 -Action Restart -Port 8080`；旧会话查本人返回 401；原账号重新登录 200；原 attempt 仍 `CONFIRMED`，成功人数仍为 1。 | [重启记录](clean-clone-run/06-app-restart.txt)、[重启启动日志](clean-clone-run/application-restart.txt)、[重启后页面](clean-clone-run/screenshots/09-after-restart.png) |
| 最终重新构建并启动 | `/activities` 返回 200；活动 3 仍为已发布、成功人数 1，服务保持运行。 | [最终启动](clean-clone-run/09-final-start.txt)、[完整启动日志](clean-clone-run/application-final-start.txt)、[最终状态](clean-clone-run/10-final-status.json) |

本次使用临时 Playwright 脚本操作真实页面。最终复验前实际已有两轮保留的活动，检查器按已有活动数 2 继续核对，没有重置数据库。自动审批对账号操作脚本提出凭据公开风险后，三个脚本均移入本地忽略目录 `.local/run/clean-clone-private-scripts/`，不随材料公开；报告、逐项结果、原始终端记录及截图保留，密码和会话值不入库。

## 遇到的问题与解决方法

1. **执行环境权限。** `K:\demo` 不在初始可写工作区；沙箱内部分 Git 工作区/CIM 检查也失败。使用针对该用户指定目录的受控授权执行后，克隆、状态检查和启动正常。没有用旧目录替代验证目录。
2. **上游元数据警告。** Maven 两次构建均出现 Flyway GitHub Packages 与 Redgate MavenFeed 的 `prefixes.txt` HTTP 401，以及弃用 API 编译提示。没有填入任何私人令牌或修改依赖版本；构建继续完成并输出 `BUILD SUCCESS`。这是保留的警告，不记为“零警告”。部分 javac 中文提示在原始终端解码时乱码，原日志未改写。
3. **首次构建转录不完整。** `Start-Transcript` 保留了 PowerShell 信息，但漏掉 npm/Maven 原生命令 stdout。原[首次构建转录](clean-clone-run/04-first-build-transcript.txt)保留；改用 `*>&1 | Tee-Object`，正常停应用后重新构建，得到包含 `Tests are skipped`、JAR 路径和 `BUILD SUCCESS` 的[完整记录](clean-clone-run/04-build.txt)。
4. **首轮浏览器脚本等待输出超时。** UI 至名单核对已通过，应用正常停止并重启；脚本以管道捕获 `execFileSync` 子进程输出时得到 `spawnSync pwsh ETIMEDOUT`，没有完成该轮重启后的重新登录断言。改为文件描述符直接落盘，消除对输出管道结束的等待。首轮[结果](clean-clone-run/attempt-1/07-browser-checks.json)、[终端记录](clean-clone-run/attempt-1/08-browser-run.txt)和[截图](clean-clone-run/attempt-1/screenshots/)原样保留，`success=false` 未改为成功。
5. **第二轮同名活动定位冲突。** 保留首轮数据后，两个同名活动使 Playwright 严格定位匹配两条链接。最终脚本给新活动标题添加时间戳，第三轮全流程及重启检查通过。第二轮[失败结果](clean-clone-run/attempt-2/07-browser-checks.json)、[终端记录](clean-clone-run/attempt-2/08-browser-run.txt)及[已有截图](clean-clone-run/attempt-2/screenshots/)保留。上述两项均为本次取证脚本问题，未据此修改业务代码或清空数据库。

## 证据边界、隐私与核对表

本次只证明指定提交在这台电脑的全新目录上可独立安装、构建、启动，以及表中实际执行的先到先得主流程、名单读取和正常应用重启。没有重新检查审核报名、退出审批、候补、取消、通知、并发、安全专项、HTTPS 或 MySQL 进程重启；历史报告保持原范围，不将本次检查数量与历史全量测试相加。

截图来自真实页面，账号、昵称、活动和地点均为合成验证数据。未保存或提交明文密码、密码哈希、Cookie 值、CSRF 令牌值、浏览器 profile、网络抓包、数据库文件或 `.local`；随机账号密码仅在验证进程内存中存在。报告、日志、JSON 和截图的文件级校验见[SHA-256 清单](clean-clone-run/SHA256SUMS.txt)。

已依据本轮用户明确授权，把[最终课程作业核对表 G-06](../assignment-checklist.md#6-材料整理状态与后续顺序)更新为完成并链接本报告。实际执行人仍为 Codex；本报告不作为另一成员亲自操作的证明。材料提交 SHA 由 GitHub 提交历史及本次交付回复提供，被验证源码 SHA 始终为上文固定基线。
