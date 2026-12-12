---
title: 本地开发环境
updated: 2026-12-12
---

# 本地环境使用说明

需要 Windows x64、PowerShell 7+ 和 Git。项目目录可以自选，脚本根据仓库位置自动确定本地配置、工具和数据路径。Node.js/npm 需预先安装并可在终端使用；JDK、Maven 和 MySQL 由项目脚本安装。

## 固定工具

| 工具 | 版本 |
|---|---|
| Java | Temurin 21.0.13.1+2-LTS |
| Maven | 3.10.1 |
| MySQL | 工具包 8.4.13.1，服务端 8.4.13 |
| Node.js / npm | 22.22.2 / 10.9.7 |

下载地址和校验信息见 [tools-lock.json](../scripts/tools-lock.json)。

## 安装与启动

按 [README 启动步骤](../README.md#项目启动步骤)获取项目后，在项目根目录执行：

```powershell
./scripts/install-tools.ps1 -Tool all
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Build
./scripts/app.ps1 -Action Start -Port 8080
```

打开[活动广场](http://127.0.0.1:8080/activities)，自行注册账号后登录。

每次打开新终端先加载 `dev-env.ps1`。日常启动可跳过工具安装与构建，直接启动 MySQL 和应用；修改代码后，先停止应用，再重新构建。

## 停止与检查

正常停止，保留数据库数据：

```powershell
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/mysql.ps1 -Action Stop
```

- 数据库状态检查：`./scripts/mysql.ps1 -Action Check`。
- 环境检查：MySQL 启动后执行 `./scripts/verify-env.ps1`。

## 数据库与配置

MySQL 地址为 `127.0.0.1:3307`，开发库和测试库分别使用独立账号：

| 用途 | 数据库 | 账号 |
|---|---|---|
| 开发运行 | `campus_event_dev` | `campus_dev` |
| 集成与并发测试 | `campus_event_test` | `campus_test` |

首次启动 MySQL 时自动初始化数据库并生成本机凭据，应用启动时由 Flyway 创建或升级业务表。启动脚本自动加载凭据，无需在源码中填写密码。

| 目录 | 内容 |
|---|---|
| `.local/tools/` | JDK、Maven、MySQL |
| `.local/cache/` | 依赖缓存 |
| `.local/data/mysql/` | 数据库数据 |
| `.local/secrets/` | 本机数据库凭据与连接配置 |
| `.local/run/` | 进程信息、日志和检查结果 |
