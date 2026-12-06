# 组员与 Codex 开发交接报告

更新日期：2026-12-06（Asia/Shanghai）。本报告是当前接手入口，配套[启动提示词](codex-startup-prompt.md)可直接复制给组员的 Codex。原11月27日规划交接已保留为[历史报告](handoff-2026-11-27.md)。

## 1. 现在做到哪里，接下来从哪里开始

仓库：[RayAlways/campus-event-signup](https://github.com/RayAlways/campus-event-signup)，公开仓库，使用最新 `main`。

交接前已核对的main是 `211084842c8e8feb701144625b786d7b4051999f`，本报告随后以文档提交加入main；接手应拉取最新main，不能为匹配旧哈希而回退。最近业务合并是[PR #7](https://github.com/RayAlways/campus-event-signup/pull/7)，merge commit `120af69fafafb0ad8871c6cd0a07c88358cd5ec3`，业务来源head为 `897314a5eb5732923d080dc750e7782420519f07`。

| 项目 | 当前事实 |
|---|---|
| 全部规划 | 3个Epic、21条已批准故事、164组AC；PRD、架构/ADR、共同规则和API契约已有 |
| 已完成实现 | Epic1五条＋Epic2九条，共 **14条done**，全部已合main |
| 尚未开发 | Epic3的3.1–3.7，共 **7条backlog** |
| 进行中代码 | 本次没有留下半成品功能、待合并PR或待解决冲突；3.1尚未编码 |
| 下一项 | **Story3.1：修改已发布活动普通信息并通知原名单** |
| 协作方式 | 两人顺序接力；此前由负责人和Codex推进，组员贡献按接手后实际工作记录 |
| 截止 | 2026-12-09，具体截止时刻未知 |
| 产品范围 | Vue电脑端网页，不要求手机适配；Java后端、真实MySQL，同源交付 |

PR #7合并后的Git树与已验证业务版本完全相同；后续状态/交接文档不改变业务源码。保留原功能分支和全部阶段提交。[合并核对](verification/pr-7-merge.md)给出完整指纹。

## 2. 已经完成了什么

### 2.1 可实际使用的14条故事

| 故事 | 已完成能力 |
|---|---|
| 1.1 | 网页注册、字段校验、密码编码与账号持久化；注册成功后单独登录 |
| 1.2 | 登录、服务端身份恢复、安全退出、Session/CSRF保护 |
| 1.3 | 本人私有活动草稿；不完整保存、修改、版本及结果未知恢复 |
| 1.4 | 完善并发布活动，选择两种报名模式与两种退出策略 |
| 1.5 | 公开活动列表/详情，服务端阶段及真实名额 |
| 2.1 | 先到先得直接报名、本人状态、最后名额竞争保护 |
| 2.2 | 审核模式提交PENDING；待审不占位，满额仍可申请 |
| 2.3 | 发起者查看本活动申请与成功名单，列表/人数同快照 |
| 2.4 | 发起者通过/拒绝参加申请；拒绝理由选填、仅授权者可见 |
| 2.5 | 本人撤回未入名单的参加申请，截止后开始前仍可撤回 |
| 2.6 | 成功参加者按FREE策略直接退出，实际退出才释放名额 |
| 2.7 | 受限退出时提交必填理由、撤回未处理请求、本人/owner私人查看 |
| 2.8 | 发起者通过/拒绝退出；拒绝保留资格，可提交新的退出请求 |
| 2.9 | “我的报名”、完整逐次历史与退出关联、允许终态后的新一轮报名 |

四条固定设置路径均已打通：先到先得/参加审核 × 自由退出/需审核退出。当前资格由服务端指针决定，历史不冒充资格。退出待审、退出请求被拒/撤回仍占原名额；重报是新attempt，不恢复旧ID或旧排序。

### 2.2 BMAD、敏捷与课程材料

- [产品简报](../_bmad-output/planning-artifacts/product-brief.md)、[PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md)：23条FR、4条NFR，真实使用者假设仍待验证。
- [架构Spine](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/ARCHITECTURE-SPINE.md)、[8条ADR](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md)、[17条共同规则](../project-context.md)、[API契约](api-contract.md)。
- [正式故事](../_bmad-output/planning-artifacts/epics.md)及批准快照、[决策日志](../decision-log.md)：已有62条真实决定，人工实质修改有索引。新决定按实际补记，不编造。
- [冲刺计划](sprint-plan.md)、[Sprint1评审](sprint-1-review.md)、[Sprint2增量评审](sprint-2-review.md)、[复盘](../retrospective.md)、[实施状态](../_bmad-output/implementation-artifacts/sprint-status.yaml)。
- 每阶段实施卡、真实失败/修复/测试/截图保存在 `_bmad-output/implementation-artifacts/` 和 `docs/verification/`。
- [实验A对照](experiments/a/comparison.md)已执行，输入、源码快照、首评和返工证据已归档；完整原始聊天仍待补。

老师明确考察BMAD和敏捷过程，所有产物放同一GitHub项目，截止前交链接；不再下发临时变更，实验B可不做，课上不需汇报演示。录屏是否仍要求、原3–4人组队与实际2人的差异尚待核实。原PPTX未随仓库提供，已有[课件摘录](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/source-extract.md)，需要原页时向负责人取课程材料。

### 2.3 最近实际验证口径

| 验证 | 实际结果与入口 |
|---|---|
| 前端完整测试 | 16文件、**172项通过** |
| 后端完整测试 | 16类、真实HTTP/MySQL、**148项通过**，0失败/错误/跳过 |
| 后端补充 | 此后新增1项页面直接访问/刷新与API边界专项，单独运行通过；没有声称149项又全量跑了一轮 |
| 构建 | Vue构建、Boot打包通过；最终JAR内前端与最终dist逐字节相同，无测试夹具 |
| 浏览器 | 安装的Microsoft Edge；六种真实终态来源→重报→完整历史、旧页0次额外POST、响应丢失及原键恢复、理由纯文本、自然截止均通过 |
| 持久化 | 正常停止/重启应用和MySQL，旧Session401，重新登录后当前指针、历史、理由、版本和新旧回执保留 |
| 评审 | D-060每阶段一次集中静态评审；2.8父刷新/切标签丢未知键、2.9未知重报遇CSRF403丢原键已修补并复核 |

详见[2.9验证报告](verification/story-2-9.md)、[Epic2覆盖核对](epic-2-implementation-check.md)及其链接的原始运行。当前源码全量用例数可包含新增路由测试，组员实跑可能得到149项后端；应记录本人实际结果，不回填成前任已经运行149项全量。

已有末席、锁等待、冲突和回滚证据是明确的小样本，**完整NFR尚未收尾**。合并和本次文档交接没有重复运行业务测试。当前2.7–2.9尚无人的实际试用反馈；此前负责人对Sprint1、2.5/2.6的反馈已保存，不扩大成全部功能验收。

## 3. 拉取与环境恢复

### 3.1 组员先检查仓库和权限

首次克隆，在PowerShell7中执行：

~~~powershell
git clone https://github.com/RayAlways/campus-event-signup.git K:/campus-event-signup
Set-Location K:/campus-event-signup
git status --short --branch
git log -5 --oneline
~~~

已有检出先检查本地修改，再fetch并以正常快进同步main；保留已有分支和组员修改。公开可克隆，推送需组员自己的GitHub账号具有collaborator权限并完成认证。提交使用本人Git身份。

Codex应打开 **实际仓库根目录** 并拥有写入权限。仅在终端cd到K盘不能证明该聊天已获得K盘写权限。本次开发曾因聊天仍绑定C盘工作区而只拿到K盘读取，恢复相应权限后才继续。

当前脚本 `dev-env.ps1` **会拒绝非K盘项目根目录**。建议保持 `K:/campus-event-signup`；若组员机器没有K盘，先确认替代磁盘及脚本约束的调整，再执行安装。项目/工具/数据库/缓存/临时文件均按用户要求留在K盘，不改成C盘默认目录。

### 3.2 本机依赖与首次运行

本机已验证：Windows x64、PowerShell7.6.9、Node22.22.2/npm10.9.7、Temurin21.0.13.1+2、Maven3.10.1、MySQL8.4.13.1（引擎8.4.13）。Vue3.5.46、Router5.5.1、Vite8.3.8、Spring Boot4.2.0及前端lockfile已固定。

`install-tools.ps1 -Tool all`只供应JDK/Maven/MySQL，不安装Node、Git、PowerShell、uv或Edge。先核对这些命令/浏览器在本人机器可用；BMAD解析器需要uv及满足要求的Python，见[BMAD记录](bmad-setup.md)。工具来源与校验值见[tools-lock.json](../scripts/tools-lock.json)，不另行升级框架。

~~~powershell
Set-Location K:/campus-event-signup
. ./scripts/dev-env.ps1
./scripts/install-tools.ps1 -Tool all
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start

# 构建会改写JAR，先正常停止本项目应用，避免Windows文件占用。
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Test
./scripts/app.ps1 -Action Start -Port 8080
~~~

`Test`已含前端构建与后端打包，成功后不必紧接着重复Build。仅需要构建时用 `-Action Build`。首次拉取没有 `.local`、工具、凭据、数据库、node_modules、dist或JAR；数据库首次Start生成本机凭据，应用通过Flyway建业务表。没有预置演示账号，需自行注册。

访问：[活动广场](http://127.0.0.1:8080/activities)、[草稿](http://127.0.0.1:8080/drafts)、[我的报名](http://127.0.0.1:8080/my/participations)。8080为开发库；MySQL端口3307，开发库 `campus_event_dev`、测试库 `campus_event_test` 分离。

浏览器/正常重启复现用独立测试应用，当前最新脚本可自行生成合成账号与活动：

~~~powershell
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Start -Port 8081 -TestDatabase
$env:CAMPUS_VERIFY_PORT = '8081'
node scripts/verify-participation-history.mjs
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Start -Port 8080
~~~

该脚本会正常重启本项目MySQL，运行时先停止开发应用。Edge默认路径为 `C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe`，不同安装位置设置 `CAMPUS_BROWSER_PATH`。不要为复现一次结果把全部历史浏览器脚本逐一重复跑。

每个新终端先加载dev-env。私密文件在 `.local/secrets/`，运行记录在 `.local/run/`，全部被忽略；组员应初始化自己的环境，不能依赖前任未提交的密码、数据库或浏览器会话。停机用app/mysql脚本正常Stop，保留数据并核对进程归属。当前前任机器交接时预览8080运行、测试8081已停；这不是组员机器的运行状态。

## 4. Codex应优先读哪些文件

按顺序读取，先恢复当前实现，再按故事扩展上下文：

1. 本报告、[启动提示词](codex-startup-prompt.md)、[AGENTS](../AGENTS.md)、[project-context](../project-context.md)。
2. [sprint-status](../_bmad-output/implementation-artifacts/sprint-status.yaml)、[API契约](api-contract.md)。
3. [epics](../_bmad-output/planning-artifacts/epics.md)中的Story3.1完整六组AC，及[PRD](../_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md)相关FR/NFR。
4. 架构[Spine](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/ARCHITECTURE-SPINE.md)/[ADR](../_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md)，尤其活动根锁、变更/通知原子性、回执和持久化。
5. 只读当前故事相关服务/组件和[2.9验证](verification/story-2-9.md)，使用仓库[build技能](../.agents/skills/bmad-build/SKILL.md)入口。

历史 `epics.md` 批准段落、旧实施报告或旧提示词中的“尚未实施”“停止”描述原时点。当前实现以main源码、sprint-status和最近验证为准；规范仍从正式AC/契约取。用户新指令优先，不因旧规划停止指令退回重做PRD/架构。原[规划恢复提示词](epic-3-resume-prompt.md)保留作历史，不再用于接着开发。

## 5. 代码位置与必须保留的约定

### 5.1 现有结构

| 路径 | 接手用途 |
|---|---|
| `backend/.../activity/DraftService.java`、`PublishService.java` | 草稿、配置版本、发布、活动锁及既有命令写模式 |
| `EnrollmentService.java` | 两种报名、新一轮控制、受理序号、同一槽位、本人当前/最近投影 |
| `ParticipationReviewService.java`、`ParticipationWithdrawalService.java`、`ParticipationExitService.java` | 参加审核、本人撤回和真实自由退出 |
| `ExitRequestService.java`、`ExitRequestReviewService.java` | 退出请求提交/撤回及通过/拒绝；父与请求两种版本、两个指针 |
| `PublicActivityReader.java`、`ParticipationManagementReader.java`、`ParticipationHistoryReader.java` | 公开计数、owner名单聚合、本人多轮历史；维护快照一致性 |
| `CommandReceipts.java` | actor/key唯一的成功回执及历史结果重放 |
| `backend/.../web/` | Controller、安全/CSRF、错误封装、PageController精确SPA回退 |
| `frontend/src/views/`、`components/`、`api/` | 当前页面、本人/管理组件、冻结命令与网络错误恢复 |
| `backend/src/test/java/.../`、`frontend/src/__tests__/` | 真实MySQL/HTTP与Vue测试；不把仅SQL夹具当成已交付操作 |
| `scripts/app.ps1`、`mysql.ps1`、`verify-*.mjs` | 环境、构建、应用归属与真实Edge/重启验证 |

Java完整包路径为 `backend/src/main/java/io/github/rayalways/campuseventsignup/`。Flyway已有V1–V9：账号、草稿/回执、发布、slot/attempt、参加审核、参加撤回、自由退出、退出请求、退出审核。下一次必要结构追加从V10起；实验X/Y的独立迁移已经整合，不能重新套回旧补丁。

### 5.2 开发时的硬约束

- 业务写先锁活动根，READ_COMMITTED同一事务处理业务、指针、排序、历史、适用通知和回执；持锁期间不调用外部服务。
- CONFIRMED计数是名额真值；当前slot指针与attempt/request状态同步，真实退出才释放一次。重报新建ID/时间/序号，旧目标始终核对原对象。
- 活动锁后独立SQL取数据库UTC，在改变资格及最终写入前复核边界；等待跨截止/开始则整体回滚。
- 会话身份与资源归属由服务端确认，写请求保留CSRF；ID/版本/序号使用JSON十进制字符串，时间UTC Z、页面北京时间。
- 身份/目标权限后优先原成功回执，再判新执行版本/时间。同键异目标或载荷409；保持原摘要默认null兼容，不能修改旧回执内容以“补字段”。
- 未知结果先查真实状态并保留原key/body；GET失败不发新写。真实结果未确认时，父刷新/切标签、CSRF403或旧终态不能让原键丢失。
- 当前/人数/历史使用同SQL或明确一致性快照；从不同查询时点拼结果须有一致性依据。
- 变更通知按生效前成功名单快照；退出待审成功者及已成功的发起者在内，仅参加待审/候补者不在内；本次新补录者不追加入同次通知。
- Flyway只追加，V1–V9与已共享迁移保持原样；秘密/真实理由不进Git和普通日志。
- 新前端路由同步检查 `PageController`：直接打开与刷新可用，`/api/**`仍返回正确JSON错误。

完整约束以AGENTS/project-context/API/正式故事为准。这里是实现提示，不重写业务规范。

## 6. 待完成开发清单与顺序

全部为已批准规范，按依赖 **3.1 → 3.2 → 3.3 → 3.4 → 3.5 → 3.6 → 3.7** 接着做；每条完成验证和阶段提交后再推进。新功能从最新main建立分支，例如 `codex/story-3-1-activity-information`，先确认远程没有组员已在做的同一故事。

| 顺序 | 故事及完成门槛 |
|---|---|
| 1 | **3.1 普通信息修改与原名单通知**：title/description/location＋必填reason；配置版本、不可变变更、私人收件箱/未读提示/显式已读一起交付；业务、通知、回执同事务 |
| 2 | **3.2 公告发布/更新**：复用通知；公告独立版本并同时核对配置版本，保留版本正文/时点；无变化不写历史或通知 |
| 3 | **3.3 改期**：实际改变字段分别校验旧开放/截止边界，已截止不能重开，新时间按锁下UTC验证；保留申请原排序 |
| 4 | **3.4 改退出策略**：切换本身保留有效待审退出请求；FREE直退时同事务关闭旧请求、清指针、释放一次，旧审核不能再次释放 |
| 5 | **3.5 切报名模式/候补/补录**：保留原成功者，旧有效申请按原时间/序号迁移；旧候补优先；参加撤回、实际退出和退出获批等已有入口接同事务补录 |
| 6 | **3.6 改容量**：容量不低于当前成功人数；先到先得扩容优先旧候补，审核模式扩容不自动通过待审；原名单通知在补录前快照 |
| 7 | **3.7 取消活动**：开始前取消，关闭待处理参加/候补/退出请求，原成功记录保留作历史；公开活动全局沉底且可看原因/旧链接，通知与迁移同事务 |

**时间规则不要套成一条“所有编辑均须开始前”：**3.1普通信息、3.2公告开始前后都允许，取消后禁止；3.3–3.7相应业务设置/取消受开始前边界约束。正式AC已确认这些差异。

**3.1应直接做完整竖向能力：**

- 已确认API为 `PATCH /api/activities/{id}/info`，载荷是实际编辑的普通字段、reason、expectedConfigVersion；其余字段越范围拒绝。
- 同时交付 `GET /api/activities/{id}/changes`、`GET /api/my/notifications`、`POST /api/my/notifications/{notificationId}/read`及页面。
- 文本沿用已批准长度；reason去首尾空白后1–500码点。规范化后无变化时changed=false，不加版本/历史/通知。
- 一次修改多个普通字段只产生一次变更、版本增一次、每名原名单用户通知一条。INFO_UPDATED before/after完整形状为 `{title,description,location}`。
- 先保证owner权限、版本/回执、通知归属/显式已读，再验故障回滚、与报名/退出交错及正常重启。3.1有六组正式AC，不另拆成“先开放编辑、以后补通知”。

3.7特别注意：保留原成功CONFIRMED记录及其参加指针，结合CANCELLED解释为历史成功、无当前资格；availableSeats应为null，取消不释放可分配名额。参加待审/候补和退出待审关闭并清对应指针；本人历史读取现已预留CANCELLED范围，但公开/管理/本人资格仍要随真实取消一起接入并回归。

## 7. 功能之外的待办与完成顺序

### 接手立即做

- [ ] 拉最新main，在本人机器完成一次干净检出复现，记录环境、命令、失败及实际结果；当前前任测试不能替组员的NFR-03复现。
- [ ] 联系可实际试用的班级/社团组织者或同学，安排真实使用和匿名化记录；这项尽早并行，不等七条代码做完。
- [ ] 请原操作者提供关键AI聊天的脱敏导出/链接，特别是实验A的X、Y原聊天；先整理已有原始证据。

### 随故事推进

- [ ] 补完七条功能及变更/通知/迁移/取消同事务的NFR-04证据。
- [ ] 回归原Epic1/2，特别是旧回执、原指针、多轮历史和真实释放与候补联动。
- [ ] 明确A-6实际并发预算并执行NFR-01；50并发×每模式20轮仍是建议，现有小样本不算已完成这个预算。
- [ ] 使用各角色直接请求，收尾NFR-02；正常重启保留新通知已读、队列和取消事实，收尾NFR-03。
- [ ] 记录本人真实接手、提交、评审、反馈和分工；在迭代结束时补真实Sprint2小结/复盘，不倒填全组会议或工时。

### 12月9日前提交收尾

- [ ] 查[课程核对表](assignment-checklist.md)：需求→ADR→故事/AC→测试结果追溯，至少15决定/5实质修改的原始证据，AI工具/模型声明，最终README。
- [ ] 核实实际两人组队及录屏要求；实验B、课上汇报按老师明确说明不做，评分调整不自行推断。
- [ ] 补最终复盘和可核查的成本/收益讨论。未测Token/费用/总时长保留未知。
- [ ] main包含拟交付全部产物，另一成员可按README运行，老师能直接访问公开仓库；按真实截止提交GitHub链接。

这些是待办顺序，不是已执行记录或交接后的工期承诺。若额度/时间不足，向负责人提出具体取舍并记录决定，不能自行删已批准需求、把未做标done或伪造证据。

## 8. 实验A已完成，接手时如何保护

12月6日由原操作者本人在同一Windows宿主按Y→X执行，模型/档位按用户确认是6.1 Sol / Extra High，并非工具自动识别。共同源码基线为 `f4849cb146c84c44474be2c46144d8dd3cd19699`。

| 条件 | 任务 | 实现聊天 | 首评 | 规则/ADR冲突 | 首评后返工 |
|---|---|---:|---|---|---:|
| Y：只给需求 | 独立2.6自由退出 | 1 | 0/1 | 各1，来自同一个错误码根因 | 1 |
| X：带上游材料 | 独立2.5撤回待审 | 1 | 1/1 | 各0 | 0 |

两项最后均通过独立增量验收，之后在主项目整合。X原记录没有最终完整100项后端重跑，已保留首轮1失败及定向修复结果，不能回填为100项全量通过。样本各1、任务难度不同、固定顺序/缓存/已有代码惯例均是局限；不能推出普遍成功率或节省额度倍数。

`docs/experiments/a/`的原始快照、patch/bundle、指标和评审保持冻结。前任另有K盘隔离目录 `K:/campus-event-experiments/a-20261206-f4849cb/`，组员克隆不会获得它；仓库中已归档必要源码/证据，不依赖该本机目录继续开发。组员无需重做实验A，也不能拿新故事或自己的新聊天覆盖原指标。仍需补原X/Y聊天链接/完整脱敏导出；缺失时如实保留待补。

## 9. 接手后的实施节奏

沿用用户已批准的 **D-060轻量流程**：主代理实施＋一次集中静态评审；先相关验证，问题修好后一次最终完整验证及必要真实浏览器/重启；只在新变更/失败需要时重复。D-061只做电脑端。已确认的规则不再次逐条访谈或重复要求实施卡批准。

业务任务从仓库SKILL入口执行BMAD，按本机实际根目录调用renderer并读取它输出的workflow；不复用前任某次渲染目录当新任务入口。已有BMAD版本与技能无需重装。新需求/确有歧义先查正式资料，无法解决的才向负责人集中提问。

阶段产物提交并推送GitHub；后续合并main依当前任务授权，PR #7这次合并不代表以后都自动合并。无额外开发约定或受保护业务文件，但共同规则、原证据和共享迁移约束持续有效。新模型/档位和成员贡献按本人实际记录。

最后，组员把[启动提示词](codex-startup-prompt.md)复制到自己在仓库根目录开启的Codex聊天，便可从3.1开始接着实现。
