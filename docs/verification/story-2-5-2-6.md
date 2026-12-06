# Story 2.5 / 2.6 整合验证

日期：2026-12-06（Asia/Shanghai）。分支：`codex/participation-withdrawal-exit`，共同起点 `475cb186c989bcf86f13c3bda27fbbc2a85e9e8b`。实现、验证及用户试用完成，已通过[PR #6](https://github.com/RayAlways/campus-event-signup/pull/6)合入main；两故事done。

## 行为及整合

本人当前PENDING可在活动开始前撤回，不受报名截止或退出策略限制，不释放名额。本人当前CONFIRMED仅FREE且开始前可直接退出，释放恰好一个名额。受限退出返回409 EXIT_REVIEW_REQUIRED，不生成退出申请。均保留原受理顺序、不同终态/处理时点、严格版本和当前指针、Session/CSRF及原键回执。

先保存X首评和Y首评/返工，再导入已评审源码；X原提交089c033、Y修复0079d7c及记录74b32c6均保留在独立目录。共同版本合并EnrollmentService/管理单SQL的withdrawnAt和exitedAt、本人面板两种操作、安全入口及严格DTO断言。原V1–V5无改动，新共同序列为V6撤回、V7退出；原两条件各自V6不改。开发库实际从V5增量迁至V7，无清库或业务删除。

新增一项跨撤回/退出共用actor/key的集成测试，验证键冲突整体回滚、原命令仍可重放以及两个终态时点互不混用；新增一项同一页面从待审刷新为成功后切换到自由退出的测试。

## 实际执行

- 完整 `scripts/app.ps1 -Action Test` 首次执行通过：前端12文件/**129项**，真实HTTP/MySQL后端13类/**112项**，0失败/错误/跳过；Vue构建、Maven clean package及产物检查成功。不是两条件专项结果的简单相加。
- 真实Edge `node scripts/verify-withdrawal.mjs` 通过：两种退出策略下截止后撤回，真实200后丢响应、未送达后原键重试、管理记录/人数及正常重启后重登、原记录/回执保留。
- 真实Edge `node scripts/verify-exit.mjs` 通过：两种成功来源、本人/管理/公开名额一致、只释放一次、旧页重新查询不重复POST、审核待审不自动通过、受限不能直退、公共刷新失败隐藏旧数、未知结果恢复及正常重启。9项检查通过、0页面错误。
- 一次集中只读静态评审，未发现确定的整合新增缺陷；评审者未重复跑测试/构建或改文件。未进行三层重复评审。
- 截止本次代码校验没有集成测试失败。合并时5处预期文本冲突已显式处理，保护检查在落盘前拦截一次变量名断言误写，修正整合脚本后完成；不将其记为独立条件首评返工。
- 测试应用8081正常停止；根项目开发库预览恢复至[8080](http://127.0.0.1:8080/activities)，页面/API均200，MySQL留作本机试用；独立X/Y目录及数据未被整合操作改写。
- 用户实际试用后反馈：“已实际试用，两项流程符合预期”。来源为当前操作者本人，见[Sprint2评审](../sprint-2-review.md)。

结构化证据及原文件哈希见[清单](story-2-5-2-6/artifact-manifest.json)、[测试用例](story-2-5-2-6/test-results.json)、[构建摘要](story-2-5-2-6/test-build-summary.txt)、[撤回浏览器](story-2-5-2-6/withdrawal-browser.json)、[退出浏览器](story-2-5-2-6/exit-browser.json)、[迁移/产物](story-2-5-2-6/delivery.json)、[静态评审](story-2-5-2-6/static-review.txt)。

![共同版本撤回结果](story-2-5-2-6/withdrawn.png)

![共同版本退出结果](story-2-5-2-6/exited.png)

## 验收范围

正式2.5八组、2.6九组适用AC与原有报名/审核已回归；预先为Y延后的2.5联动现已补齐。未来真实WAITLISTED、受限退出审核、重报、活动变更/取消/通知仍随后续故事交付；完整NFR预算、真实班级/社团使用者、原始AI聊天导出和干净环境全项目复现尚未完成。

实验的原始首评、返工和五项指标见[对照报告](../experiments/a/comparison.md)。本次整合结果不改写X/Y指标，不以一次本地试用代填其他课程要求。
