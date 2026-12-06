---
title: Sprint1增量评审与用户试用反馈
created: 2026-12-06
status: user-trial-confirmed
actualStart: 2026-12-05
reviewDate: 2026-12-06
mergeCommit: f4849cb146c84c44474be2c46144d8dd3cd19699
---

# Sprint1增量评审

目标为真实账号、活动草稿/发布/发现、两种报名及参加审核。实际从12月5日开始，12月6日已将Story1.1–1.5及2.1–2.4全部验证并合入main；后半段合并见[PR #5](https://github.com/RayAlways/campus-event-signup/pull/5)，前半段见[PR #3](https://github.com/RayAlways/campus-event-signup/pull/3)、[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)。保留原阶段提交、实施卡及失败/修补记录。

## 实际增量与证据

| 能力 | 实际结果与证据 |
|---|---|
| 账号与会话 | 注册、登录、注销、权限/CSRF、重启后重新登录；[1.1](verification/story-1-1.md)、[1.2](verification/story-1-2.md) |
| 活动草稿与公开发现 | 本人草稿、发布、公开详情/列表和真实名额；[1.3](verification/story-1-3.md)、[1.4](verification/story-1-4.md)、[1.5](verification/story-1-5.md) |
| 两种报名 | 直接CONFIRMED占位，审核PENDING即使满额也受理且不占位；[2.1](verification/story-2-1.md)、[2.2](verification/story-2-2.md) |
| 发起者管理与审核 | 私人申请/成功名单同SQL快照，明确目标通过/拒绝、私密可选理由，截止后可审至开始前；[2.3](verification/story-2-3.md)、[2.4](verification/story-2-4.md) |
| 最终回归 | 前端104/真实HTTP与MySQL后端88，构建、Edge及正常重启通过；代码/JAR指纹见[最终记录](verification/story-2-4/tests.json)。审核末席2×3、直接报名末席10×3及管理快照均为实际预算，不是完整NFR |

## 用户提供的真实反馈

2026-12-06，本对话问“你是否已实际试用这些流程”，用户明确回答：

> 已试用，当前功能符合预期

这是项目发起人的功能试用反馈。没有提供新的功能缺陷或修改意见。本记录不声称已经联系实际班级/社团用户、进行正式访谈、召开全组评审会议或获得老师验收。组员尚未报告参与本轮实现，不补填贡献。

## 结果和未完成项

当前Sprint1候选目标已形成发布→报名/申请→审核→本人结果闭环。合并后Git树与已验证db9132f完全相同，沿用104/88及实际浏览器证据；本次没有为相同业务代码重复跑整套测试。

其余12条故事保持backlog；完整NFR、真实使用者、实验A和Sprint2未完成。实验A按用户当天安排准备同基线两个独立目录，尚未产生两项实现、首评或指标。技术反思及后续行动见[retrospective.md](../retrospective.md)；模型/操作者报告见D-062。
