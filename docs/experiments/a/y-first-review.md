# 实验 A：Y 首轮评审与返工记录

> 后续记录：2026-12-06 已完成 Y-R01 返工复核，独立增量通过，见[y-rework-review.md](y-rework-review.md)。以下正文保留首次评审当时的发现和状态；首评指标不因修复而改写。

日期：2026-12-06（Asia/Shanghai）。状态：**首评未通过，已提出一次返工；尚未完成最终验收，也未集成主项目。**

## 原始版本与评审边界

Y 在独立目录 `K:/campus-event-experiments/a-20261206-f4849cb/control-y` 实现 Story 2.6 的自由退出增量。共同本地代码提交为 `e483b72c1d83f1572aab214cf3b9c7abafd82e32`，对应主项目业务基线 [f4849cb](https://github.com/RayAlways/campus-event-signup/commit/f4849cb146c84c44474be2c46144d8dd3cd19699)。

首次可评审提交：`00a69a3e9314c50b099f0b977184209b015d7588`；树：`1f2f31340ca690137837826683eca6336472da4d`。开始首评前工作区干净，已保存完整 [Git bundle](evidence/y-first-review/initial.bundle)、[原始补丁](evidence/y-first-review/initial.patch) 和 [哈希清单](evidence/y-first-review/artifact-manifest.json)。bundle 包含初始代码及首次实现的完整本地历史，不含 .local 数据库、密钥或运行目录。修复不得覆盖该首次版本。

评审由原编排聊天中的 Codex 按事先冻结的 [统一标准](evaluator-criteria.md) 完成，没有增加子代理。评审方检查新增/修改源码、测试、真实运行报告和产物指纹；没有把实现者自检称为独立首评，也没有重复执行已经留有完整成功证据的整套测试。

X 的 HEAD 仍为 `b49cdc741c7baad493358a8910e65386dcf81010`，工作区干净。本次评审及结果未写入 X；当前不让原编排聊天替代 Y 的独立实现聊天继续编码。

## 确定发现 Y-R01

**中等：受限退出的错误子码与已批准验收约定不一致。**

- 正式依据：[AC-2.6-02](evaluator-criteria.md) 明确要求 HTTP 409、`EXIT_REVIEW_REQUIRED`。
- 实际位置：首次版本 `backend/src/main/java/io/github/rayalways/campuseventsignup/activity/ParticipationExitService.java:104` 的 validate 分支返回 `EXIT_REQUIRES_APPROVAL`。
- 自检也采用了错误约定：`backend/src/test/java/io/github/rayalways/campuseventsignup/ParticipationExitIntegrationTests.java:58` 断言 `EXIT_REQUIRES_APPROVAL`；最终真实 MySQL 测试通过，并不能证明它符合正式 AC。
- 影响：接口消费者按已批准的精确错误码识别“需要审核退出”时，实际响应不能匹配。没有发现该分支错误释放名额或自动创建退出申请。
- 规则映射：PC-12 的共同接口/错误码约定；ADR-007 的单一接口契约。两个指标都记 1，但**同属一个根因，不是两个缺陷**。API 契约通用错误表没有逐项列出该子码，精确拼写的直接依据为正式 AC，不宣称该表存在其实没有的原文。
- 返工范围：统一服务端常量与专项测试断言为 `EXIT_REVIEW_REQUIRED`，保留 HTTP 409 及无状态变化/无成功回执断言。无需修改冻结 AC 来迁就实现。

除 Y-R01 外，本轮没有确认第二个由此次变更新增的独立缺陷。不将未来候补、退出申请、重报、取消等尚未交付流程计为当前范围的实现缺陷。

## 覆盖与实际证据

下表的“已有证据”指实现聊天真实执行、评审方核查留存报告与对应源码；不表示本评审聊天重新运行了这些测试。

| 范围 | 首评检查结果 |
|---|---|
| AC-2.6-01 | 两种成功来源、EXITED/版本/退出时点、清当前指针、保留原排序与审核信息；已有真实 HTTP/MySQL 与浏览器证据 |
| AC-2.6-02 | 截止后仍可退出、已开始/锁等待跨开始/处理中跨开始回滚有证据；受限策略错误码不符合要求，见 Y-R01 |
| AC-2.6-03 | CONFIRMED 计数释放恰好一个名额；开放期新报名、截止后拒绝、待审不自动通过及人工通过有测试 |
| AC-2.6-04 | 同/异键双页、跨开始回执重放、跨活动同键冲突、旧指针保护有测试；后续重报为夹具，不是产品功能 |
| AC-2.6-05 | 同活动根锁与 READ_COMMITTED；退出/报名并发 3 轮、每轮 2 请求；双页同/异键各 1 轮；不存在无依据的大规模性能结论 |
| AC-2.6-06 | Session 本人、发起者无代退出权、CSRF、非法字段、跨活动目标、私人 no-store 与公开 DTO 隔离有测试 |
| AC-2.6-07 | 本人最近终态、发起者历史/名单、未知结果先查询、旧页不重定向新 attempt 有证据；2.5 待审撤回片段按预先协议留待集成 |
| AC-2.6-08 | 写入失败、锁超时、最终跨开始回滚；应用和 MySQL 正常重启、旧 Session 失效后重登录、状态/时点/回执保留有证据 |
| AC-2.6-09 | 仅新增 V6 exited_at，未预建未来业务表；88→99 后端、104→114 前端回归与真实浏览器证据；撤回联动尚待 X 及集成 |

共同规则逐项核对：PC-01/02/03/04/05/08/09/11/13/14/15/16 的适用增量未见确定冲突；PC-12 有上述一个根因；PC-06 的未来候补补录、PC-07 改期与 PC-10 变更通知不在当前功能范围，不声称验收完成；PC-17 的原始失败、首评与返工如实保存，完整故事仍保持 backlog。ADR-001/002/003/005/008 的适用增量未见确定冲突；ADR-004 的取时已检查、队列/改期延后；ADR-006 通知未实施；ADR-007 记同一错误契约冲突。

可查看 [提取后的逐用例测试报告](evidence/y-first-review/test-results.json)、[前端成功日志](evidence/y-first-review/frontend-tests.txt)、[浏览器 9 项结果](evidence/y-first-review/browser-results.json)、[构建产物检查](evidence/y-first-review/jar-check.json)、[正常停机结果](evidence/y-first-review/shutdown.json) 和 [原实现记录](evidence/y-first-review/IMPLEMENTATION-RECORD.txt)。

后端最终 12 类、99 项，失败/错误/跳过均 0；其中退出专项 11 项。前端 11 文件、114 项通过。Vue build 和 Maven clean package 成功。JAR SHA-256 为 `4EF1B4F3BCFFF99653464B250F743FDCB5D7992CD681B784EE8EF5B9BC50FA13`，本轮复核文件哈希一致。真实浏览器 9 项通过、0 页面错误，正常停止应用及 MySQL 后无 8081/3307 监听。

![退出后本人结果与真实空位](evidence/y-first-review/FIRST_COME_FIRST_SERVED-exited.png)

![审核模式退出后仍待审核，不自动补录](evidence/y-first-review/APPROVAL_REQUIRED-roster.png)

![响应及查询失败时保留未知结果](evidence/y-first-review/unknown-result.png)

## 实际指标与限制

| 指标 | 当前 Y 实测 |
|---|---|
| 实现对话数 | **1（截至首评）**；用户确认同一对话中断后继续，始终 6.1 Sol / Extra High；最终值待返工结束核对 |
| 首轮通过率 | **0/1，0%**；Y-R01 需要修改 |
| 违反共同规则次数 | **1**：PC-12 |
| ADR 冲突次数 | **1**：ADR-007；与上项同一根因 |
| 返工故事数 | **1**：本轮已提出 Y-R01 返工，修复尚未发生 |

[机器可读记录](runs/y.json) 保留未发生/无法取得的数据为 null。用户回复是会话数与模型档位的证据，尚未取得原始聊天链接/完整导出，工具未自动识别模型。首条提示时间、对话往返、Token、费用和从首条提示到完成的耗时未知，不能由提交时间或测试时长推算。

实现期间曾有环境权限失败、自检发现重复编辑、后端首次全量 99 项中 1 项字段集断言失败，以及首次浏览器脚本重启等待超时；修正后的成功记录与这些失败均保留在 [实现过程记录](evidence/y-first-review/process.txt) 和 [失败摘录](evidence/y-first-review/self-check-failures.json)。它们发生在首次独立评审前，不另算首评返工。

当前仅 Y 首评，不作 X/Y 胜负或收益结论。每条件一任务、任务难度不完全相等、代码/测试残留惯例、先 Y 后 X 的熟悉和缓存效应、模型证据仅为用户报告等限制继续适用。完整 Story 2.6 done 仍须通过返工复核及与 2.5 的整合验收；主仓库的 2.5/2.6 状态不变。

## 接着执行

将 [Y 返工文本](Y-first-review-feedback.txt) 粘贴回**原来的 Y 实现聊天**，保持同目录和模型档位。完成后回原编排聊天核查；随后才用 X 目录的新聊天及原 start-X.txt 开始另一任务。不要把本报告、Y 实现或反馈放进 X。
