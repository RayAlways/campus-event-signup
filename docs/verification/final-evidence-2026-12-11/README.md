# 2026-12-11 最终验证证据包

本目录保存此前独立验证的实际记录及本轮复现结果。业务代码来源为 `5887dd67dab780d7b44370ff06be82b5b78c10fd`，功能提交为 `0b52c1b`；最终合并为 `d8f0d9e`。整理时 main 为 `61de2b4`，backend/frontend 与原已测来源一致。每个文件的来源、变换和 SHA-256 见 [manifest.json](manifest.json)。清单记录本目录其余 21 个文件，另记录复现入口的哈希；清单自身由 Git 提供版本追溯。归档目录关闭文本换行转换，保留来源字节。

## 原独立验证

- [完整构建/测试日志](full-test.redacted.txt)：前端 18 文件 197 项、后端 202 项通过；构建成功，完成时间 2026-12-11 18:03:32（北京时间）。只将 Windows 进程属主标签替换为 `<local-user>`，未修改测试计数和结论。
- [后端逐用例结果](backend-cases.json)：从同轮 17 个 JUnit suite 提取 202 条 testcase 的类、名称、结果和计数。原 XML 的 SHA-256 保留，环境 properties、system-out/system-err 未导出；17 个 suite 包括会话超时派生测试类。
- [浏览器结果](browser-results.json)、[运行日志](browser.txt)：原独立 Edge 累计检查，12 组通过，0 页面错误。
- [原运行脚本快照](verify-cumulative.source.mjs)：原最终成功脚本的字节快照；固定旧输出目录，供核对当时断言和来源。日常复现使用下文独立输出的入口。
- [开发库升级计数](development-data-preserved.json)、[合并 tree 核对](merge.json)：已有记录条数保留、已测来源与合并 tree 一致。
- 初次自写浏览器检查的[第一次日志](browser-attempt-1.txt)、[第二次日志](browser-attempt-2.txt)及对应 [JSON 1](browser-results-attempt-1.json)、[JSON 2](browser-results-attempt-2.json)按原字节保存。失败原因分别为公告按钮名称定位和已读响应等待；原最终脚本已修正。未用最终脚本快照冒充两个失败阶段的完整源码快照。

## 本轮复现

使用 [scripts/verify-final-flows.mjs](../../../scripts/verify-final-flows.mjs)，复用原业务断言，增加环境提示、端口参数和独立输出目录。语法检查和实际 Edge 复现均通过；[复现 JSON](reproduction/browser-results.json)、[复现日志](reproduction/browser.txt)与原独立运行分开保存。

复现脚本只操作已由项目脚本标识为测试库的实例，账号通过真实注册接口创建。密码运行时随机生成，未输出或写入本证据包。它会正常停止/启动应用及 MySQL；操作步骤见 [NFR 报告](../nfr-validation.md#2-运行与复现)。验证后 8081 已正常停止，8080 开发库预览已恢复。此轮属于既有工作副本的脚本复现，不是另一成员从干净检出的 G-06 验收。

## 截图与脱敏

以下原运行截图及 reproduction 中的截图均使用独立测试库的合成账号、活动和说明，未包含真实成员密码、Cookie、CSRF 或私人退出理由。测试用户名以 `check_` 开头，昵称为检查角色；它们是自动化测试数据。原有图片按字节复制，没有修改显示内容。

![原独立运行：参加管理](management.png)

![原独立运行：站内通知](notifications.png)

![原独立运行：已取消详情](cancelled-detail.png)

截图辅助展示，状态和一致性结论由源测试/脚本断言与实际结果支持。[提取说明](extraction.json)列出原完整日志哈希和脱敏方式；数据库、凭据配置、原 XML 环境属性及个人原始会话不在本目录。

## 使用边界

原 197/202 全量结果沿用同业务源码的实际运行，本轮没有重复全量测试。原始与复现的 12 组检查各自记录，不能相加冒充更大并发规模。A-6 的 50 并发/每模式 20 轮尚未执行；另一成员的最终干净检出及其他课程事项按最终核对表保持实际状态。实验 A 的对照证据属于另一个冻结目录，未覆盖或改写。
