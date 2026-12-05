---
title: 公开活动发现与真实名额
type: feature
created: 2026-12-05
status: done
completedOn: 2026-12-05
route: inline-lightweight
baseline_commit: 19f594840c8b7258058e4879e42883cab803f80e
story_key: 1-5-公开浏览已发布活动列表与详情
context: [project-context.md, docs/api-contract.md]
---

<frozen-after-approval reason="沿用D-021故事与D-052接口约定">

## Intent

交付Story1.5的9组AC：匿名活动列表、详情真实人数及服务端阶段。沿用已认可的电脑端界面。

## Boundaries & Constraints

只公开已发布记录，DB按publishedAt/数值ID倒序，保留已截止/开始/结束活动。容量与CONFIRMED计数同一SQL快照，名额不由浏览器推算；只读不写截止事实。新增最小slot/attempt归属结构及registration_closed_at，不预建退出/通知、不提供报名写入口，不改旧迁移/依赖，不做手机适配。阶段只取服务器标记，支持空、加载、失败、刷新及纯文本。

## I/O & Edge-Case Matrix

| 场景 | 预期 |
|---|---|
| 匿名列表/详情 | 200；草稿/不存在详情404；私有接口仍拒绝匿名 |
| 同刻发布/各时间阶段 | DB稳定数值ID排序；保留所有已交付PUBLISHED阶段 |
| 各报名状态 | 只计CONFIRMED，容量/人数一致；无记录由查询得0 |
| 时间边界/已有关闭事实 | 服务器阶段与开始/结束标记；返回serverTime，不读取电脑时间裁决 |
| 满额两种模式 | 先到先得满额，审核仍可待审；截止/开始限制优先 |
| 空/错误/重启 | 明确空或失败，不造数据；正常重启保留字段/人数，阶段按新时点读取 |

</frozen-after-approval>

## Tasks & Acceptance

- [x] V4最小归属结构/关闭事实，统一单SQL公开读模型与精确GET列表。
- [x] 桌面活动列表、真实人数与阶段提示，复用详情并保持隐私/只读。
- [x] 真实MySQL排序、计数、快照、边界、权限测试及关键页面测试。
- [x] 一次集中评审、最终Test构建、真实浏览器发现/详情/正常重启，保存证据并推送。

Given既有发布与草稿，when按矩阵读取，then原9组AC有实际证据；不把SQL夹具或只读计数记作报名/退出/名额并发流程完成。

## Implementation Notes

沿用D-060轻量执行，免重复业务批准；不自动合并main。公开DTO在既有最小详情上增加serverTime、confirmedCount、availableSeats，读取时钟和人数同一查询；原发布回执仍重放原快照，不将其当刷新后的公开状态。

## Review Triage Log

一次集中独立静态评审核对快照、阶段、满额、归属与回执，未发现确定问题；评审未运行构建/测试，无defer。

## Verification

定向真实MySQL/页面测试；集中评审后完整Test一次，浏览器发现/详情和一次正常重启。仅在变更或失败后补相关检查。

首次定向测试9项中7项通过；两处测试问题：MySQL同名临时表LIKE写法冲突、CHECK拒绝被当前驱动归为UncategorizedSQLException。已改为隔离CTAS别名及核对实际约束原因，不修改业务读取或清库。随后补充满额两模式的SQL夹具读验证。

后端定向10项已通过。页面定向首次9/10通过，加载状态断言早于Vue挂载后的渲染tick，已等待实际渲染后核对，不改变页面状态逻辑。

最终验证：前端58/真实HTTP与MySQL后端50项及构建通过；真实Edge发现/详情与一次正常重启通过，提交前核对代码子树与JAR一致。证据见[验证记录](../../docs/verification/story-1-5.md)。
