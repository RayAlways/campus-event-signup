---
title: K盘本地开发环境
updated: 2026-12-06
scope: Windows x64、K盘项目专用环境
---

# 本地环境使用说明

工作目录为 `K:/campus-event-signup`。新增工具、数据库、缓存、下载与临时文件位于 `.local/`，不进入 Git；环境只在当前 PowerShell 进程生效，不修改全局 PATH、不安装 Windows 服务。脚本要求 PowerShell 7 及以上，当前验证版本为 7.6.9；Git 与 Node.js/npm 复用本机已有安装。

## 固定工具

| 工具 | 本机实测 | 来源/位置 |
|---|---|---|
| Java | Temurin 21.0.13.1+2-LTS | `.local/tools/jdk`；官方 ZIP SHA256 |
| Maven | 3.10.1 | `.local/tools/maven`；Apache ZIP SHA512 |
| MySQL | 文件版本 8.4.13.1，服务端 VERSION() 为 8.4.13 | `.local/tools/mysql`；官方 ZIP 发布 MD5，另存本地 SHA256 指纹 |
| Node/npm | v22.22.2 / 10.9.7 | 复用 `K:/nodejs`，满足已选 Vue/Vite 版本要求 |

精确下载地址与官方校验值见 [tools-lock.json](../scripts/tools-lock.json)。MySQL 的文件版本与引擎显示已分别实测，不因显示位数不同改成另一个下载包。MySQL 未取得官方 SHA256，不把本地计算值称为官方发布值。

## 首次安装与日常使用

在 PowerShell 7 中进入 K 盘检出目录：

```powershell
Set-Location K:/campus-event-signup
./scripts/install-tools.ps1 -Tool all
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
```

首次执行这组命令会下载/校验并解压工具，再初始化项目数据库并生成随机凭据；再次执行安装会核对安装标记后复用，不重复下载。解压先在临时目录完成，验证后才发布正式目录；中断后重试不会把暂存半成品当成已安装。旧版留下的无标记正式目录仍会明确报错，保留原文件供核查，不自动覆盖。

每次打开新终端，先加载 `dev-env.ps1`。数据库已运行时 Start 可重复执行；暂停工作时正常停止：

```powershell
./scripts/mysql.ps1 -Action Check
./scripts/mysql.ps1 -Action Stop
```

Stop 可重复执行，不删除数据库数据。不要通过删除 `.local/data` 或强制杀进程来重置环境。`install-tools.ps1` 只负责工具，Start 才负责初始化/启动项目数据库。

可复现的检查入口已随仓库保存：

```powershell
./scripts/verify-env.ps1
./scripts/verify-env.ps1 -Restart
```

第一条只查询/检查当前项目环境；第二条显式允许正常停止并启动本项目数据库，以检查数据保留。运行前先 Start，不对共享/生产实例执行重启检查；脚本还会拒绝 PID 指向相同程序但不同项目配置的实例。

## 数据库与凭据

- 地址为 `127.0.0.1:3307`，只允许本机连接；不占用默认 3306，不启用额外 MySQL X 监听端口。
- 开发库 `campus_event_dev` 与账号 `campus_dev`、测试库 `campus_event_test` 与账号 `campus_test` 分离；两账号均已验证不能进入对方数据库。
- `.local/secrets/database.json` 及 client ini 保存本机随机密码；整个 `.local`（含数据库、配置、运行及工具目录）仅限当前 Windows 用户与 SYSTEM 访问。不得截图、粘贴或提交私密文件。
- `.local/data/mysql` 为数据库数据，`.local/run` 为进程/日志与检查结果。`campus_env_check.persistence_probe` 仅作环境重启检查，不是应用业务表；业务表由应用启动时的Flyway迁移创建；当前应用已有V1–V9，首次环境Start本身不创建应用业务表。
- 需要为未来 Spring Boot 进程载入凭据时，执行 `./scripts/mysql.ps1 -Action Env`。它只设置当前终端的 `SPRING_DATASOURCE_*` 与 `CAMPUS_TEST_DB_*`，不会打印密码；不要输出完整环境变量列表。
- 新数据库使用 `--initialize` 生成受保护的一次性 root 口令，不会以空 root 口令开放 TCP。账户设置完成后私密初始化日志中的临时值脱敏；失败时尝试正常停机，不重置或删除数据。
- 客户端只读本项目的指定配置，并禁用 login-path 文件，避免其他 MySQL 配置混入；相对配置文件名配合私密工作目录处理中文路径。
- Windows MySQL 路径须可由系统 ANSI 代码页表示。脚本按实际系统代码页无损写服务器配置，遇到不可表示字符明确拒绝；不更改系统语言或代码页。[官方平台限制](https://dev.mysql.com/doc/refman/8.4/en/windows-restrictions.html)
- 项目启动使用官方 `--no-monitor`，由脚本正常 Stop/Start 重启，不使用 SQL RESTART；这也避免监控进程二次解释中文/空格启动路径。[官方 Windows 说明](https://dev.mysql.com/doc/refman/8.4/en/windows-installation.html)

## 验证与缓存位置

已验证正常停止/启动后原持久性标记保持、重复 Start/Stop、开发/测试账号连接和跨库拒绝、K盘目录及私密权限。完整实测结果另存[环境验证记录](verification/environment-2026-12-05.md)。这些是工具/数据库环境检查，不是应用注册、NFR或 Story 1.1 全部验收。

```powershell
. ./scripts/dev-env.ps1
java -version
mvn --version
node --version
npm --version
mysqld --version
npm config get cache
```

临时目录为 `.local/tmp`；Java user.home 为 `.local/user`；Maven 仓库 `.local/cache/maven-repository`，Wrapper 用户目录 `.local/cache/maven-user`；npm 缓存 `.local/cache/npm`、用户配置 `.local/config/npmrc`；uv/Python 缓存也在 `.local/cache`。项目版本控制仍使用原有 Git 配置，未重写用户 HOME。

当前Epic1/2共14条应用故事已实现并合入main；下一项为Story3.1。前任机器已启动开发预览，组员机器仍需按上述入口独立初始化和验证；最新接续见[交接报告](handoff.md)和[启动提示词](codex-startup-prompt.md)。
