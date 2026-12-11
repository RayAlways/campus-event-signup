# 班级与社团活动报名管理

基于 BMAD 和敏捷过程完成的课程项目，面向班级、社团活动发起者与参与者，采用 **Vue 3 + Spring Boot + MySQL**，供电脑端使用。

支持注册登录、活动草稿与发布、先到先得及发起者审核两种报名模式、名单管理、申请撤回、自由退出与退出审批、报名历史与重报。发起者可修改活动信息、公告、时间、报名模式、退出策略和容量，也可取消活动；系统按规则补录候补并发送站内通知，已取消活动保留详情和历史，在列表末尾展示。

项目已完成 3 个 Epic、21 条故事并合入 `main`。适用于小型校园活动管理，现实组织身份核验、多组织隔离、支付和外部消息渠道不在本次范围。

## 成员分工

| 角色 | 姓名 | 学号 | 具体分工 |
|---|---|---|---|
| 组长 | 雷龙 | 2601072172 | 负责除下述 Epic 3 分工外的其余工作：选题与需求整理、PRD、总体架构和共同实现规则；完成 Epic 1–2 的设计开发，包括账号、活动草稿/发布/浏览、两种报名与参加审核、撤回、自由/受限退出及审核、历史与重报；搭建 BMAD 和本地环境，组织两次迭代、实验 A、最终功能检查与集成，整理决策、复盘、NFR/追溯证据及交付材料。 |
| 组员 | 何欣阳 | 2601027173 | 参与项目设计讨论，负责 Epic 3（Story 3.1–3.7）的设计与功能开发：活动信息修改及站内通知、公告发布与更新、改期、退出策略切换、报名模式切换与公平补录、容量调整、活动取消与历史保留；完成相应测试、评审修正及阶段交接。 |

## AI 使用声明

使用工具为 **Codex**，模型名称按成员提供的信息记为 **ChatGPT 6.1 Sol**。AI 辅助需求分析、架构与故事规划、环境配置、代码实现、测试、评审和文档整理；成员负责需求确认、方案取舍、功能验收与最终交付。

关键人机决策见 [decision-log.md](decision-log.md)，实验 A 的模型档位和对照结果见[实验记录](docs/experiments/a/comparison.md)。过程摘要与原始会话分别标注，原始会话导出未附。官方 BMAD 技能、脚本和生成器属于所用工具，不计作本组原创实现。

## 产物交付清单

九项产物均已纳入本仓库，沿用 BMAD 的规划与实施目录；点击文件名可直接阅读，目录链接可浏览相关材料。

| 产物（点击查看） | 内容说明 | 对应目录 |
|---|---|---|
| 1. [product-brief.md](_bmad-output/planning-artifacts/product-brief.md) | 问题陈述、适用对象、成功度量与明确不做的范围。 | [规划产物](_bmad-output/planning-artifacts/) |
| 2. [PRD](_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/prd.md) | 23 条编号化功能需求、4 条可测非功能需求，以及业务规则和范围边界。 | [PRD 目录](_bmad-output/planning-artifacts/prds/prd-campus-event-signup-2026-11-25/) |
| 3. [architecture.md](_bmad-output/planning-artifacts/architecture.md) | 技术架构、数据和事务约束；8 条 ADR 说明备选方案、否决理由、代价与验证计划。 | [架构与 ADR](_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/) |
| 4. [epics.md](_bmad-output/planning-artifacts/epics.md) + stories | 3 个 Epic、21 条故事、164 个唯一 AC 编号；实施卡保留实现、评审和验收记录。 | [规划产物](_bmad-output/planning-artifacts/) · [故事实施卡](_bmad-output/implementation-artifacts/) |
| 5. [project-context.md](project-context.md) | 技术栈与版本、17 条共同实现规则，统一两位成员及 Codex 的开发约束。 | [仓库根目录](./) |
| 6. [sprint-status.yaml](_bmad-output/implementation-artifacts/sprint-status.yaml) | 跟踪 Epic 与故事的真实状态，保留版本变化；21 条故事均为 `done`。 | [实施产物](_bmad-output/implementation-artifacts/) |
| 7. 源码 + 测试 | 前端、后端及运行脚本；实际验证结果见 [NFR 报告](docs/verification/nfr-validation.md)和[需求追溯矩阵](docs/requirements-traceability.md)。 | [后端](backend/) · [前端](frontend/) · [运行脚本](scripts/) · [验证证据](docs/verification/) |
| 8. [decision-log.md](decision-log.md) | 70 条决策记录，含五项明确业务修改的前后方案、人的判断及事后验证索引。 | [仓库根目录](./) |
| 9. [retrospective.md](retrospective.md) | 项目度量、两次迭代总结、实验 A 结论、规划投入与收益、实际问题及改进。 | [仓库根目录](./) · [实验 A](docs/experiments/a/) |

## 项目启动步骤

环境为 **Windows x64、K 盘项目目录、PowerShell 7+、Git、Node.js 22.22.2 / npm 10.9.7**。Git 和 Node/npm 需预先安装并可在终端使用；项目脚本安装固定版本的 JDK、Maven 和 MySQL，详见[环境说明](docs/local-environment.md)与[工具锁定清单](scripts/tools-lock.json)。

**1. 获取项目**（已有本地仓库可跳过）：

```powershell
git clone https://github.com/RayAlways/campus-event-signup.git K:/campus-event-signup
Set-Location K:/campus-event-signup
```

**2. 安装工具、初始化数据库并启动**，在 PowerShell 7 中执行：

```powershell
Set-Location K:/campus-event-signup
./scripts/install-tools.ps1 -Tool all
. ./scripts/dev-env.ps1
./scripts/mysql.ps1 -Action Start
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/app.ps1 -Action Build
./scripts/app.ps1 -Action Start -Port 8080
```

首次运行会下载工具和依赖，MySQL 脚本初始化项目数据库并生成本机随机凭据。工具、缓存、数据库与凭据保存在 K 盘 `.local/`，不进入 Git。`Build` 构建 Vue 并打包 Spring Boot，前后端由同一服务提供，无需另开前端服务。

**3. 使用系统**：打开[活动广场](http://127.0.0.1:8080/activities)，点击注册创建账号，再登录。登录后可创建和发布活动、报名，以及查看[我的报名](http://127.0.0.1:8080/my/participations)和[站内通知](http://127.0.0.1:8080/my/notifications)。

日常启动可跳过克隆、安装和构建，加载 `dev-env.ps1` 后启动 MySQL 与应用即可。修改代码后重新构建前，先按上述命令停止 8080/8081 的项目应用。需要全量测试时，在 MySQL 已启动且项目应用已停止的状态下执行 `./scripts/app.ps1 -Action Test`；后端测试使用独立 MySQL 测试库。

**4. 正常停止**，保留数据库数据：

```powershell
./scripts/app.ps1 -Action Stop -Port 8080
./scripts/app.ps1 -Action Stop -Port 8081
./scripts/mysql.ps1 -Action Stop
```
