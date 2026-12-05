# Story 1.1 实际验证记录

2026-12-05，Asia/Shanghai。实现基线 `e2a487a779a8e8243b0f0cc8a5c5d59379c557b8`，成果提交 `0db2acef96a18a34dc7b5e0259566b506d2b93da`。最终验证、独立评审修补均通过，现已通过PR#3合并main，Story1.1完成；下文保留各历史轮次及实测证据。

## 环境及来源

实际使用K盘Temurin21.0.13.1+2、Maven3.10.1、MySQL文件8.4.13.1/引擎8.4.13、Node22.22.2/npm10.9.7、PowerShell7.6.9。应用测试仅写独立 `campus_event_test`，保留随机用户名数据，不清库。所有工具、缓存、浏览器配置、日志与数据在 `.local/`，不提交。

后端取自本轮计划下载的官方Initializr ZIP（`.local/run/story-1-1-plan/initializr.zip`）：Boot4.2.0、Java21、web/security/jdbc/mysql/flyway/validation；Wrapper从模板3.10.2显式固定到批准的Maven3.10.1，Wrapper3.3.4。

实际运行 `npm exec --yes --package=create-vue@3.24.0 -- create-vue frontend --router --vitest --bare`，随后固定Vue3.5.46、Router5.5.1、Vite8.3.8、plugin-vue6.0.8、Vitest4.1.11；模板test-utils2.5.0/jsdom30.0.1也固定，浏览器辅助仅新增精确playwright-core1.65.2，复用已安装Edge。

## 2026-12-05 10:38–10:40首轮实测（历史）

| 入口 | 结果 |
|---|---|
| `./scripts/app.ps1 -Action Build` | 10:38通过：npm ci、Vue构建、Wrapper打包BUILD SUCCESS，dist随Boot提供 |
| `./scripts/app.ps1 -Action Test` | 10:39通过：前端2文件/6项、后端2类/7项；0失败/错误/跳过，真实HTTP服务器与MySQL |
| `./scripts/app.ps1 -Action Verify -Port 8081` | 10:40通过：注册201、正常停启、相同数据库散列保留、重名409、API404；真实Edge表单检查全部通过，pageErrors为空 |
| `npm.cmd ls --all` | 退出0；直接版本精确匹配，无实际安装冲突 |
| HTTPS Cookie测试 | https profile产生Secure/HttpOnly/SameSite=Lax；未声称TLS部署 |

公开证据：[页面JSON](story-1-1/page.json)、[重启JSON](story-1-1/restart.json)、[成功截图](story-1-1/page-success.png)。私密原始日志 `.local/run/story-1-1-{build,tests,verify}.log`，JUnit报告 `backend/target/surefire-reports/` 不提交；公开证据不包含密码、散列、Cookie或CSRF。

## 正式AC映射

| AC | 证据 |
|---|---|
| 01 | 工作副本及独立中文目录源码的同源构建与Edge表单均通过；README构建、测试、启动步骤实测，详见下文 |
| 02 | 201、字符串ID、仅userId/username/nickname；用户名trim/小写、昵称trim；额外role/admin无认证，测试作用域探针返回false |
| 03 | 缺项、空白、非字符串、用户名3/32边界、昵称1/32/33码点、密码8码点/72字节及超限；非法不增行。32Emoji昵称、24中文/18Emoji的72字节密码通过，首尾空格原样编码。Vue和Edge显示字段错误并保留用户名/昵称 |
| 04 | 标准化重名409；两个真实HTTP并发分别201/409，唯一行、原昵称和编码不覆盖。无命令回执表，不代表名额并发验收 |
| 05 | 成功/字段错误/重名/数据库失败四路径响应和应用输出不含可识别测试密码/散列；同PasswordEncoder接受原密码、拒绝错误密码及裁剪版本 |
| 06 | Session CSRF真实流程；缺失、伪造、跨Session令牌403且不增行；HttpOnly/Lax，https配置Secure。未关闭CSRF或放开任意来源 |
| 07 | 正常Spring关闭/重启后密码散列相同、重名409；Edge刷新不发POST、不显示旧成功 |
| 08 | 真实SHOW TABLES仅users与Flyway元数据；公开证据已取得；独立评审及最终修补完整重验已通过，冲刺故事review待人工确认 |

数据库失败用**仅测试作用域**的UserRepository装饰，在真实用户INSERT后执行不存在表SQL，产生真实MySQL错误；事务整体回滚且用户数不变，503/RETRYABLE_FAILURE及requestId，日志只记通用信息/requestId。没有mock数据库、清库或修改迁移，该装饰与认证探针不进入交付JAR。

## 实际失败和修复

1. 首次npm ci尚无lockfile失败；生成后固定ci。一次根目录prefix调用错误查找根package.json，脚本改为明确进入frontend使用npm.cmd。
2. npm10.9.7固定Vitest图optional-peer解析器报 `Cannot read properties of null (reading 'edgesOut')`。只在项目 `frontend/.npmrc`设置legacy-peer-deps=true，不改全局、不升级既定种子；随后ci/build/6项测试/npm ls --all均通过。
3. 实际读取安装包peer：plugin-vue接受Vue ^3.2.25及Vite8；Vitest4.1.11接受Vite ^6/7/8，浏览器/coverage/UI等peer均optional；Router接受Vue ^3.5.34，其Pinia/colada/compiler/Vite为optional；test-utils接受Vue/compiler-dom3.x。已安装Vue/compiler3.5.46、Vite8.3.8符合必需范围，未引入Pinia/TypeScript。
4. 测试编译初始LocalServerPort包名错误，读取官方Boot JAR后修正为 `org.springframework.boot.test.web.server.LocalServerPort`。
5. 首轮后端6/7通过，页面因未打包dist未返回200；POM增加frontend/dist→static、Build/Test先构建Vue，重跑7/7通过。
6. Maven可选第三方feed前缀元数据401警告不阻断Central构建，未配置额外凭据；官方测试依赖Mockito自动代理有JDK警告，未用mock替代真实数据库。

## 未完成与限制

独立代码评审与修补后完整验证已完成，现已合并main并关闭Story1.1。仅本机Windows/Edge验证，未声称组员机器、生产部署或真实TLS站点通过。Story1.2和活动/报名、NFR名额并发、实验A、真实使用者与Sprint复盘均未开展。

## 独立候选源码复现及主代理审计

10:50完成：从暂存树 `61ecc65e67945c43d64c82747adceb53bac3b6e7` 用git archive导出至K盘中文目录，不含node_modules、target、dist。预备环境复用已校验工具和独立测试库，私密凭据单独供应；这是干净候选源码复现，没有声称在另一台电脑全新安装。实际Build、Test（前端6/后端7）、Verify -Port 8082全部通过，浏览器注册及正常停启后重名409、密码编码保留；随后正常停止8082。

结果见[源码复现](story-1-1/clean-source.json)、[浏览器](story-1-1/clean-page.json)、[重启](story-1-1/clean-restart.json)。主代理核对正式8组AC与矩阵的5行均有已运行通过的测试；额外实测Restart省略测试库开关仍保留测试库。读取密码编码改为私密工作目录下的相对配置名，中文路径复现已通过。官方Wrapper脚本与Initializr包一致，lockfile的194个registry包均有SHA512完整性值。后续提交前须再次核对应用源码与该树一致；若评审修改源码，需重新验证受影响结果。

## 2026-12-05 11:01起评审修补的定向验证

只运行覆盖已修改文件的测试，未重跑完整Build/Test/Verify：

- 前端 `npm.cmd run test:unit -- src/api/auth.spec.js src/__tests__/App.spec.js`：11项通过，包含两阶段10秒有界等待/取消、响应体悬挂、明确未提交与结果未知、首错焦点及required/按钮恢复。
- 后端 `mvnw.cmd -B -ntp -Dtest=RegistrationIntegrationTests test`：8项通过，包含BCrypt位于事务外、用户创建在READ_COMMITTED事务中、原真实SQL失败回滚、405 Allow、原始非法/非对象JSON、孤立代理字符、非法内容类型400/字段错误且不增行、无碰撞三位边界及并发闩锁finally释放。
- `scripts/test-app-safety.ps1 -Port 8081`：通过。仅使用已有真实测试库进程，暂时改变可恢复的本机状态标记，证明Start库类型不匹配和Verify开发实例保护在注册/停机前拒绝；每次用户数不变、原进程存活，finally恢复原文件。没有启动或写入真实开发库；该回归已接入Verify的注册之前。
- Build及Test均先Maven clean，防止已删除静态资源、应用类或测试类留在生成目录。`scripts/test-build-output.ps1 -BackendOnly`定向通过（11:03）：在生成目录放入旧静态资产/应用类/测试类标记，Maven clean/package后生成文件消失，JAR中没有对应条目；未触发完整前端构建。

公开安全结果见 [误用拒绝回归](story-1-1/safety.json)。本轮源码已不同于10:50的首轮候选树，主代理需对最终源码完整重验后关闭评审，不能沿用旧树结果直接标done。
## 最终修补后完整复验与评审关闭

11:07完成：以新候选树 `6df0cedeefa89ee5816a4c683181cabb03f04a9f` 再次导出独立中文目录，不带node_modules/target/dist。复用已校验工具、准备好的依赖缓存及独立测试库，私密配置单独供应；实际Build、Test、Verify、保持库类型的Restart全部通过，最后正常停止测试应用。前端11项，真实HTTP/MySQL后端9项，零失败/错误/跳过；精确用例见[测试摘要](story-1-1/tests.json)。Test采用clean package，保证测试后仍可直接Verify。

最终证据：[源码及三个代码子树指纹](story-1-1/final-source.json)、[浏览器](story-1-1/final-page.json)、[正常重启](story-1-1/final-restart.json)、[误用拒绝](story-1-1/final-safety.json)。提交前核对backend/frontend/scripts子树不变，文档收尾不冒充源码重测。此前10:40/10:50和定向记录为历史轮次，最终以本段为准。

三项独立评审共15条发现已逐条判定于实施卡，14条接受并完成修补或原任务文档同步；同根发现合组处理但不删原行。异常大请求总量限制为low且需增加过滤复杂度，按规则reject；涉及修改实施卡的建议reject，状态仅按流程更新。无defer，正式8组AC及矩阵5行均有实际证据。实施卡done，冲刺故事review等待人工确认及合并，main尚未更新。

## 合并与关闭

用户在上一轮建议“审阅合并，再实现登录与安全退出”后指示“继续进行下一步”。本轮核对代码及验证指纹未变、远程无额外变更后，通过[PR #3](https://github.com/RayAlways/campus-event-signup/pull/3)合并，合并提交 `6ee82529158fdcdc187d78e8d297de312bf109fd`。仅更新过程状态，不把文档关闭计作重新测试；正文各轮次中待合并的描述保留其历史时点。Story1.1由review转done，其余20条故事保持backlog。
