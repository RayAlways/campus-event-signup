---
title: 本人撤回尚未入名单的参加申请
created: 2026-12-06
status: review
route: inline-lightweight
baseline_commit: 475cb186c989bcf86f13c3bda27fbbc2a85e9e8b
story_key: 2-5-本人撤回尚未入名单的参加申请
---

沿用正式AC-2.5-01～08、D-027及PC/ADR，不删改候补的后续接入约定。当前PENDING本人开始前撤回，保留顺序与实际时点、清当前指针，不释放名额；根锁、事务、取时与原回执规则保持。

独立X原始实施卡在[完整补丁](../../docs/experiments/a/evidence/x-first-review/initial.patch)中保留，首次源码089c033已统一首评通过，无独立首评返工；原始自检失败与实际测试范围见[X首评](../../docs/experiments/a/x-first-review.md)。

现已按[共同实施卡](spec-2-5-2-6-integration.md)整合自由退出，V6撤回/V7退出，共同DTO保留两个时点。[整合验证](../../docs/verification/story-2-5-2-6.md)记录129/112完整通过、真实Edge/正常重启、一次集中静态评审与实际用户试用。当前review待PR合入main；未来WAITLISTED、受限退出审核、重报/通知继续按后续故事接入。
