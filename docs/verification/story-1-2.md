---
title: Story1.2 登录与安全退出验证
created: 2026-12-05
status: merged
mergedOn: 2026-12-06
mergeCommit: 48a8ec07c30f5016d8f0f369a1ceae19d0f57066
branch: feature/1-2-login-logout
baseline: 34ebe2baa34894932753a9cc2d742c4ed8349ed9
---

# Story1.2 验证记录

2026-12-06更新：本阶段已通过[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)合并main。下文保留12月5日验证时点的分支、进度及测试记录；其中“待合并”描述已由本次合并完成，不代表新的测试或冲刺评审。

本记录对应批准的[实施卡](../../_bmad-output/implementation-artifacts/spec-1-2-login-logout.md)及AC-1.2-01至08。实现使用现有users表、真实MySQL8.4.13、Session/CSRF与BCrypt；未改V1、依赖或引入新业务表。工作副本位于K:/campus-event-signup，分支feature/1-2-login-logout。首轮独立干净源码Build/Test/Verify已通过并保存下方证据；独立评审修补及最终独立源码完整验证均通过；实施卡done，冲刺故事review待审阅合并，尚未合并main。

## 实现与边界

认证查询使用独立AccountLookup，保留创建专用UserRepository的函数接口及注册失败回滚夹具。登录字段沿用注册的Unicode空白trim、用户名小写及格式、有效Unicode与72字节密码边界；登录不采用注册8码点下限、不裁剪密码。表单只取请求体，查询串凭据不登录。

成功登录调用框架ChangeSessionId/CsrfAuthenticationStrategy，并将只含User DTO、无密码/角色的认证上下文显式保存至服务端Session。退出调用框架CSRF、认证上下文、Session及Cookie清理链。保护精确路径，未知API仍为JSON404，Story1.1匿名认证探针保留。生产闲置超时为可配置30m；2秒过期仅通过测试源码中的会话监听器设置。

页面提供登录/注册入口及安全退出；初始化/刷新通过me恢复身份，401清理显示。请求各限10秒，不持久保存认证标记。每个身份操作用递增版本隔离旧响应，包含退出失败后身份回查的成功及失败分支；登录/退出成功后重新取CSRF，取令牌失败也不会撤销已确认的操作结果。

## 首轮历史验证

首轮工作副本完整app.ps1 -Action Test于2026-12-05 15:51通过：前端4文件27项、后端16项（SessionIntegrationTests7、RegistrationIntegrationTests8、HttpsCookieIntegrationTests1），使用独立campus_event_test，随机成功账号保留。scripts/test-build-output.ps1调用完整Build（npm ci、Vue构建、Maven clean/package）于15:50通过，并证明预置的旧资源、旧类和旧测试类均被清理且未进入JAR。Verify -Port 8081于此前完整通过；8081已在最终Build前正常停止。见[测试摘要](story-1-2/tests.json)。

| AC | 实测及结果 |
|---|---|
| 01 | 真实注册不自动登录；原密码+标准化用户名登录200，轮换匿名Session；后续me读取同一字符串ID/用户名/昵称，userId与role请求参数不能替换本人；认证后新CSRF受保护测试写执行一次 |
| 02 | 不存在用户名和错误密码统一401 INVALID_CREDENTIALS及相同提示；短错误密码x为401；缺项、全白、非法用户名、UTF-8超72字节为字段400；72字节原密码可登录；查询串凭据不被当表单 |
| 03 | 真实Edge刷新触发me并恢复同一身份；匿名/退出/过期旧Cookie均401；认证响应no-store，DTO恰为3字段 |
| 04 | 登录/退出缺失及伪造CSRF403；匿名其他会话和登录前旧令牌403；登录/退出后新取令牌可继续；已登录GET退出405且me仍200 |
| 05 | 退出200 authenticated:false；保存的旧Cookie重放me401、旧Cookie+CSRF写403；另以有效匿名CSRF写401，测试处理器计数不变 |
| 06 | 真实2秒闲置失效后me401、旧写403，账号行不变且原凭据重新登录200；正常应用关闭/重启后旧me401、旧写403、有效匿名CSRF写401、原DTO/hash不变、重新登录200 |
| 07 | 正确/失败/CSRF/退出响应与CapturedOutput均无密码、编码、Cookie值或CSRF；原账号字段/hash不变；仅users与Flyway元数据；HttpOnly/Lax保持，HTTPS profile回归Secure通过 |
| 08 | app.ps1 Verify -Port 8081真实Edge及重启链通过，原注册浏览器与误用拒绝脚本保留并通过；JAR检查无测试处理器/夹具，前端入口存在；认证+有效CSRF请求交付测试路径404 |

前端新增测试包含旧me晚于退出、退出失败回查晚于新登录（成功/401两分支）、CSRF更新失败保持已确认结果、登录原密码/禁止重复提交/首非法字段聚焦/超时反馈、表单编码与HTTP401传播。前端假响应仅验证页面状态机，认证与持久化证据来自真实HTTP/MySQL/Edge链。

## 脱敏证据

- [浏览器实测](story-1-2/browser.json)、[登录页截图](story-1-2/logged-in.png)：真实Edge，无Cookie或令牌值。
- [正常重启](story-1-2/restart.json)：旧会话拒绝、原账号与密码编码不变、原凭据重新登录。
- [交付JAR](story-1-2/delivery-jar.json)：测试夹具不交付，前端同源打包。
- [原误用拒绝回归](story-1-2/safety-regression.json)：数据库误选拒绝、测试用户数不变、状态恢复。

运行日志、浏览器profile、真实Cookie/CSRF和数据库凭据仅在K盘.local，未复制或提交。提交证据不包含密码编码，也不包含测试密码或个人账号资料。

## 实际失败与修复

首次Build的Vue编译通过，Maven clean因原有开发应用8080正在使用旧JAR而失败。核对私密状态文件、JDK路径、JAR与关闭信号路径后，通过app.ps1 Stop正常关闭本项目进程（未强杀或清库），随后Test clean/package通过。8081测试应用也在clean构建前正常停止。

固定BOM解析时已有Flyway GitHub/Red Gate仓库元数据401告警；本次所需依赖均成功解析，构建和真实测试通过，没有改依赖版本或将告警伪报为测试失败。Spring测试工具的Mockito/动态agent告警不代表使用模拟认证；新增会话链从真实注册与表单登录建立身份。

## 运行边界

评审修补及最终完整验证已完成，当前待审阅合并。正常重启失去内存会话是当前方案的预期；本故事不包含未来活动资源权限、记住我或多端会话控制。原开发应用8080已为clean构建正常停止，后续如需展示，应在最终构建后按README重新Start。

## 主代理独立源码复现

从暂存树 `8eb17e1d8893b361cec466f2ddf1289eebaf2693` 导出到K盘中文空格目录，无node_modules/target/dist起步。工具、依赖缓存及独立测试库为已准备环境，私密配置单独供应；没有声称另一台电脑全新安装。Build、Test（前端27/后端16）、Verify -Port 8082全部通过，随后正常停止8082。证据：[源码指纹](story-1-2/clean-source.json)、[测试用例](story-1-2/clean-tests.json)、[浏览器](story-1-2/clean-browser.json)、[重启](story-1-2/clean-restart.json)、[JAR](story-1-2/clean-delivery-jar.json)。主代理已核对正式8组AC与矩阵6行的实际覆盖；该树随后进入独立评审；以上结果仅证明初轮候选树，修补后完整重验已完成，见末节。

## 缓存评审意见的核实

[实际Edge探针](story-1-2/cache-probe.json)已取消自动化的禁用bfcache开关：主文档为no-store，浏览器确实收到me的no-store响应；外部同会话退出后返回，未从bfcache恢复，无旧身份，服务器me为401。[Chromium官方规则](https://developer.chrome.com/docs/web-platform/bfcache-ccns)说明，no-store页面内的fetch/XHR再返回no-store会使其不能从bfcache恢复。该发现对当前路径判false，不把未复现情况记为实际缺陷；若未来改变缓存策略，需要重新核对。

## 评审修补与定向检查（最终复验前的历史记录）

此阶段先完成修补和定向检查；其后的最终完整验证及关闭结果见末节。身份状态现在区分已确认登录、已确认匿名和尚未确认，登录结果未知时始终有服务器身份确认入口；退出等待服务器响应时显示处理中，成功响应后立即显示已确认结果，后续CSRF获取失败不撤销该结果。恢复身份前清除过时成功提示，匿名和过期401统一提示“请登录后继续”，不推测此前是否登录。已登录用户注册新账号时提示原会话保留、新账号未自动登录；注册浏览器断言改用专属成功区域。

新增无短时监听器的正常会话集成测试，实际读取默认1800秒与CAMPUS_SESSION_TIMEOUT=7m的420秒有效间隔，测试探针/夹具纳入JAR排除规则。会话HTTP请求均设10秒响应超时；秘密断言同时检查原始会话ID值与仅用于失败登录的独立密码。浏览器日志扫描新增实际UI请求头/请求体材料收集，并在扫描前等待全部异步收集完成，不输出或落盘秘密。

[本轮定向结果](story-1-2/review-fix-tests.json)：前端首次4文件25项通过，补充已确认结果在CSRF等待期间的显示检查后，仅重跑相关2文件16项通过；后端仅SessionIntegrationTests及两组正常超时配置测试9项通过。两份浏览器脚本语法、实际材料收集器的延迟头读取/扫描前等待检查、PowerShell语法与新增夹具排除规则检查通过。此定向检查阶段未运行完整Build/Test/Verify，也未用初轮证据代表修补后的结果；随后完成的真实Edge及完整重验见末节。

## 最终修补后完整复验与关闭

最终候选树 `5727f2351a37911e408c7468cdb1a4a900abaeb7` 再次导出到K盘中文空格目录，无node_modules/target/dist起步；复用准备好的固定工具、依赖缓存和独立测试库，私密配置单独供应。实际Build、Test、Verify -Port 8082全部通过，随后正常停止8082。前端37项、真实HTTP/MySQL后端18项均零失败/错误/跳过；包括普通Session默认1800秒及配置7m生效420秒、响应原始Session标识与独立失败密码保护、实际浏览器请求材料收集检查。

最终证据：[源码及代码子树指纹](story-1-2/final-source.json)、[测试用例](story-1-2/final-tests.json)、[浏览器](story-1-2/final-browser.json)、[正常重启](story-1-2/final-restart.json)、[交付JAR](story-1-2/final-delivery-jar.json)、[误用拒绝](story-1-2/final-safety.json)。此前工作副本、首轮独立源码和定向测试为历史轮次，以本段为最终完整结果；提交前核对backend/frontend/scripts子树一致，不把后续文档修改称为源码重测。

三项独立评审共14条意见逐条记录在实施卡：13条接受、修补并复验；同根意见合组处理但保留原行。E2由实际缓存头/Edge探针和官方缓存规则反证后reject，无defer。矩阵6行及正式8组AC均有实际证据。实施卡done，冲刺故事review待人工确认及合并；其余19条故事、全项目NFR、实验A及真实使用者验证尚未完成。
