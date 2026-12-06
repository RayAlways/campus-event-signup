# 实验 A：X 首轮评审

日期：2026-12-06（Asia/Shanghai）。结论：**首次评审通过，未发现需要返工的确定缺陷。** 本报告仅记录独立条件 X，不替代两项功能整合后的验收。

首次可评审提交为 `089c033cdce831691a43d9ce1febd7f60d33201e`，树 `2fabb077a10321f18a8e18608e17d2f3cb5fddc6`。开始评审前工作区干净，先保存[快照](evidence/x-first-review/snapshot.json)、[原始补丁](evidence/x-first-review/initial.patch)、[增量 bundle](evidence/x-first-review/initial.bundle)及[哈希清单](evidence/x-first-review/artifact-manifest.json)。X 的准备提交 b49cdc7 与公开业务基线 f4849cb 的树完全相同；评审方用临时 Git 索引实际验证，在 f4849cb 上应用原始补丁可重建相同的 2fabb077 源码树。bundle 的前置为本地准备提交，公开复现也可使用上述基线加补丁。

与 Y 使用同一原聊天中的 Codex、相同冻结标准评审，无子代理参与独立条件首评。核对源码、适用 AC、17 条共同规则、8 条 ADR、真实运行资料和产物指纹；没有把实现聊天中的自检冒充独立评审。

| 正式 AC | 实际检查 |
|---|---|
| 2.5-01/02 | 当前 PENDING 本人撤回，WITHDRAWN/版本/时点、清当前指针、原排序保留；两种退出策略及截止后仍可撤回；等于/等待跨越/处理跨越开始拒绝或整体回滚 |
| 2.5-03 | 与通过、拒绝各 2 请求×3 轮真实竞争；各轮恰好一成功、一409，最后资格/人数一致；另有审核先完成的顺序检查 |
| 2.5-04 | 同键并发及开始后重放、异载荷/目标、跨活动同键冲突整条回滚；旧尝试/原回执不能清除夹具的新指针 |
| 2.5-05 | Session 本人、CSRF、发起者无代撤回权、跨活动目标/草稿隔离、严格字段/版本、私人 no-store；公开 DTO 无私人历史 |
| 2.5-06 | 本人 current=null、latest=WITHDRAWN/withdrawnAt；管理单 SQL 聚合/人数/名单不制造占位；未知结果和409后读取真实状态 |
| 2.5-07 | 状态/指针/回执各阶段故障和锁超时回滚，原键恢复；真实 Edge 正常应用/MySQL重启、Session失效后重登、原历史/回执保留 |
| 2.5-08 | 仅 PENDING 撤回与 V6 withdrawn_at；没有实现退出、重报、候补或通知，没有将未来夹具视作产品功能 |

适用范围内未确认新增 PC/ADR 冲突。PC-06 候补优先、PC-07 改期、PC-10 变更通知及相应 ADR 的未来部分仍未验收；不因本次通过而宣称全项目规则全部实现。

## 真实验证范围与失败

[原实现记录](evidence/x-first-review/implementation-record.md)保存全部过程。首次完整后端实际为12类/100项、1项失败，原因是既有精确 Attempt 字段断言缺少 withdrawnAt；修正后 EnrollmentIntegrationTests 19项通过，最后 WithdrawalIntegrationTests 12项通过。其余初次全量阶段通过的结果保留。**没有最后再跑一次完整100项，不写成“最终全量100项通过”。**

最终前端11文件/118项通过、Vue构建成功；Maven离线打包成功但明确跳过测试。真实Edge两种退出策略的截止后撤回、实际200后丢失响应、未送达后的原键重试、管理读取与正常重启均有证据。JAR SHA-256 为 `8DD40D25FF5587EC2C4B226163F03F848A73344C3F0BDC4D8F863CC52918DB8B`，评审方核对原快照JAR与当前产物一致。

初次权限失败、字段断言失败、未知提示清理修正、首次浏览器重启输出捕获超时，均发生在独立首评前，属于自检过程。没有隐藏这些失败，也不把它们算作首评后的返工故事。最后应用/MySQL正常停止，数据保留。

资料：[测试轮次](evidence/x-first-review/test-runs.json)、[前端日志](evidence/x-first-review/frontend-tests.txt)、[竞争原始结果](evidence/x-first-review/withdrawal-races.json)、[浏览器结果](evidence/x-first-review/browser-results.json)、[停机](evidence/x-first-review/shutdown.json)、[JAR检查](evidence/x-first-review/jar-check.json)。

![截止后真实撤回](evidence/x-first-review/withdrawn-FREE.png)

![管理历史与真实待审人数](evidence/x-first-review/management-APPROVAL_REQUIRED.png)

## 指标与边界

用户确认：“1 个；本人今天完成，模型和档位始终一致”，承接原 6.1 Sol / Extra High 设置。X 最终实现聊天数1，首评1/1，规则违反0、ADR冲突0、返工故事0，见[runs/x.json](runs/x.json)。会话链接/完整导出、首条提示时间、往返数、Token和费用仍未知；不从提交或测试时长推断。

Y与X原始目录及快照不被整合操作改写。完整对照的事实和限制见[comparison.md](comparison.md)；独立条件通过后再将两项功能接入共同运行版本，集成结果另行记录。
