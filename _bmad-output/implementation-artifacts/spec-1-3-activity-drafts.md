---
title: 本人活动草稿
type: feature
created: 2026-12-05
status: done
completedOn: 2026-12-05
route: inline-lightweight
baseline_commit: cf5aaa9ec2079417d27d03a498207ebc5d32e045
story_key: 1-3-保存和修改仅本人可见的活动草稿
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="沿用D-019已批准故事与D-052契约">

## Intent

交付Story1.3的9组AC：本人草稿创建、列表、读取和编辑；允许不完整暂存。

## Boundaries & Constraints

沿用Java/Vue/MySQL与Session/CSRF，归属取会话。仅追加activities与command_receipts；不改V1、不清库、不实现发布报名。ID/版本字符串、UTC微秒、页面北京时间、文本纯文本。容量共同范围1–2147483647。

## I/O & Edge-Case Matrix

| 场景 | 结果 |
|---|---|
| 空/完整草稿保存读取 | 201/200；未设为null，模式/策略独立 |
| 非法字段/时间组合 | 400字段错误，原内容/版本不变 |
| 他人/匿名/伪造字段 | 他人404；匿名401；CSRF403；owner/status400 |
| 重试/并发/旧版本 | 同键同载荷重放；异载荷409；旧版本409，无部分写入 |
| 数据库错误 | 503，草稿与回执一起回滚，原键可重试 |
| 刷新/正常重启 | 重新登录后内容、版本和归属不变 |

</frozen-after-approval>

## Code Map

- web/AuthController、SecurityConfiguration、Responses/ApiFailure：复用会话和响应，扩展精确草稿路径保护。
- 新activity包：字段校验、JDBC事务/活动根锁和回执；沿用JdbcTemplate及ObjectMapper。
- frontend/api/auth.js：复用10秒请求；新drafts.js和DraftsView.vue，扩展路由与导航。
- scripts/app.ps1：现有Test包含构建和身份回归；增加单一草稿浏览器/重启脚本，不另建干净副本。

## Tasks & Acceptance

- [x] V2迁移、字段校验、草稿事务服务和回执，实现4个契约端点。
- [x] Vue草稿列表/编辑、空值/北京时间、保留输入和未知结果原键重试。
- [x] 真实MySQL/HTTP验证权限、幂等并发、版本和回滚；前端只测关键交互。
- [x] 一次最终Test构建身份回归；真实浏览器与正常重启；集中评审和简短验证记录。

Given合法会话，when按矩阵操作，then9组原AC有实际运行证据，不扩展业务。

## Implementation Notes

用户本轮接受轻量推进以节省额度，并说“我们开始吧”。沿用既有业务批准，采用主代理实现、一次集中评审和必要验证；不再重复实施卡批准、三路长上下文评审、多份干净目录重建。此为用户对执行方式的调整，不改业务验收。登录阶段尚待合并，新分支从其已验证提交继续，不自动合并main。

## Review Triage Log

R1 medium / patch：未知保存后的CSRF失败重试丢弃原key，可能重复创建；已保持uncertain与原command直到成功确认，新增连续三次重试断言并在完整Test通过。一次集中独立静态评审，无defer。

## Verification

scripts/app.ps1 -Action Test；草稿真实浏览器与一次正常重启；仅失败或代码变化时补跑相关检查。

首次定向检查：真实MySQL/HTTP草稿10项通过；Vue模板选项标签笔误导致编译失败，已修正，测试未运行时未记作通过。

最终验证：前端44项/真实HTTP与MySQL后端28项，完整Test构建一次通过；真实Edge与正常重启通过。证据见[验证记录](../../docs/verification/story-1-3.md)。最终仅修补验证脚本的子进程输出等待，实际浏览器重跑通过，应用代码与完整Test时一致。
