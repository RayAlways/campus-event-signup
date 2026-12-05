---
title: K 盘项目专用开发环境
type: chore
created: 2026-12-04
status: done
workState: completed
pausedOn: 2026-12-04
resumedOn: 2026-12-05
completedOn: 2026-12-05
route: oneshot
review_loop_iteration: 0
context: [AGENTS.md, project-context.md]
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

用户已要求开始搭建环境，并明确项目文件在 K 盘新建，不在 C 盘新建。当前项目工作副本为 K:/campus-event-signup，复用已经安装在 K 盘的 Git、Node.js/npm；新增的便携 JDK 21、Maven 3.10.1、MySQL 8.4.13.1，以及数据库、依赖缓存、下载和临时文件均保存在项目 .local 下。

交付项目本地的环境配置/搭建与数据库启停脚本、版本来源及实际验证记录。脚本按项目目录计算路径，在其他 K 盘检出位置可复用；不修改全局 PATH、注册系统服务或使用 C 盘默认缓存。下载从官方来源取得并校验，不能静默升级既有固定种子。使用只监听本机的项目数据库端口，建立独立开发/测试库和项目账号；密码保存在被忽略的本地配置中，不输出到会话或提交仓库。已存在的其他文件、软件和数据库不改动，不删除数据库数据。

完成以实际 Java/Maven/Node/npm/MySQL 版本、开发/测试数据库连接、数据库正常停止/重启保留数据及缓存/临时目录落在 K 盘为证。此任务只交付开发环境，不声称注册页面或 Story 1.1 的全部业务 AC 已完成；原批准故事与业务契约不变。环境产物按既有约定提交并推送 GitHub，保持组员可接力。

</frozen-after-approval>

## Implementation Notes

- 调查：main 188bf677b744782f06c1d4b1f76cc89e20ebd904 已克隆到 K 盘；分支 build/k-drive-environment。Git/Node 在 K 盘，当前无 java/mysql/docker 命令，3306/3307 未发现监听；所需 Windows VC 运行库已存在。
- 路由事实：无用户意图缺口；使用新项目本地目录和数据库，无全局安装、数据删除或部署等不可逆变更；仅环境配置、脚本与运行说明的小范围工作，不引入应用业务接口，因此使用 oneshot。
- 路径保护：项目 .local 已加入本机 .git/info/exclude，正式 .gitignore 的规则随本任务补齐。当前所有新增工具/缓存/临时文件都在 K 盘，未在原 C 盘项目创建新文件。
- 12 月 4 日已安装并实际运行 Temurin 21.0.13.1+2、Maven3.10.1、Node22.22.2/npm10.9.7，以及官方MySQL8.4.13.1包。后续核实文件版本为8.4.13.1，SQL引擎版本报告8.4.13，服务日志明确标注更新版本8.4.13.1。官方包散列校验通过，缓存/临时目录指向K盘。
- 12 月 4 日项目MySQL在127.0.0.1:3307启动，独立dev/test库连接成功，另建立环境持久性夹具；当时尚未验证重启保留、账号跨库拒绝及独立review，以上已在恢复后完成。
- 12 月 4 日用户要求暂停保存、明天继续；当时已正常关闭本项目MySQL、保留数据，未继续实现或标done。历史接续说明见docs/environment-handoff-2026-12-04.md；该暂停已由次日指令解除。
- 2026-12-05 用户明确恢复，要求不补交暂停检查点，直接接昨天进度；沿用已有K盘文件与同一渲染流程，不重复安装或初始化。正常环境成果收尾提交不属于补交暂停检查点。
- 恢复时发现重新设置私密目录ACL使用全新安全描述符会要求SeSecurityPrivilege；改为读取并仅修改现有ACL访问规则，保留所有者/审计信息，不要求提升系统权限。
- 最终使用.NET仅修改Access部分而不是PowerShell完整Set-Acl；整个.local均收紧至当前用户/SYSTEM，原目录所有者和审计信息保留。脚本要求现有PowerShell7+，重复加载PATH去重。
- 已完成原标记重启保留、双账号跨库1044拒绝、目录/文件ACL、工具复用、Maven实际依赖解析和npm实际缓存检查；公开证据保存在docs/verification，验证入口scripts/verify-env.ps1已入仓。
- 独立审查初轮7项均已核实修补，并由同一独立评审复核关闭。中文路径使用Windows原生代码页无损配置及相对客户端配置名；MySQL --no-monitor避免二次启动解释；不改变系统代码页。隔离探针已验证，原库恢复且原标记保留。
- 新初始化改为安全随机一次性root口令、账户设置先ALTER、私密初始化日志完成后脱敏；不在TCP上开放空root。安装改为临时目录完整验证后发布，损坏ZIP与重试夹具通过。
- 环境规格完成不等于Story1.1完成；未生成Vue/Boot应用或注册业务，原21故事状态仍为backlog。本次是正常环境成果提交，不补做已取消的暂停检查点，不自动合并main。

## Review Triage Log

独立 Blind Hunter 按38.21KiB计算发现下限N=7，输出7项；主代理逐项核实，全部patch，无defer。修补后独立复核7/7关闭，未读私密内容、未替主代理启停数据库。

| 发现 | 判定与实际证据 | 处理 |
|---|---|---|
| R1 首次初始化中断可留下空root服务 | high；原initialize-insecure后才设密码，中间真实存在ACL/IO失败路径 | patch：initialize随机临时口令、先ALTER与失败清理；正式账户前空root登录实测1045，完成后日志脱敏 |
| R2 数据/配置/PID继承宽泛权限 | high；评审实际ACL读到Authenticated Users修改及Users读取 | patch：整个.local仅当前用户/SYSTEM，数据/配置/run及秘密文件实测并独立复核 |
| R3 ASCII配置破坏中文路径 | medium；隔离中文/空格目录实际启动失败，不是推测 | patch：按MySQL Windows原生ACP无损写配置，客户端相对配置文件、无监控二次启动；隔离连接和重启通过 |
| R4 相同程序不同配置被误认 | medium；仅exe路径不能区分另一实例 | patch：核对实际defaults-file；同一原mysqld.exe/另一配置的实测PID替换被拒，探针存活并正常清理 |
| R5 客户端混入系统/登录配置 | medium；defaults-extra-file按官方语义仍读取其他默认配置 | patch：defaults-file与no-login-paths；真实连接/重启回归通过，未改全局配置 |
| R6 解压中断污染正式目录 | medium；原直接解压且标记最后写，重试会拒绝半成品 | patch：暂存、验证、写标记后范围检查并发布；损坏ZIP不发布/重试与重复执行夹具通过 |
| R7 验证入口只在忽略目录 | medium；组员检出无法复现完整验证 | patch：verify-env.ps1入仓，显式-Restart正常启停，实测通过；另附机器结果及使用说明 |
