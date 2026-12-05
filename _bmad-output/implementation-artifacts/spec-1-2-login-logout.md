---
title: 登录并安全退出
type: feature
created: 2026-12-05
status: done
completedOn: 2026-12-05
approvedOn: 2026-12-05
baseline_commit: 34ebe2baa34894932753a9cc2d742c4ed8349ed9
route: dispatch
story_key: 1-2-登录并安全退出登录
review_loop_iteration: 0
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

交付网页登录、身份恢复和安全退出；沿用epics.md的AC-1.2-01至08。

## Boundaries & Constraints

**Always:** 固定依赖、K盘、真实MySQL、BCrypt、Session/CSRF、统一JSON/no-store。身份取会话，响应日志无秘密，注册回归通过。

**Never:** 注册自动登录、记住我、localStorage认证、GET退出、活动功能、额外权限、清库/改V1；无新业务表。

## I/O & Edge-Case Matrix

| 场景 | 输入/状态 | 结果 | 失败 |
|---|---|---|---|
| 登录 | 表单username/password、正确原密码、有效CSRF | 200 User，轮换Session，后续me仍识别本人 | JSON |
| 凭据 | 不存在用户名或错误密码 | 同一401 INVALID_CREDENTIALS，不建立认证 | 不区分命中字段 |
| 格式 | 用户名沿用trim/小写规则；密码缺失、全白或UTF-8超72字节 | 400字段错误，密码不裁剪 | 普通非空短错误密码为401，不套注册8码点下限 |
| CSRF | 登录/退出缺失、伪造或新会话配旧令牌 | 403且不执行；成功后重新取令牌可继续 | 保留保护 |
| 退出 | 已登录且有效CSRF | 200 authenticated:false，旧Cookie的me为401、受保护写不执行 | 有效匿名CSRF另证身份拒绝401 |
| 恢复 | 刷新、过期或正常重启 | me为200本人或401并清理显示；原账号可重新登录 | 无HTML/302，无缓存授权 |

</frozen-after-approval>

## Code Map

- `_bmad-output/planning-artifacts/epics.md`：1.2完整8组AC；`docs/api-contract.md`：精确端点和响应。
- `backend/src/main/java/io/github/rayalways/campuseventsignup/`为下列Java任务的根目录：复用identity.User、web.Responses/ApiFailure。
- `SecurityConfiguration.noLoginYet`及登录/退出当前关闭；`UserRepository`仅create，注册失败夹具用lambda装饰，新增查询须兼容它。
- `frontend/src/api/auth.js`已有10秒有界请求，SubmissionError为注册专用；`PageController`仅回退根页及register。
- `scripts/app.ps1`：clean构建、独立库及正常启停；保留误用/旧产物回归。

## Tasks & Acceptance

**Execution:**
- [x] Java根`identity/AccountLookup.java`、`infrastructure/JdbcUserRepository.java`：新增认证读取，复用输入边界及注册夹具。
- [x] Java根`web/SecurityConfiguration.java`、`web/AuthController.java`：接通login/me/logout、跨请求认证保存、Session轮换及CSRF更新；精确保护me和测试写路径，保留未知API404及匿名认证探针。
- [x] `backend/src/main/resources/application.yml`：明确可配置的30分钟闲置超时；测试使用可控短时长。
- [x] `frontend/src/{api/auth.js,composables/useSession.js,views/LoginView.vue,views/RegisterView.vue,App.vue,router/index.js}`、Java根`web/PageController.java`：登录/退出入口、me恢复、401清理、错误与超时反馈；较旧身份响应不能覆盖后续退出。
- [x] `backend/src/test/java/io/github/rayalways/campuseventsignup/SessionIntegrationTests.java`、`frontend/src/`内测试：真实注册登录会话链覆盖矩阵；测试专属受保护写处理器、旧Cookie/令牌、过期/重启、日志与数据不变，无模拟认证替代。
- [x] `scripts/verify-session.mjs`、`scripts/app.ps1`：纳入浏览器登录/刷新/退出及正常重启再登录验证，保留原注册/安全脚本检查，确认测试处理器不入交付JAR。
- [x] `README.md`、`docs/verification/story-1-2.md`、`docs/api-contract.md`及冲刺/上下文：已保存实测和失败记录；评审及提交推送按后续流程执行，不自动合并。

**Acceptance Criteria:**
- Given干净K盘源码及真实MySQL，When构建并操作页面，Then8组原AC及注册回归通过。
- Given保存了旧凭据，When退出、短时过期或正常重启后重放，Then身份拒绝、受保护处理器不执行，原账号/编码不变且可重新登录。
- Given完成验证，When检查JAR与证据，Then无测试处理器/秘密或新业务表，独立评审通过。

## Implementation Notes

2026-12-05：工作副本实现login/me/logout、Session轮换与显式上下文保存、框架退出清理、30m可配置超时；认证查询与创建接口分离，保留注册lambda夹具。页面通过me恢复身份，以操作版本阻止较旧身份及退出回查覆盖后续操作。登录只读表单body，密码不裁剪、无注册8码点下限。新增真实MySQL/HTTP会话矩阵、前端竞态/超时测试、Edge及正常重启/JAR检查；依赖与V1未改。

## Spec Change Log

## Review Triage Log

三层独立评审全部返回后逐条核实；原发现各占一行，同根仅在执行时合组。13项接受修补，E2反证后reject，无defer。

| ID | 判定、证据与处理 |
|---|---|
| B1 | medium；登录结果未知时只抛本地错误，App的身份确认入口依赖未设置的全局failure；patch，暴露可用的服务器身份确认并区分未知状态。 |
| B2 | medium；logout先清user，界面立即显示未登录且隐藏pending按钮，服务器结果尚未确认；patch，明确处理中/未确认状态，不把未知结果当退出成功。 |
| B3 | low；restore清failure但未清旧notice，已登录成功通知可与后续网络失败同时出现；patch，开始确认身份时清理过时通知。 |
| B4 | low；新页面遇401时hadIdentity=false，notice为空，注册路由等没有重新登录提示；patch，为初始/刷新401显示通用登录提示，不臆测是否曾登录。 |
| B5 | medium；已认证仍可注册另一账号，成功文案却恒称未登录，与保留的服务器会话矛盾；patch，说明新账号未自动登录且当前已有会话保持，不新增禁止注册的业务规则。 |
| B6 | medium；所有会话到期测试由2秒监听器覆盖，删除生产环境映射仍过测；与V2同根，patch，普通Session验证默认值及非默认CAMPUS_SESSION_TIMEOUT实际绑定。 |
| B7 | medium；响应保密断言只找JSESSIONID=完整Cookie串，单独泄露值可漏检；patch，提取原始标识值检查响应及日志。 |
| B8 | medium；浏览器隐藏值数组收手动获取token，UI另取令牌后提交，可能漏掉真实请求中的值；patch，捕获实际请求头材料并等待收集完成后检查，不输出值。 |
| B9 | medium；新HTTP测试仅connectTimeout，连接成功后无响应可无限等待；patch，给实际请求设置完整超时。 |
| B10 | low；README/验证正文仍称干净复现待完成，后文已有通过证据；patch，直接同步当前文档状态，保留首轮历史，不声称后续修补已复验。 |
| E1 | medium；与B1同一未知登录结果后的入口缺失；patch合并处理，原行保留。 |
| E2 | false；主代理实际Edge探针已取消自动化的禁用bfcache开关，主文档no-store且观测到me的no-store响应；后退并未缓存恢复、无旧身份、服务器me401。Chromium官方规则说明此组合使页面不能从bfcache恢复；当前路径反证，reject，不把评审代理未成功启动的浏览器称作复现。 |
| V1 | medium；预核实验证缺口：失败登录发送wrong，检查却只含成功密码，泄露失败密码仍可过测；patch，独有失败密码须不出现在失败响应和日志。 |
| V2 | medium；预核实验证缺口：生产timeout映射被测试监听器绕过；patch合并B6，测试普通Session有效默认/覆盖时长。 |

## Design Notes

无意图缺口、迁移或部署；新增跨层认证，采用dispatch。30m为已核实Boot默认值。自定义认证须保存上下文并执行会话策略，退出调用框架清理链。

## Verification

以下保留首轮工作副本记录；评审修补后的最终完整验证已通过，详见末尾关闭记录：
- `./scripts/app.ps1 -Action Build`：由test-build-output.ps1调用，干净构建、同源交付及旧资源/类清理通过。
- `./scripts/app.ps1 -Action Test`：2026-12-05 15:51，前端27项/后端16项真实MySQL会话链、矩阵及注册回归通过。
- `./scripts/app.ps1 -Action Verify -Port 8081`：Edge、正常重启再登录、安全拒绝及JAR检查通过；脱敏证据见docs/verification/story-1-2.md，初轮独立干净源码复现通过，此处为修补前历史结果，最终完整验证见末尾关闭记录。

独立源码复现：主代理从暂存树8eb17e1d8893b361cec466f2ddf1289eebaf2693导出K盘中文空格目录，预备固定工具、依赖缓存与独立测试库，无node_modules/target/dist起步，Build/Test/Verify通过，前端27项/后端16项、真实Edge/重启/误用拒绝全部通过，测试实例8082已正常停止。已逐行审计矩阵6行均有实际运行通过的测试。该树随后进入独立评审；在这一历史时点尚未完成修补与最终复验，未标done。最终状态见下方关闭记录。

2026-12-05 最终关闭：13条接受的评审发现均已修补并复验，E2通过实际缓存头/浏览器探针及官方规则反证后reject，无defer。新中文空格目录从干净源码完成Build/Test/Verify，前端37项、真实HTTP/MySQL后端18项均通过，含默认1800秒/覆盖420秒生产会话配置、错误密码/原始会话标识/实际请求材料保密检查。真实Edge、正常重启、旧凭据拒绝、注册及误用拒绝回归通过，测试夹具不入JAR。矩阵6行及正式8组AC均有实际证据。实施卡done，按流程冲刺故事保持review待人工确认及合并；不自动合并main。
