---
title: 已报名成功者按自由退出策略退出
created: 2026-12-06
status: review
route: inline-lightweight
baseline_commit: 475cb186c989bcf86f13c3bda27fbbc2a85e9e8b
story_key: 2-6-已报名成功者按自由退出策略退出
---

沿用正式AC-2.6-01～09、D-028及PC/ADR。本人当前CONFIRMED且FREE、开始前可退出，截止不阻止；保留原时间/序号及审核信息，EXITED/version+1/清指针，只释放一次名额。受限为409 EXIT_REVIEW_REQUIRED，开始后409 EXIT_CLOSED；不生成退出请求或普通候补。

[Y首评](../../docs/experiments/a/y-first-review.md)和[一次返工](../../docs/experiments/a/y-rework-review.md)保留独立指标。现按[共同实施卡](spec-2-5-2-6-integration.md)整合2.5撤回；预先延后的待审撤回联动已通过完整129/112与真实Edge/重启回归。见[整合验证](../../docs/verification/story-2-5-2-6.md)。当前review待PR合入；Epic3开放退出策略变更与候补时须同时接入旧退出请求关闭和同事务优先补录。
