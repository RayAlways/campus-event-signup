---
title: K盘环境搭建暂停与接续记录
date: 2026-12-04
status: historical-pause-snapshot
resumedOn: 2026-12-05
branch: build/k-drive-environment
sourceCommit: 188bf677b744782f06c1d4b1f76cc89e20ebd904
---

# K 盘环境搭建接续记录

> 2026-12-05 更新：用户已通过 D-056 恢复，要求不补交暂停检查点。已从 K 盘现有环境继续，原标记保留及跨库拒绝等验证已过；当前结果以 docs/local-environment.md 与 docs/verification/environment-2026-12-05.md 为准。以下保留昨日暂停时的事实与待办，不能当成当前停止指令。

用户要求“额度快不够了，你可以停下了然后保存一下进度，明天继续”，本轮在环境验证阶段暂停。继续日期为 2026 年 12 月 5 日；必须由用户恢复后再推进，不因看到本文就自动继续。

## 当前工作位置

- 项目工作副本：`K:/campus-event-signup`；工作分支 `build/k-drive-environment`。原 C 盘副本保留，本轮新文件均放在 K 盘，没有在原 C 盘项目继续写文件。
- 官方实施流程只渲染一次，位置 `_bmad/render/bmad-build/campus-event-signup-fbd9a340b0d7/65b3dadc1654d580411e/workflow.md`；已走到 oneshot 的 Implement，未进入 Review/Finalize。
- 当前规格：[_bmad-output/implementation-artifacts/spec-k-drive-development-environment.md](../_bmad-output/implementation-artifacts/spec-k-drive-development-environment.md)，保持 in-progress，另标记工作暂停；冻结意图不改。
- 本机工具、缓存、下载包、数据、密码及运行文件均在 `.local/`，已由 `.gitignore` 与本机 exclude 排除，不上传工具二进制或密码。

## 已完成且实际验证

| 项目 | 真实结果 |
|---|---|
| 仓库 | 从 GitHub main 188bf67 克隆到 K 盘，并建立本轮工作分支 |
| JDK | Temurin `21.0.13.1+2-LTS`，`java -version` 正常，位置 `.local/tools/jdk` |
| Maven | `3.10.1`，`mvn --version` 正常，位置 `.local/tools/maven` |
| Node/npm | 复用 `K:/nodejs` 的 `v22.22.2` / `10.9.7`，版本命令正常 |
| MySQL 包 | 官方 ZIP `8.4.13.1` 已校验并解压；实际 mysqld/SQL VERSION 报告 `8.4.13`，保留原始事实，后续核对包版本与引擎版本表达，不静默改锁文件 |
| MySQL 运行 | 成功监听 `127.0.0.1:3307`，未注册系统服务；数据与 tmpdir 在 K 盘 |
| 开发/测试库 | `campus_event_dev`、`campus_event_test` 已建立，以独立项目账号分别连接成功 |
| 密码 | 随机生成，保存在 `.local/secrets/`；目录限制当前用户和 SYSTEM 访问，未输出或提交密码 |
| 本地持久性夹具 | 单独建立 `campus_env_check.persistence_probe`，不是应用业务表；标记 `f269140d-d752-49a9-8c8d-73d2dbd7be96` |
| 停机 | 用户要求暂停后执行 `scripts/mysql.ps1 -Action Stop`，输出“项目 MySQL 已正常停止，数据保留”；未继续做重启测试 |
| 脚本语法 | PowerShell AST 语法检查通过；这不是完整功能/独立代码审查 |

官方 JDK SHA256、Maven SHA512、MySQL 发布 MD5 均在安装时与文件实际散列比对通过。MySQL 官方未取得 SHA256；本地安装标记另外保存下载包 SHA256，仅作此次归档指纹，不伪称官方发布值。来源、精确包与校验值在 [scripts/tools-lock.json](../scripts/tools-lock.json)，下载包与本机安装标记仍在 `.local`。

## 已写入的脚本

- [dev-env.ps1](../scripts/dev-env.ps1)：按项目目录把临时文件、Java/Maven/npm/uv/Python 缓存指向 K 盘，仅改变当前进程环境，不修改全局 PATH。
- [install-tools.ps1](../scripts/install-tools.ps1)：下载固定的官方便携包，校验后解压，记录安装标记；不覆盖与锁文件不符的既有工具。
- [mysql.ps1](../scripts/mysql.ps1)：项目数据库启动/正常停止/连接检查/载入环境变量；只绑定本机，开发和测试账号分离，私密值不进命令行或输出。

## 明天从哪里继续

先进入 K 盘仓库并读取 AGENTS.md、共同规则、本记录和当前规格；核对 GitHub 分支/本地差异，再按已有 oneshot 流程继续，**不要重复渲染 workflow，不要从头重新下载工具，也不要重建或删除数据目录**。

在 PowerShell 中：

```powershell
Set-Location K:/campus-event-signup
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/mysql.ps1 -Action Check
```

Start/Check 在本轮已实际成功；明天需要核对检查文件中的 persistenceMarker 是否仍为上面的标记，才能证明正常停止/重启持久性。当前只创建并读取了夹具，**尚未证明重启后保留**。

随后依次：

1. 完成尚未执行的正常重启、账号隔离和缓存落盘检查；核对 MySQL 包/引擎版本表达。
2. 按 oneshot 的 Review 启动独立审查，核实发现后修补/记录；本轮没有进行该审查，不直接把环境规格改 done。
3. 补实际运行说明与验证证据，再按真实结果收尾。用户已授权阶段成果提交 GitHub；本轮为暂停检查点，不自动合并 main。
4. 环境任务通过后，才继续 Story 1.1 的 Vue/Spring Boot 脚手架及真实注册。当前没有生成应用源码、注册页面、业务迁移或应用测试，sprint-status 的故事仍为 backlog，不冒称 Story 1.1 完成。

没有任何待后台下载任务；本次启动的 MySQL 已正常停止。工具和数据库数据均留在 K 盘，明天继续使用。
