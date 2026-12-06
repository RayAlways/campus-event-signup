---
title: Story2.1 先到先得报名验证
created: 2026-12-05
status: merged
mergedOn: 2026-12-06
mergeCommit: 48a8ec07c30f5016d8f0f369a1ceae19d0f57066
branch: feature/2-1-first-come-enrollment
baseline: e72ad9d0377bedec91adc1870a787f7f032469b4
---

# 先到先得报名与本人结果

2026-12-06更新：本阶段已通过[PR #4](https://github.com/RayAlways/campus-event-signup/pull/4)合并main。下文保留12月5日验证时点的分支、进度及测试记录；其中“待合并”描述已由本次合并完成，不代表新的测试或冲刺评审。

已实现[实施卡](../../_bmad-output/implementation-artifacts/spec-2-1-first-come-enrollment.md)及原9组AC。复用V4现有关系，无新迁移；不添加审批、退出、重报或通知写入口。当前分支基于公开发现阶段，尚未合并main。其余15条故事、完整NFR/实验A/冲刺评审复盘仍待执行。

## 实际验证

- 一次集中独立静态评审未发现确定问题；定向检查修正后执行一次完整 `scripts/app.ps1 -Action Test`：前端9文件70项、真实HTTP/MySQL后端9类61项，零失败/错误/跳过，Vue构建和Maven clean/package通过。[测试用例及源码/JAR指纹](story-2-1/tests.json)。
- 最后一席使用10个真实注册/登录会话并发POST，运行3轮：每轮1个201、9个409 CAPACITY_FULL，落库1条CONFIRMED和1个槽位，剩余0。定向与最终套件各运行一次该配置，累计60个最后一席竞争请求；[原始结果](story-2-1/races.json)对应最终套件的30请求。MySQL/Java版本见文件，不声称已执行A-6的50请求×20轮或完整NFR-01。
- 独立测试库 `CAMPUS_VERIFY_PORT=8081 node scripts/verify-enrollment.mjs`：真实Edge创建活动（容量2），发布不自动报名，发起者手动201占1位；第二人真实POST已提交后故意中断响应，页面通过本人GET确认成功，未再次POST；第三人使用旧的1余位页面报名得到409，刷新为0且本人无资格。[浏览器结果](story-2-1/browser.json)、[已确认页面](story-2-1/confirmed.png)、[满额失败页面](story-2-1/full.png)。
- 正常重启测试应用后旧会话401；通过登录返回链接回到原活动，重新读取的报名ID、状态、原提交时间、序号、版本和本人投影完全相同。原key/body成功回执201重放且人数仍为2，活动配置版本未因报名变化。
- [交付JAR检查](story-2-1/delivery-jar.json)：前端同源打包，EnrollmentFixture/Probe及其他测试处理器未交付。没有另建干净源码副本。

## AC对应

| AC | 实际覆盖 |
|---|---|
| 01、05、06 | ownerCanManuallyJoinAndCurrentStateComesFromTheDatabaseAfterStart；Session隔离/CSRF/伪造字段；实际发起者自报名、本人GET及刷新 |
| 02 | freshRequestsRespectModeTimeVisibilityAndRejectForgedControlFields；exactOpeningIsAllowedAndClosingOrStartedInstantIsRejected；真实锁等待/回执写后跨截止回滚 |
| 03 | lastSeatTenUsersAcrossThreeRealHttpRoundsNeverOversells；fullCapacityCreatesNoFailedSlotAttemptOrReceipt；浏览器旧页面满额409 |
| 04 | samePersonRacesAndIdenticalReceiptReplaysNeverUseTwoSeats；crossActivityKeyCollisionRollsBackAllLosingObjectsAndSequence；原回执优先截止、客户端不把回执当当前资格 |
| 07 | sqlFailureAndLockTimeoutRollBackPointersAttemptsAndReceipt；lockWaitAndSlowReceiptCrossingDeadlineRollBackTheWholeCommand（探针确认已实际进入慢回执保存）；未知结果查询/原key重试的前端回归 |
| 08 | 真实正常重启/重新登录/原报名对象相等及原成功回执重放；截止/开始后仍能查询已成功事实 |
| 09 | 完整61项后端/70项前端及原发现/身份/草稿/发布回归，实际并发文件和最小结构检查 |

报名锁活动根，在READ_COMMITTED同一事务保存slot、attempt、current指针及成功回执。锁后、分配前和回执保存后独立取数据库UTC时间；应用内无外部网络调用。受理序号由锁内MAX+1分配，失败回滚后不占业务序号；数据库AUTO_INCREMENT主键可能有正常空洞，不将其当作占位。

本人聚合由单SQL读取会话用户的当前/最近尝试和退出策略；无申请为明确null。新报名只有CONFIRMED路径；有终态历史暂拒重报，已有旧候补暂拒新分配以免插队，不把保护性拒绝记为3.5队列补录已实现。未来2.9/3.5须扩展并回归。

## 真实返工与阶段限制

定向前两次因测试辅助代码无法编译：复合var声明及Browser代替actor字符串的回执计数参数，修正后11项实际通过；未把编译失败时的测试写作通过。自查将组合watch改为逐项比较，防止同一活动公开数据刷新清掉原报名key，相关前端回归通过。集中评审只读，不冒充评审代理运行测试。

页面收到成功回执后仍查询本人状态；查询失败不会显示报名成功。网络未知、原请求重试再遇CSRF失败时仍保留原key/body；重试前查询，私人查询失败时不继续POST。公开名额刷新保持组件和原请求，不以本地toast维持资格。登录返回路径只接受站内活动数字ID，拒绝外部跳转。

退出策略仅展示，没有假退出/审核按钮；本人状态的未来退出引用本阶段为null。所有截图、并发会话和SQL夹具均为独立测试库数据，非真实使用者反馈或组员验收。日志、真实数据库凭据、Cookie和CSRF仅在K盘.local。实施卡done、故事review，无defer；不自动合并main。
