# K 盘开发环境实测记录

日期：2026-12-05，Asia/Shanghai。范围是便携工具、项目数据库与本机缓存；不是注册页面、业务实现或全项目 NFR 验收。

| 检查 | 实际结果与方法 |
|---|---|
| 昨日数据保留 | 读取原标记，启动已有数据目录后仍为 `f269140d-d752-49a9-8c8d-73d2dbd7be96`，未重新初始化 |
| 正常重启 | Stop 后 Start，原标记不变；连续两次 Stop/Start 均正确处理未运行/已运行状态 |
| 开发库连接 | 使用本机 development.ini 的 `campus_dev` 连接 `campus_event_dev` 成功 |
| 测试库连接 | 使用本机 test.ini 的 `campus_test` 连接 `campus_event_test` 成功 |
| 跨库拒绝 | 开发账号 `USE campus_event_test`、测试账号 `USE campus_event_dev` 均返回 MySQL ERROR 1044，不是语法错误导致的假拒绝 |
| 监听边界 | 服务器变量为 127.0.0.1、3307；数据与临时目录均指向 K 盘 |
| 私密权限 | 私密目录禁止继承，只保留当前用户/SYSTEM；实际 database.json 未发现其他允许读取身份 |
| 环境重复加载 | 两次 dot-source dev-env.ps1 后 PATH 不重复增长 |
| 工具复用 | 再次 `install-tools.ps1 -Tool all` 正常识别三个已有固定工具，无重复下载 |
| Maven 真实仓库位置 | `mvn -B help:evaluate -Dexpression=settings.localRepository -q -DforceStdout` 返回 `K:\campus-event-signup\.local\cache\maven-repository`，依赖解析成功 |
| npm 真实缓存 | npm cache/userconfig 均为 K 盘；查询固定 Vue 3.5.46 成功；`npm cache verify` 核对 1 项缓存内容 |
| 版本 | JDK 21.0.13.1+2-LTS、Maven3.10.1、Node22.22.2/npm10.9.7；mysqld 文件/产品版本8.4.13.1，SQL引擎版本8.4.13 |

不含凭据的机器结果见 [environment-2026-12-05.json](environment-2026-12-05.json)，可用 `scripts/verify-env.ps1 -Restart` 复现。原始命令及安装故障/中文路径隔离夹具留在 `.local/run`；密码、client ini、工具包、Maven/npm缓存和数据库数据均不提交。

独立审查后的附加测试见 [review-scenarios-2026-12-05.json](review-scenarios-2026-12-05.json) 与 [installer-scenarios-2026-12-05.json](installer-scenarios-2026-12-05.json)：

- 隔离中文/空格目录使用新数据目录，安全初始化的一次性口令在正式账户设置前有效，空 root 登录实际返回 1045；账户配置成功后初始化口令日志已脱敏，中文路径正常启停及连接通过。
- 相同 mysqld.exe 携带另一个配置文件运行时，将项目 PID 临时指向该测试实例，项目 Stop 明确拒绝，测试实例仍存活；随后正常关闭探针并恢复原数据库，原标记仍保留。
- 小型损坏 ZIP 的解压故障不会发布正式工具目录；修复夹具包后重新执行安装成功，重复执行可复用。此项为安装器文件系统故障夹具，不是假冒真实 Maven/JDK 运行结果。
- 数据/配置/运行目录与凭据目录均已检查，不再只限制 secrets 子目录；客户端 `--defaults-file` 与 `--no-login-paths` 的隔离语义按[官方说明](https://dev.mysql.com/doc/refman/8.4/en/option-file-options.html)采用。

恢复运行时修复了真实问题：PowerShell Set-Acl 尝试处理完整安全描述符会要求 SeSecurityPrivilege；现改为 .NET 仅更新 Access 部分，保留所有者/审计信息，不修改系统权限。脚本明确要求已有 PowerShell 7+；重复载入环境的 PATH 已去重。

上述检查均已实际执行；后续应用功能仍须按原 21 条故事另行实现和测试，不能因为环境可用就标记 Story 1.1 或课程软件完成。
