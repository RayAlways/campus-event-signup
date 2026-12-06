# 实验 A：Y 返工复核

日期：2026-12-06（Asia/Shanghai）。结论：**Y-R01 已修复，Y 的独立自由退出增量复核通过。** 完整 Story 2.6 仍待与 X 的撤回功能整合验收，主项目故事状态保持 backlog。

## 修复与复核依据

原始首评提交 `00a69a3e9314c50b099f0b977184209b015d7588` 保留。修复提交为 `0079d7c72509ac52c6cf35b6dc6c1d077561cecf`，后续记录提交为 `74b32c676d4733bb281a3851bebffa863e213250`。

评审方核对差异：业务源码只将 ParticipationExitService 的受限退出错误码和对应专项测试断言，由 `EXIT_REQUIRES_APPROVAL` 改成 `EXIT_REVIEW_REQUIRED`。共两个文件、两行替换，HTTP 409、无状态变化及无成功回执断言保留；第三个新增文件仅为返工记录。没有修改前端或扩大功能。

原实现聊天实际执行 `./mvnw.cmd -o -B -ntp -Dtest=ParticipationExitIntegrationTests test`，2026-12-06 13:01:26 +08:00 完成，**11 项通过，0 失败、0 错误、0 跳过，退出码 0**。原聊天中的 Codex 评审方核对了真实 JUnit 报告、编译日志和编译后 class 的新错误码；没有重新跑已经具备证据的整套测试。

修复前的 99 项后端、114 项前端和 9 项浏览器检查仍是[首次快照的证据](y-first-review.md)，不能称为修复后重新执行。本轮没有重新打包 JAR；交付/集成时须从修复后的源码重新构建，不能把旧 JAR 当作已包含修复的产物。

原首次证据共 92 个文件逐个核对哈希未变；已发布的 14 个首次证据文件也未变。Y 工作区干净。返工测试 JVM 已退出、MySQL 正常 SHUTDOWN，业务数据与原始失败记录保留。评审方本轮未启动新的服务。

## 最终 Y 指标

| 指标 | 实际结果 |
|---|---|
| 实现对话数 | **1**；用户确认返工仍在原聊天、6.1 Sol / Extra High |
| 首轮通过率 | **0/1，0%**；修复后不改写首评结果 |
| 违反共同规则次数 | **1**：PC-12，已修复 |
| ADR 冲突次数 | **1**：ADR-007，已修复；与规则指标为同一根因 |
| 返工故事数 | **1**；本次复核通过，未出现第二次返工 |

[机器记录](runs/y.json) 保留原始指标、修复提交及此次验收结果。原始会话链接/完整导出、首条提示时间、往返数、Token 和费用仍未取得；不估算耗时或收益。模型与档位依据为用户确认，非工具自动识别。

## 可复现材料

- [原始发现及首评](y-first-review.md)、[两行修复补丁](evidence/y-rework/contract-fix.patch)、[原实现者返工记录](evidence/y-rework/REWORK-RECORD.txt)。
- [专项用例结果](evidence/y-rework/test-cases.json)、[实际测试日志](evidence/y-rework/participation-exit-tests.txt)、[命令及退出码](evidence/y-rework/test-command.json)、[停止状态](evidence/y-rework/final-checks.json)。
- [本轮复核记录](evidence/y-rework/review-result.json)、[哈希清单](evidence/y-rework/artifact-manifest.json)、[返工增量 Git bundle](evidence/y-rework/rework.bundle)。

增量 bundle 以原始 `00a69a3` 为前置，先从 [initial.bundle](evidence/y-first-review/initial.bundle) 克隆/恢复，再 fetch 本增量 bundle 的 HEAD，即可恢复至 `74b32c6`；首次实现及返工历史均可保留。不要将实验代码直接复制进 X。

## 下一步

X 目录 `K:/campus-event-experiments/a-20261206-f4849cb/planned-x` 仍为初始 `b49cdc741c7baad493358a8910e65386dcf81010`，工作区干净。用户在该目录新建独立聊天，使用原 [start-X.txt](start-X.txt)，维持同一天、同一操作者和模型档位，完成 Story 2.5 的首次可评审版本后回原聊天统一首评。

当前没有 X 的实现结果，不作 X/Y 优劣结论；两条任务独立结果保存后再集成和完整回归，不能提前把实验 A 或完整 Story 2.6 标记完成。
