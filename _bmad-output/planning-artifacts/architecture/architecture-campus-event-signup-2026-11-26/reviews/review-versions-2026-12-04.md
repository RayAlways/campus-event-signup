# 固定技术种子与官方脚手架复核

核查日期：2026-12-04（Asia/Shanghai）。范围：当前架构 Stack 的既有精确版本、官方生成器当日默认及兼容范围。结论：**PASS；更新后的架构通过元数据与模板层面的复核，未发现要求更换现有技术种子的兼容阻塞。**先前发现的一处生成器默认漂移已在 Stack 明确区分历史值和今日值，版本叙述开放项为 0。

本次独立证据：[source-versions-recheck-2026-12-04.json](../source-versions-recheck-2026-12-04.json)。保留原 [2026-11-26 证据](../source-versions.json) 和 [历史核查说明](../version-research.md)，未覆盖旧快照。HTTP 状态、精确版本、依赖范围、响应摘要及 SHA-256 见新 JSON；JSON 中包响应哈希是元数据/归档哈希，不是本项目构建指纹。

## 核查结果

| 对象 | 本次直接观察 | 官方来源 |
|---|---|---|
| Spring Initializr | 当日默认稳定项仍是 4.2.0；Java 21 为可选项。元数据中另列 SNAPSHOT，不据此升级 | [metadata/client](https://start.spring.io/metadata/client) |
| Boot 4.2.0、Java 21 生成组合 | 官方 ZIP 返回 200，POM parent=4.2.0、java.version=21；含 webmvc/jdbc/security/validation/flyway/mysql 相关生产与测试依赖 | [原精确生成参数](https://start.spring.io/starter.zip?type=maven-project&language=java&bootVersion=4.2.0&baseDir=campus-event-signup&groupId=io.github.rayalways&artifactId=campus-event-signup&javaVersion=21&dependencies=web,security,jdbc,mysql,flyway,validation) |
| Boot 4.2.0 BOM | 官方 POM 返回 200；Framework 7.1.0、Security 7.2.0、Flyway 12.11.0、Connector/J 26.10.0；与原种子相同 | [官方发布 POM](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.0/spring-boot-dependencies-4.2.0.pom) |
| Java 21 与 Maven 范围 | Boot 4.2.0 文档列 Java 17 至 27、Maven 3.6.3 及以后；选定 Java 21/Maven 3.10.1 在范围内。具体 JDK 补丁及供应方式仍需环境故事固定 | [系统要求](https://docs.spring.io/spring-boot/system-requirements.html) |
| Maven/Wrapper | 当日生成属性为 **Maven 3.10.2、Wrapper 3.3.4**；原固定 **3.10.1** 官方分发文件 HEAD 返回 200，仍可保留固定值 | [3.10.1 固定分发地址](https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.10.1/apache-maven-3.10.1-bin.zip)；当日生成属性见证据 JSON |
| MySQL 8.4.13.1 | 官方发布页返回 200，仍有该版本及 2026-11-24 发布记录；未据此声称任何镜像标签、安装包或本机服务已验证 | [官方发布说明](https://dev.mysql.com/doc/relnotes/mysql/8.4/en/news-8-4-13-1.html) |
| Connector/J 26.10 | 官方说明支持 MySQL 8.4 及以上、JRE 8 及以上；符合选定数据库/Java 的声明范围 | [官方兼容说明](https://dev.mysql.com/doc/connector-j/en/connector-j-versions.html) |
| create-vue 3.24.0 | 精确包返回 200；Node 范围 ^22.18.0 或 ≥24.12.0；只读官方归档模板与原快照相同 | [精确版本元数据](https://registry.npmjs.org/create-vue/3.24.0) |
| Vue 3.5.46 / Router 5.5.1 | 两个精确包均返回 200；Vue 满足模板 ^3.5.42，Router 满足模板 ^5.3.1，所选 Vue 满足 Router peer ^3.5.34 | [Vue](https://registry.npmjs.org/vue/3.5.46)、[Router](https://registry.npmjs.org/vue-router/5.5.1) |
| Vite 8.3.8 / plugin-vue 6.0.8 | 两个精确包返回 200；满足 base 模板 ^8.2.2 / ^6.0.8；plugin peer 接受 Vue 3.5.46 与 Vite 8.3.8 | [Vite](https://registry.npmjs.org/vite/8.3.8)、[plugin-vue](https://registry.npmjs.org/@vitejs/plugin-vue/6.0.8) |
| Vitest 4.1.11 | 精确包返回 200，模板仍为 ^4.1.11；peer 接受 Vite 8；不自动跟随 latest 跨主版本 | [精确版本元数据](https://registry.npmjs.org/vitest/4.1.11) |
| 本机 Node/npm | 只读命令仍为 v22.22.2 / 10.9.7；Node 符合 create-vue、Vite、plugin-vue、Vitest 的已读 engines 范围 | 本机命令；各精确包 engines 见上列来源及证据 JSON |

Router 的 Pinia、@pinia/colada、Vite/compiler-sfc peer 均声明 optional；Vue 的 TypeScript peer 同样 optional。它们不构成必须增加 Pinia/TypeScript 的证据。前端是否采用 JavaScript 仍是团队待确认种子，版本复核不冒充用户批准该选择。

## 唯一低优先级发现：Maven 的历史值与今日生成值应分开表达

原文“3.10.1 / 3.3.4，官方 Initializr 本次生成值”在 11 月 26 日的历史记录中有来源，不能删掉或伪造为错误；但继续把它说成 **12 月 4 日的实时默认**会误导搭建者。

建议本阶段继续固定 Maven 3.10.1 / Wrapper 3.3.4，并在 Stack 说明它是原核查种子；今天生成项目后须检查 Wrapper 的 distributionUrl，显式落实选定值。若团队决定改用当日默认 3.10.2，另记版本调整和实际构建结果，不静默换版本。本次没有发现必须从 3.10.1 升级的兼容性理由，故不自行修改种子。

## 证据与局限

- 网页工具访问部分 JSON/POM 端点返回工具内部错误；这不是版本不存在。随后使用授权的只读 HTTPS 请求直接访问官方端点，所有本次所列精确源返回 200，并写入新证据 JSON。
- ZIP 与 npm tarball 仅在内存中读取 POM、Wrapper 属性和模板 package.json，没有生成业务脚手架或提交第三方实现。
- 未安装 JDK/MySQL、未安装项目依赖、未执行 Maven/npm 构建、未建立数据库连接，未验证完整传递依赖解析、锁行为或运行安全性。HEAD 可取也不等于已下载并校验分发文件。
- 官方兼容范围与模板范围只是进入搭建的依据；实际 POM、Wrapper、lockfile、环境供应、构建及真实 MySQL 集成测试仍由后续故事完成并记录。

本轮没有修改 PRD、故事、架构正文或 memlog；版本表和批准故事的业务约束不变。

## 正式 Reviewer Gate 复核结论

2026-12-04，独立重新读取更新后的 ARCHITECTURE-SPINE.md，并复用本日已保存官方证据；未重复发起网络请求。

- **PASS，开放发现 0 项。**Stack 明确说明保留 11 月 26 日固定种子，并写明今日 Initializr Maven 默认为 3.10.2、未采用；Maven 行也注明 3.10.1 是原生成值继续固定。上述低优先级叙述问题已关闭。
- Stack 引用旧证据与独立新证据，且明确“不是已安装或已构建证明”；AD-8 和 Deferred 继续保留 JDK 补丁、MySQL/CI 供应及真实集成测试的实施前条件，没有把元数据可取写成运行已通过。
- AD 的采用依据指向已经批准的适用故事；新精确接口表示和 JavaScript T-2 仍明确待本轮集中审阅，未以版本复核冒充用户批准。
- Node/npm 本机实测与精确包范围相符。Java、数据库及完整传递依赖的真实运行验证仍属后续验收，作为明确的实施阶段事项保留，不影响本次元数据核查结论。
