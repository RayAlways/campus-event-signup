---
title: 共同实现规则
status: final
approvalDecision: D-052
approvedOn: 2026-12-04
created: 2026-12-04
updated: 2026-12-11
sourceCommit: 07ea505ecde6c0ee48d739978136b21f7a9540f2
scope: 两位成员与各自 Codex 的课程项目实施
---

# 项目上下文与共同实现规则

本文件规定两位成员及其 Codex 共同遵守的技术栈、版本和实现规则。业务验收依据[正式故事](_bmad-output/planning-artifacts/epics.md)，架构依据[ADR](_bmad-output/planning-artifacts/architecture/architecture-campus-event-signup-2026-11-26/adrs.md)，接口字段与错误码依据[API 契约](docs/api-contract.md)。

## 技术栈与版本

| 类别 | 技术与版本 |
|---|---|
| 后端 | Java 21（Temurin 21.0.13.1+2-LTS）、Spring Boot 4.2.0；Spring JDBC、Spring Security 与 Flyway 由 Boot BOM 管理。 |
| 前端 | Vue 3.5.46、Vue Router 5.5.1，组件脚本使用 JavaScript。 |
| 前端构建 | Vite 8.3.8、@vitejs/plugin-vue 6.0.8。 |
| 数据库 | MySQL 工具包 8.4.13.1，服务端版本显示 8.4.13。 |
| Node 与包管理 | Node.js 22.22.2、npm 10.9.7，提交 package-lock.json。 |
| 后端构建 | Maven 3.10.1、Maven Wrapper 3.3.4。 |
| 测试 | 后端使用 Boot 测试依赖及真实 MySQL；前端使用 Vitest 4.1.11、@vue/test-utils 2.5.0、jsdom 30.0.1；浏览器联动使用 playwright-core 1.65.2。 |
| 本地环境 | Windows x64、PowerShell 7+；项目目录自选，工具、缓存和数据库位于该项目的 `.local/`。 |

精确依赖和工具来源以[后端构建清单](backend/pom.xml)、[前端构建清单](frontend/package.json)、[前端锁文件](frontend/package-lock.json)、[Maven Wrapper 配置](backend/.mvn/wrapper/maven-wrapper.properties)及[工具锁定清单](scripts/tools-lock.json)为准。

## 必须共同遵守的实现规则

| 编号 | 具体规则 | 依据与验收方式 |
|---|---|---|
| PC-01 | Vue 只展示与调用 `/api`；身份、时限、状态和名额仅由 Java 后端裁决。后端为一个模块化单体，不另建名单写服务。 | AD-1；绕过页面直接请求也受到同一规则约束 |
| PC-02 | 已存在活动的业务写在同一 Spring JDBC READ_COMMITTED 事务中，先锁活动根行，再读取/修改申请及计数；禁止 REQUIRES_NEW、持锁外部网络调用和提交后补业务写。通知已读与账号操作按自身归属处理，不反向锁活动。 | AD-2/8；真实数据库事务与失败回滚验收 |
| PC-03 | 名额真值只有 CONFIRMED 尝试的计数，不另维护可写 seat counter。参加待审/候补不占位，退出待审仍占位；容量和人数同一 SQL 快照读取。取消后成功记录只作历史，不展示可分配名额。 | AD-2；NFR-01、Story 2.3/3.7 |
| PC-04 | 每活动/用户只有一个槽位，指向当前 attempt。重报新建 ID、时间和序号；旧请求只核对原对象及指针，不能作用于新尝试。退出请求独立建模且终态不复用。 | AD-3；Story 2.7–2.9 |
| PC-05 | 获得活动锁后另发 SQL 取 UTC_TIMESTAMP(6)，分配和最终写前重新取时复核；等待锁或批处理跨适用边界则整体回滚。浏览器时间与请求到达时间不能放行。 | AD-4；Story 1.4、2.1、3.3、3.7 |
| PC-06 | 队列唯一顺序为原 submitted_at、活动内 application_seq。模式切换不改键；真实退出、退出获批及扩容须在同事务优先补录有效旧候补；新报名不能插队。 | AD-4；Story 3.5/3.6 |
| PC-07 | 已发布活动到达旧报名截止后不得通过改期重开；DRAFT 不产生运营截止事实。改期按实际改变字段及原边界校验，结束时间缺省保留、null 清空。 | D-019、D-037/D-038；Story 3.3 |
| PC-08 | Spring Security 服务端 Session、HttpOnly/SameSite=Lax Cookie；HTTPS 开启 Secure。所有不安全方法保留 CSRF，注册/登录也包括在内；登录/退出后重新取令牌。密码 BCrypt，不记录密码、散列或会话令牌。 | AD-5；Story 1.1/1.2 |
| PC-09 | 用户身份只取会话；owner、participant、recipient 分别校验实际资源归属。名单/退出理由/私人记录不进入公开 DTO；纯文本展示，不执行输入 HTML。 | AD-5；NFR-02 |
| PC-10 | 已发布活动每次有效变更先快照原 CONFIRMED 用户集合，再将业务、不可变变更历史、原名单通知和成功回执同事务提交；同 change/recipient 至多一条，失败全部回滚。 | AD-6；Story 3.1–3.7、NFR-04 |
| PC-11 | 成功回执按 actor/key 唯一；身份与目标权限确认后先处理已有成功回执，再检查新执行的状态/时限/版本。同键异目标或异载荷 409，不能重新执行；请求未确定结果时保留原键。 | AD-7；Story 2.9/3.1/3.7 |
| PC-12 | BIGINT ID、版本、受理序号在 JSON 中传十进制字符串；时间为 UTC Z，界面为 Asia/Shanghai。以 [单一 API 契约](docs/api-contract.md) 的字段、枚举、错误码和版本目标为准，改契约后再改两端。 | AD-7；接口快照与真实联调 |
| PC-13 | Flyway 为唯一结构迁移入口；共享过的迁移追加新版本，不改写历史、不在启动时清库。仅在当前故事需要时建表，不先建所有未来业务表。 | AD-8；Story 1.1/1.3/1.5/2.7/3.1/3.2 |
| PC-14 | 集成、锁和并发验收使用固定版本的真实 MySQL、独立测试库；Mock/前端假响应/内存库不能作为一致性证据。正常重启保留业务，Session 可失效后重新登录。 | AD-8；NFR-01/03 |
| PC-15 | 交付先构建 Vue 静态资源，再随 Boot 同源提供；开发可 Vite 代理。SPA 回退不得吞 `/api` 的 404；不以 Redis、消息队列或多实例为基础。 | AD-8；Story 1.1 实际构建后确定配置 |
| PC-16 | 技术依赖固定并提交前端 lockfile、后端使用 Wrapper 和固定 BOM；不随生成器默认升级。环境变更须留下来源和实际验证；不得把元数据核查写成构建成功。 | Stack；版本核查与干净检出验证 |
| PC-17 | 每条故事按 AC 保存实际运行、失败/回滚及评审证据；done 需要实现与验证，不能因规范已批准就标 done。实验 A 对照在编码前选定并保持干净会话。 | 课程核对表；后续 sprint-status 与实验记录 |
