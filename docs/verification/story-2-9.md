# Story 2.9：本人报名历史与重新报名

日期：2026-12-06（Asia/Shanghai）。分支 `codex/story-2-7-exit-requests`，起点 `8fc2c876c871e3f0f9e3086a6fb70ed80ac4f976`。实现及机器验证完成，状态review，连同2.7/2.8更新[PR #7](https://github.com/RayAlways/campus-event-signup/pull/7)，本次未合并main。

## 交付行为

导航新增“我的报名”，本人活动按最近报名原提交时间倒序、同刻活动数值ID倒序排列；按需展开各轮报名及其退出请求。当前资格取服务端当前指针，历史列表第一条不替代资格。参加拒绝/撤回、自由退出/退出获批、退出请求拒绝/撤回分别表达；理由只在确有权限的本人/发起者私人入口按纯文本读取。

最近参加为REJECTED/WITHDRAWN/EXITED、无当前申请且报名仍开放时，可在详情明确重报。重用唯一slot，创建新attempt ID/时间/递增序号/版本1，旧记录不变；先到先得仍需空位，审核模式仍为PENDING且满额可申请。请求必须携带本人已看到的最近expectedPreviousAttemptId，旧首次请求、新键旧前次ID不能创建额外轮次；成功原回执仍先重放，canonical中的null不变。未知重报保留原key/body，先查询再恢复，不因旧终态存在就误清原键。

新增两条会话本人GET及一个Reader/Controller；当前/最近状态、活动概要、各轮与退出理由由同一SQL快照投影，复用既有投影及报名写事务。没有新建表或迁移，V1–V9不改；活动根锁、READ_COMMITTED、数据库UTC边界和全部写/回执同事务保留。

## 正式AC与证据

| AC | 实际覆盖 |
|---|---|
| 01/02 | 本人活动列表、空集合、按需历史、当前指针独立、两级稳定排序；10轮同刻受理序号数字倒序，特意把旧行时间置前仍突出真实当前指针（明确为读取夹具）；退出理由不跨轮 |
| 03/04 | 参加被拒/撤回、两种来源自由退出/退出获批后6条真实路径重报；新ID、时间、seq、版本、同slot、旧终态保持；审核模式满额仍PENDING、直接满额失败 |
| 05/06 | 当前PENDING/CONFIRMED、退出待审/拒绝/撤回仍成功均409；缺省前次ID/过时前次ID/同键异载荷拒绝，第二轮结束后旧页0次POST，刷新后明确创建第三轮；原首次和重报回执兼容 |
| 07 | 真实重报后，旧参加通过/拒绝/撤回/自由退出、退出提交/撤回/通过/拒绝，新键不能改新一轮，原键只回原结果；当前名单和人数不按历史重复统计 |
| 08 | 匿名401，拒绝userId/actorId及筛选分页参数，其他用户/owner无跨用户历史，草稿/未知404；只读不插回执、理由纯文本/不入公共名单；账号切换忽略晚到响应 |
| 09 | 新attempt/槽位指针/回执3阶段故障整体回滚，不跳受理seq；锁超时503、锁等待/回执阶段跨截止回滚；正常应用/MySQL重启后重登，六条路径所有轮次/原因/当前指针/原始时序与新旧回执保留 |
| 10 | 回归既有1.1–2.8，保存小样本并发及真实页面/重启；[Epic2覆盖核对](../epic-2-implementation-check.md)区分已验证固定设置与待Epic3增量 |

并发实际为同前次同/异键各2请求×3轮；另有最后名额重报vs新报名2请求、跨活动同actor/key碰撞2请求。只有这些实际轮次，未替代完整NFR/A-6预算。没有新用户实际试用反馈，先前“两项符合预期”仍只用于2.5/2.6。

## 测试与评审

- 新增真实HTTP/MySQL专项12项通过；最终后端16类 **148项通过**，0失败/错误/跳过，Maven clean package成功。见[最终后端](story-2-9/backend-full-final.txt)和[结构化结果](story-2-9/backend-results.json)。
- 前端相关5文件64项通过；集中评审修补后完整16文件 **172项通过**、Vue构建通过。新增本人页面7项和重报9项，共16项。见[最终前端](story-2-9/frontend-final.txt)。
- 最终Vue构建后另执行`-DskipTests package`，逐字节核对JAR内所有前端文件与最终dist相同，不把该次打包记作后端重测；JAR未混入测试夹具，包含原9条迁移，见[jar.json](story-2-9/jar.json)。
- 一次集中独立只读评审发现1处medium：原POST未知且查询仍只见旧终态时，重试返回403 CSRF_INVALID会丢弃原键。只对“已有未知+令牌失效”保留原命令，补“未知→403→原键成功”回归；原评审者复核闭环，未发现其他确定新增缺陷，未改文件或跑测试。
- `node scripts/verify-participation-history.mjs`真实Edge六条终态来源→重报→私人历史、实际201后丢响应、未送达/失败预读后原键恢复、旧页不改目标、自然截止保留历史、正常应用/MySQL重启均通过，0页面错误。见[结果](story-2-9/browser-results.json)及[运行输出](story-2-9/browser-console.txt)。两张图已目视检查。
- 独立测试8081已正常停止，开发库8080预览恢复；所有项目、数据库、浏览器配置和临时文件留在K盘。

## 首轮失败与修正

首轮后端专项12项均在注册准备阶段失败：新故障注入夹具把所有带KeyHolder的插入当作attempt插入。收窄为实际INSERT registration_attempts后12项通过，见[首轮](story-2-9/backend-targeted-first.txt)。

前端首轮相关64项中8项失败：截止后显示了不适用的重报按钮、两项旧断言仍要求参加被拒后禁止重报、真实当前状态读取后旧报名错误未清，以及新RouterLink测试桩缺名称。按已批准语义修正界面/旧断言及桩后64项通过，未降低资格与隐私断言，见[首轮](story-2-9/frontend-targeted-first.txt)。

首次全量前端171项已通过、后端148项中1项失败：原unsupportedHistory测试仍将正确前次ID重报201视为失败。更新为明确前次ID可受理、旧EXITED保持、slot仍1；候补不插队断言保留。此后后端完整148项通过。前端在CSRF修补后独立完整172项通过，未因后端断言修正重复全量前端。见[首次全量](story-2-9/full-validation-first.txt)。冻结实验A目录及其原始指标未改。

## 页面路由补充修复

首次交付提交14e1b3559caa2a193d3ec4f3fe82be3b8a761bb0推送后，主代理检查直接GET /my/participations发现404，页面内Router跳转正常。原因是PageController的已知SPA路径未新增这一页。补上精确页面路径，保留/api/**原有JSON404；新增1项真实HTTP集成测试覆盖直接访问/刷新HTML、匿名私人API401与不存在API404，见[专项及打包](story-2-9/route-final.txt)。此处不改变报名业务或Vue源文件，沿用已通过的148项后端全量与172项前端结果，未声称149项后端再次全量运行。

真实Edge脚本补直接访问和刷新，在空记录时及正常应用/MySQL重启、重新登录后分别检查；修补后重新执行六条真实路径和正常重启。最终浏览器记录更新，首轮记录另保留为[browser-results-before-route-fix.json](story-2-9/browser-results-before-route-fix.json)。最终JAR指纹另更新。下列截图来自首次六路径运行，路由修补未改Vue页面。

## 截图与边界

![参加被拒后的新一轮与原拒绝理由](story-2-9/REJECTED-history.png)

![退出获批后重新申请，原退出请求属于旧轮](story-2-9/EXIT_REVIEW-history.png)

[manifest.json](story-2-9/manifest.json)保留原始字节SHA-256。截图账号/理由均为测试库合成数据，无Cookie/CSRF/密码。发布后变更、候补、通知及整场取消随Epic3；本批只预留CANCELLED历史查询范围，不把未来取消交错记为已测。完整NFR、原始AI聊天归档、真实使用者和课程最终复盘仍待补。

合并补记（2026-12-06）：本故事已按用户指示随PR #7合入main，merge commit120af69fafafb0ad8871c6cd0a07c88358cd5ec3，sprint-status标done；上文保留实施时事实，原始证据不改。见[合并核对](pr-7-merge.md)。
