---
title: 前后端共同接口契约
status: final
approvalDecision: D-052
approvedOn: 2026-12-04
created: 2026-12-04
sourceCommit: 07ea505ecde6c0ee48d739978136b21f7a9540f2
implementationStatus: partial-story-3-5
---

# 前后端共同接口契约

这是已由用户在 D-052 确认的共同技术契约。2026-12-05 已实现第2节会话与账号的5个端点，并完成真实HTTP/MySQL、Edge与正常重启验证；本轮另已实现第3节Story1.3的4个草稿端点；另已实现Story1.4发布及最小公开详情2个端点；公开列表及真实名额也已实现；先到先得与审核模式共用报名及本人状态2个端点已实现；发起者参加管理只读聚合已实现；发起者通过/拒绝两个写端点及本人审核结果已实现；本实验已接入Story2.5本人当前PENDING撤回及撤回时点/最近终态读取；已接入Story2.6本人FREE直接退出及退出时点读取；候补撤回随Epic3接入，本轮另接入受限退出申请提交/撤回及私人读取；已接入发起者通过/拒绝退出审核；本人历史与重报在本轮接入。Story1.2的独立评审及提交状态见对应验证记录。业务依据为[正式故事](../_bmad-output/planning-artifacts/epics.md)；涉及原故事已有的端点保持兼容。新路径、精确 DTO、版本表示和错误子码已在本轮集中确认，两端使用同一份文档，不各自发明字段。按故事先后引入端点和必要结构，不要求 Story 1.1 提前实现完整契约。

## 1. 通用约定

- 前缀 `/api`，UTF-8。JSON 为 camelCase；业务写默认 `application/json`，仅登录为 `application/x-www-form-urlencoded`。
- 所有数据库 BIGINT ID、version/configVersion/announcementVersion、applicationSeq 都传十进制字符串；无值为 null。禁止由前端转成 Number 再比较 ID。capacity 和各人数是 JSON 整数；capacity 必须为接口/存储共同可表达的正整数，不额外设置小型活动人数上限；当前DDL/DTO共同固定为1–2147483647（MySQL INT/Java Integer），超出明确400，不截断。
- 响应时间为 UTC ISO-8601、以 Z 结尾，支持微秒精度；请求须有 Z 或明确时区偏移，解析为同一 Instant 后规范化 UTC，不接受无时区本地字符串。数据库 DATETIME(6)、连接时区 UTC；界面 Asia/Shanghai。队列和时限以服务端为准。
- Session Cookie 携带凭据；开发经 Vite 同源代理。登录/退出后重新获取 CSRF。所有写接口包括注册、登录、退出须 `X-CSRF-TOKEN`；不能为联调关闭 CSRF。
- 私人读取与认证响应 `Cache-Control: no-store`。公开活动 DTO 不含完整名单、申请人身份、退出理由或私人草稿。错误不泄露密码、SQL 或他人资源细节。
- 查询无集合元素为 200 和空数组。本人无当前记录为 200 和明确的 null 状态，不将查询失败包装成空集合。
- 同一聚合响应中的当前指针、相关对象、集合与汇总须来自同一 SQL 或显式只读一致性快照；包括本人状态/历史和通知列表/未读数，不仅限管理页。READ_COMMITTED 下多次独立查询不能被当成同一快照。不同 HTTP 响应不保证同一时点，前端不能靠拼接推断名额或资格。
- 第一版无搜索/筛选/分页。公共列表先非取消、后取消；每组 `publishedAt DESC, activityId 数值 DESC`。将来分页须在完整集合排序后进行。

成功示例：

```json
{"data":{"activityId":"42","configVersion":"3"},"requestId":"example-request"}
```

错误示例：

```json
{"error":{"code":"STATE_CONFLICT","message":"状态已变化，请刷新","details":{"resourceType":"registrationAttempt","resourceId":"73"}},"requestId":"example-request"}
```

`requestId` 对每次 HTTP 请求生成，不是幂等键。错误 details 只含调用者有权读取的信息，不能借冲突结果扩大权限。

## 2. 会话与账号

| 方法与路径 | 载荷/结果 | 结果及故事 |
|---|---|---|
| GET `/auth/csrf` | data: `{token,headerName:"X-CSRF-TOKEN"}`；匿名也可取得 | 200；1.1/1.2 |
| POST `/auth/register` | `{username,nickname,password}` → User | 201，不自动登录；1.1 |
| POST `/auth/login` | 表单 username/password → User；轮换 Session | 200；1.2 |
| GET `/auth/me` | 会话本人 User；不接受 userId 参数 | 200；匿名/失效 401；1.2 |
| POST `/auth/logout` | 无业务载荷 → `{authenticated:false}`；注销当前 Session | 200；1.2 |

User：`{userId,username,nickname}`，不返回密码或散列。注册用户名去首尾空白后须匹配 `[A-Za-z0-9_]{3,32}`，按小写标准化且唯一；昵称去首尾空白后 1–32 Unicode 码点。密码不得全为空白，不裁剪、不截断；注册至少 8 码点且 UTF-8 至多 72 字节，沿用 Story 1.1。登录字段非法为 400，合法格式但凭据错误统一 401；重复用户名为 409，不要求账号操作加入活动命令回执。

Story1.2实现细节：登录只读取表单请求体中的username/password，不接受查询串凭据；成功使用框架策略轮换Session标识并清除旧CSRF，再显式保存认证上下文。User仅有以上3个字段，不返回全局角色。

退出仅支持POST并要求当前认证和CSRF；有效匿名CSRF请求返回401，缺失/伪造/旧令牌先返回403。已登录GET退出返回405且不退出。退出通过框架清理CSRF、Session、认证上下文和JSESSIONID Cookie。登录/退出后页面重新GET令牌，后续每次主动提交也重新取令牌；令牌不持久保存。

默认闲置超时明确为30m，可由CAMPUS_SESSION_TIMEOUT配置；当前内存Session在正常重启后失效，账号数据保留。测试通过仅测试作用域的Session监听器将闲置时长精确设为2秒（Tomcat配置本身以分钟计），不把测试时长带入交付JAR。

身份保护精确匹配/api/auth/me、/api/auth/logout、当前4个草稿端点、/api/activities/*/publish与/api/_test/protected-write。最后一条仅为过滤链拒绝证据预留，处理器及执行计数只存在测试源码；交付中认证并携有效CSRF请求该路径仍为404。匿名认证探针仍由Story1.1测试夹具提供，未知API仍返回JSON404。实际证据见[Story1.2](verification/story-1-2.md)。

## 3. 活动与草稿

ActivityFields：`title,description,location,capacity,enrollmentMode,exitPolicy,registrationOpensAt,registrationClosesAt,startsAt,endsAt`。报名模式和退出策略分别填写，不互相推导。标题至多 100、说明至多 5000、地点至多 200 Unicode 码点；纯文本。标题/地点去首尾空白，说明保留换行；全白视为未填，按已批准 Story 1.3/1.4 判断是否可保存或发布。草稿可全部未填，发布除可选结束外必须完整。

| 方法与路径 | 请求 | data / 故事 |
|---|---|---|
| POST `/activities/drafts` | 任意已填写 ActivityFields，可 `{}`；Idempotency-Key | Draft，201；1.3 |
| GET `/me/activity-drafts` | 无 | `{items:[DraftSummary]}`，仅本人 DRAFT；1.3 |
| GET `/activities/{activityId}/draft` | 无 | Draft，仅本人；他人/不可见 404；1.3 |
| PUT `/activities/{activityId}/draft` | 全量 ActivityFields＋expectedConfigVersion；未设置字段显式 null | Draft，200；1.3 |
| POST `/activities/{activityId}/publish` | `{expectedConfigVersion}` | PublicActivity，200；1.4 |
| GET `/activities` | 无 | `{items:[PublicActivity]}`，匿名可读；1.5/3.7 |
| GET `/activities/{activityId}` | 无 | PublicActivity；DRAFT/不存在 404，CANCELLED 仍可读；1.4/1.5/3.7 |

DraftSummary：`activityId,title,updatedAt,configVersion`；无标题时 title 为 null，页面显示“未命名草稿”占位，不把占位存为标题。Draft 含全量 ActivityFields、`activityId,status:"DRAFT",configVersion,createdAt,updatedAt`。全量 PUT 不沿用部分字段缺省语义，前端必须发送完整当前编辑模型；不伪造未设置的默认 mode/policy。

PublicActivity：ActivityFields＋`activityId,status,organizer,configVersion,publishedAt,announcement,registrationPhase,hasStarted,hasEnded,confirmedCount,availableSeats,cancellationReason,cancelledAt`。organizer 为 `{displayName}`，只公开发起者昵称作为展示名，不夹带私人账号资料。`status` 取 DRAFT/PUBLISHED/CANCELLED，但公开只返回后两种。`registrationPhase` 为 NOT_OPEN/OPEN/CLOSED/CANCELLED，CLOSED 同时尊重当前截止和持久化截止事实；DRAFT 不推导不可逆关闭。hasStarted/hasEnded 均由本次服务端时点计算；无 endsAt 时 hasEnded 为 null，而非假定已结束。

活动是否开始/结束由服务端结合 startsAt/endsAt 展示，不增加数据库 STARTED/ENDED 活动状态。可选结束未填时，不凭空推导已经结束。CANCELLED 时 `availableSeats:null`，保留 confirmedCount 表达历史人数，页面不得展示可报名或可分配名额。

发布前锁下检查报名截止仍在未来，允许报名开始已到；不能因 DRAFT 暂填过去时间产生运营截止事实。已发布活动的时间变更仅走第 7 节专用端点。

## 4. 参加、名单与本人历史

| 方法与路径 | 请求 | data / 故事 |
|---|---|---|
| POST `/activities/{activityId}/registrations` | `{expectedEnrollmentMode,expectedPreviousAttemptId}`；后者首次无历史可缺省/null | ParticipationMutation，201；2.1/2.2/2.9 |
| GET `/activities/{activityId}/my-participation` | 无，不接受他人 userId | MyParticipation；2.1 起逐步扩展 |
| GET `/activities/{activityId}/participation-management` | 无；仅本活动 owner | ParticipationManagement，同一次响应的活动/汇总/申请/成功名单；2.3/3.5 |
| POST `/activities/{activityId}/registrations/{attemptId}/approve` | `{expectedVersion}` | ParticipationMutation，200；2.4 |
| POST `/activities/{activityId}/registrations/{attemptId}/reject` | `{expectedVersion,reason?}` | ParticipationMutation，200；2.4 |
| POST `/activities/{activityId}/registrations/{attemptId}/withdraw` | `{expectedVersion}` | ParticipationMutation，200；2.5/3.5 |
| POST `/activities/{activityId}/registrations/{attemptId}/exit` | `{expectedVersion}` | ParticipationMutation，200；2.6/3.4/3.5 |
| GET `/my/participations` | 无 | `{items:[MyActivityParticipation]}`，活动分组；2.9 |
| GET `/activities/{activityId}/my-participation/history` | 无 | `{items:[AttemptHistory],currentAttemptId}`；2.9 |

报名模式：`FIRST_COME_FIRST_SERVED | APPROVAL_REQUIRED`；退出策略：`FREE | APPROVAL_REQUIRED`。请求的 expectedEnrollmentMode 是页面操作意图，不授权客户端指定实际状态；与锁下当前模式不同返回 409。expectedPreviousAttemptId 必须匹配本人最近一次允许的终态；有历史却按首次请求提交时拒绝新执行。成功原回执仍优先重放。

Attempt：`attemptId,activityId,state,submittedAt,applicationSeq,version,pendingExitRequestId,participationReviewedAt,participationReviewReason,withdrawnAt,exitedAt`。状态仅为 PENDING/WAITLISTED/CONFIRMED/REJECTED/WITHDRAWN/EXITED/CLOSED_ACTIVITY_CANCELLED。`isCurrent` 与 `hasParticipation` 由服务端额外投影：待审/候补可为当前但尚未成功；退出待审仍 CONFIRMED；活动取消后的 CONFIRMED 历史不能据此恢复参加资格。Story 2.5 增量 `withdrawnAt` 为数据库 UTC 撤回时点，未撤回为 null；不改原 submittedAt/applicationSeq。新结果与本人/管理投影均提供此字段，旧成功回执仍原样重放，不补写历史响应。

Story 2.5 当前只接受本人当前 PENDING 撤回：JSON 严格仅 `{expectedVersion:"正十进制字符串"}`，必须带 Idempotency-Key，不接受理由、身份、状态、处理时点或查询参数。成功 200 的 ParticipationMutation 为 WITHDRAWN/version+1/isCurrent:false/hasParticipation:false/exitRequest:null，当前指针清除；本人 GET 返回 currentAttempt:null 和 latestAttempt 的 WITHDRAWN/withdrawnAt。报名截止后开始前仍可撤回，与退出策略无关。开始时及以后新执行为 409 WITHDRAWAL_CLOSED，状态/版本/指针冲突为 409 STATE_CONFLICT；不可见活动或非本人/错误活动目标为 404，发起者没有代撤回权。权限后原成功回执优先重放，异载荷/目标键冲突为 409 IDEMPOTENCY_CONFLICT，锁/数据库故障回滚并返回 503 RETRYABLE_FAILURE。WAITLISTED 撤回在 Epic 3 真实候补接入时扩展，完整业务规则保留。

Story 2.6 增量：Attempt/管理历史另含 exitedAt，未实际退出为 null；withdrawnAt 仅表示未入名单申请的撤回，不混用两个时点。本人 canExit 由同一数据库快照的当前 CONFIRMED、FREE 与 read_time<startsAt 派生，不能取代写命令锁下校验。POST exit 仅 expectedVersion/Idempotency-Key，成功 EXITED/version+1/清当前指针，释放一次名额；截止后开始前仍可操作。受限策略返回409 EXIT_REVIEW_REQUIRED，开始后409 EXIT_CLOSED，状态/版本/指针冲突409 STATE_CONFLICT；不创建退出请求。旧成功回执仍在权限后优先重放，随后GET当前结果。

MyParticipation：`{activityId,exitPolicy,canManage,canExit,currentAttempt,latestAttempt,currentExitRequest,latestExitRequest,hasParticipation,processingClosed}`。currentAttempt 为当前指针记录或 null；latestAttempt 是最近一轮，即便终态也可显示结果。currentExitRequest 为当前 attempt 上仍有效待审请求；latestExitRequest 与所属 attempt 明确关联，不能拿旧一轮请求遮盖新状态。无任何本人历史时这些对象均为 null。`processingClosed` 指活动已开始或已取消，页面提示未处理的申请不再处理；不自动改成批准/退出。

ParticipationMutation：`{activityId,attempt,exitRequest,hasParticipation}`；exitRequest 无当次相关请求则 null。这是该命令生效时的结果快照，重放后页面须重新读 MyParticipation，不能把旧响应当成最新状态。

ManagedAttempt：Attempt＋`username,nickname,isCurrent,exitRequest`（审核时间/理由沿用Attempt）；私人审核理由只在确有权限的管理/本人投影出现。RosterEntry 至少含 `attemptId,username,nickname,state,version,exitRequest`，仅当前 CONFIRMED 入名单，含退出待审；取消后的名单按历史标记展示。

ParticipationSummary：`{capacity,confirmedCount,pendingCount,waitlistedCount,availableSeats}`；集合与各人数来自同一 SQL 快照；退出请求 PENDING 不累加到参加 pendingCount。管理列表按 submittedAt/applicationSeq 升序；本人各次参加历史严格按 submittedAt DESC、applicationSeq 数值 DESC，最近在前；退出请求按其提交时间、请求 ID 数值倒序。“我的报名”活动分组沿用最近本人记录的服务端顺序，不在客户端重排候补。

ParticipationManagement：`{activity,summary,applications,roster}`，activity 含管理页所需的基本公开字段和配置版本，applications 为 ManagedAttempt 集合，roster 为 RosterEntry 集合。严格保留 D-025 已确认的聚合路径；两种页面视图使用同一响应，不能改成独立请求申请/名单再拼接。实现用同一 SQL 或显式只读一致性快照形成整份响应，不能在 READ_COMMITTED 下用不同时刻的多条查询拼出“同一快照”；集合与汇总必须对应。不存在/草稿等不可用对象的响应沿用 Story 2.3 边界，不开放匿名管理入口。

MyActivityParticipation：`{activity,myParticipation,latestSubmittedAt}`。activity 为活动标题、时间、模式/退出策略、取消标记及详情入口所需的 PublicActivity 摘要；myParticipation 使用本节已定义的本人状态投影。latestSubmittedAt 取本人最近一次参加尝试的原 submittedAt，不取退出/编辑的更新时间；分组按此时间倒序，同刻按 activityId 数值倒序，严格沿用 D-031。

AttemptHistory：`{attempt,isCurrent,participationReviewedAt,participationReviewReason,endedAt,exitRequests}`。attempt 为本轮 Attempt；参加被拒理由和审核处理时间仅本人/owner 可读，无理由或未人工审核时为 null。endedAt 为本轮撤回、实际退出或因取消关闭时点，未终结为 null，不将成功历史上的整场取消改写成主动退出。exitRequests 为明确属于本轮 attemptId 的完整退出请求历史，包含理由、状态、提交及 resolvedAt；不能把不同轮次合并成一条“最近退出”。各对象的时间、结果及当前标记由服务端投影，当前资格不得由历史第一行猜测。

参加拒绝 reason 选填、去首尾空白后至多 500 码点，空白按未提供；不能用拒绝参加移除 CONFIRMED。本人撤回待审/候补无需理由和审批，可在截止后开始前执行；自由退出实际按锁下策略判断。普通先到先得满额失败不会自动建立 WAITLISTED。

Story 3.5 接入 `WAITLISTED` 迁移及撤回。本人撤回端点沿用同一载荷、撤回历史与版本规则。管理聚合按原提交时间及数值受理序号提供有效候补行和 `waitlistedCount`，完整队列在发起者私人视图展示。自由退出及退出获批释放名额时，先到先得模式在同事务按序补录，含关闭旧待审退出请求的直退路径。报名截止后仍可处理旧候补。

Story2.9增量：两条本人GET均仅取会话，拒绝全部查询参数，private/no-store；列表为{items:[MyActivityParticipation]}，history为{activityId,currentAttemptId,items:[AttemptHistory]}。集合、当前/最近资格与理由关联在同一SQL快照读取；列表按最近报名原submittedAt DESC、活动数值ID DESC，历史按submittedAt DESC/applicationSeq数值DESC，退出请求按submittedAt DESC/数值ID DESC。没有记录200空集合，不可见活动404。历史endedAt在WITHDRAWN取withdrawnAt、EXITED取exitedAt，其余当前阶段null；REJECTED的处理时点另显participationReviewedAt。
重报复用POST：current为空、最近为REJECTED/WITHDRAWN/EXITED且expectedPreviousAttemptId匹配才创建新attempt；无历史必须缺省/null，有历史却缺省/null或旧前次ID为409 STATE_CONFLICT。当前有效申请仍409 ALREADY_PARTICIPATING，退出请求被拒/撤回不改变参加资格。重新使用唯一slot、新ID/原始时间/新递增seq/版本1；原摘要canonical中的null保持兼容，原成功回执优先于新前次/时限检查。当前模式、名额、开放/截止/开始及持久关闭沿用原裁决。旧操作仍按目标/版本/当前指针校验，不能修改后来的参加。当前不新增表或迁移，V1–V9不变，未来取消读取和终结语义在Epic3与取消入口同批验证。

## 5. 退出请求

| 方法与路径 | 请求 | data / 故事 |
|---|---|---|
| POST `/activities/{activityId}/registrations/{attemptId}/exit-requests` | `{expectedVersion,reason}`；version 是参加尝试版本 | ParticipationMutation，201；2.7 |
| GET `/activities/{activityId}/exit-requests` | 仅 owner | `{items:[ManagedExitRequest]}`；2.7/2.8 |
| POST `/activities/{activityId}/exit-requests/{exitRequestId}/withdraw` | `{expectedVersion}`；version 是退出请求版本 | ParticipationMutation，200；2.7 |
| POST `/activities/{activityId}/exit-requests/{exitRequestId}/approve` | `{expectedVersion}`；同上 | ParticipationMutation，200；2.8 |
| POST `/activities/{activityId}/exit-requests/{exitRequestId}/reject` | `{expectedVersion}`；不新增审核理由字段 | ParticipationMutation，200；2.8 |

ExitRequest：`exitRequestId,attemptId,state,reason,version,submittedAt,resolvedAt,reviewedAt`。reason 去首尾空白后 1–500 Unicode 码点纯文本，仅本人和发起者可读。状态：PENDING/APPROVED/REJECTED/WITHDRAWN/CLOSED_ACTIVITY_CANCELLED/CLOSED_PARTICIPATION_ENDED。ManagedExitRequest 增加 username/nickname 及所属 attempt 的当前资格标记，不能把退出 PENDING 当成参加 PENDING。

提交/撤回/处理退出请求时，父 attempt 的 pendingExitRequestId、父版本及请求状态/版本同步变更；不改 CONFIRMED 人数，除非实际退出获批。拒绝后重新提交使用新 exitRequestId。既有有效待审退出请求在策略切换后保留；直接退出时同事务关闭旧请求，不能再批准它释放第二次名额。开始前有效旧请求仍可由发起者审核，不额外要求当前退出策略仍为 APPROVAL_REQUIRED。

Story2.7增量：提交退出请求只接受expectedVersion（父attempt版本）与必填reason，成功201；撤回只接受expectedVersion（退出请求版本），成功200。两者均提升父attempt版本、同步pendingExitRequestId，PENDING/WITHDRAWN不释放名额。开始后新执行409 EXIT_CLOSED，已有待审新键重复409 EXIT_REQUEST_PENDING，资格/策略/指针/版本冲突409 STATE_CONFLICT；原成功回执仍在权限后优先。本人currentExitRequest取当前attempt有效待审指针；latestExitRequest仅取当前attempt（没有当前时取最近attempt）的最新请求，按submittedAt及数值ID降序。owner GET返回{activityId,processingClosed,items}，各ManagedExitRequest另含attemptVersion、hasParticipation、isCurrent；全为同一SQL读取，其他登录用户403，未知/他人草稿404，本人草稿409 ACTIVITY_NOT_PUBLISHED，不接受查询参数。理由仅本人结果和独立owner退出申请视图可见，成功名单仍仅既有资料，不向公开DTO/名单返回理由；管理原聚合仅补真实pendingExitRequestId，exitRequest暂维持null，专用退出视图读取完整私人请求。

Story2.8增量：owner通过/拒绝仅接受退出请求的expectedVersion字符串，不接受reason、reviewerId、reviewedAt或任何状态字段。200时请求APPROVED/REJECTED、version+1、resolvedAt/reviewedAt取服务端数据库UTC处理时间，reviewer_id仅作数据库审计，不向公开或名单DTO暴露。父attempt同步version+1并清pendingExitRequestId；通过还写EXITED/exitedAt并清当前槽位，恰释放一个CONFIRMED名额；拒绝保持CONFIRMED/当前槽位，允许2.7用父新版本新建请求。已有请求在报名截止后、活动开始前仍能审核，不要求当前策略仍受限。开始后新执行409 EXIT_REVIEW_CLOSED；目标状态、指针或版本过期409 STATE_CONFLICT。身份及owner权限先于目标解析，原成功回执先于新执行时限校验；同键异命令409 IDEMPOTENCY_CONFLICT。通过后的本人结果currentAttempt/currentExitRequest为null，latestAttempt/latestExitRequest保留真实终态；拒绝退出明确区别于参加被拒。V9追加审核人/审核时间字段，V1–V8不改写。候补补录随Epic3、真实重新报名随2.9接入。

Story 3.4 增量：自由退出命令成功关闭本轮旧待审申请时，`ParticipationMutation.exitRequest` 返回该请求的 `CLOSED_PARTICIPATION_ENDED` 终态。请求版本加一，`resolvedAt` 与本次 `exitedAt` 一致，保留原理由及提交时间，`reviewedAt` 为 null。没有本次关闭的请求时，`exitRequest` 仍为 null。发起者的退出申请列表与本人历史沿用已有私人读接口。

## 6. 通知与变更历史

Story 3.1 已实现本节三个端点及第 7 节普通信息编辑端点。实现和验收证据见[验证记录](verification/story-3-1.md)。两节保留后续故事已确认的契约。

Story 3.2 已实现并通过人工复验，包含 `ANNOUNCEMENT_PUBLISHED` 和 `ANNOUNCEMENT_UPDATED`、第 7 节公告写入端点及公开活动的可空 `announcement` 字段。公告历史和通知沿用本节结构。D-063 的界面调整沿用已确认的公告契约。参见[验证记录](verification/story-3-2.md)。

| 方法与路径 | 请求 | data / 故事 |
|---|---|---|
| GET `/my/notifications` | 会话本人，无 recipientId | `{items:[Notification],unreadCount}`；3.1 |
| POST `/my/notifications/{notificationId}/read` | 无业务载荷，保留 CSRF | Notification，200；仅本人，重复已读不新增事实；3.1 |
| GET `/activities/{activityId}/changes` | 仅 owner | `{items:[ActivityChange]}`；3.1 起扩展 |

Notification：`notificationId,activityId,changeId,type,reason,createdAt,readAt,activityPath`；列表时间/数值 ID 倒序。readAt null 表未读；打开列表不自动标记，点击明确动作才标记。活动取消后仍能读取与标记；这不是活动业务写，不反向锁活动或要求活动未取消。通知已读天然幂等，不要求活动命令回执。

ActivityChange：`changeId,activityId,type,configVersion,reason,occurredAt,before,after`；不可变、owner 可读，公告版本历史通过 before/after 与 announcementVersion 留存。type 为 INFO_UPDATED/ANNOUNCEMENT_PUBLISHED/ANNOUNCEMENT_UPDATED/TIME_UPDATED/EXIT_POLICY_UPDATED/ENROLLMENT_MODE_UPDATED/CAPACITY_UPDATED/ACTIVITY_CANCELLED。这些是契约技术命名，不新增通知场景；不额外发送报名/审核结果通知。

before/after 必须按 type 使用下列同形对象，不能由两个开发者自行选择嵌套层级；每份快照为该类型列出的完整字段，不只保存零散变更键。

| type | before/after 的确切形状 |
|---|---|
| INFO_UPDATED | `{title,description,location}` |
| ANNOUNCEMENT_PUBLISHED / ANNOUNCEMENT_UPDATED | `{announcement: Announcement或null}`，Announcement 使用第7节定义 |
| TIME_UPDATED | `{registrationOpensAt,registrationClosesAt,startsAt,endsAt,admissionClosedAt}` |
| EXIT_POLICY_UPDATED | `{exitPolicy}` |
| ENROLLMENT_MODE_UPDATED | `{enrollmentMode}`；逐次申请迁移事实仍由参加模型保存 |
| CAPACITY_UPDATED | `{capacity}` |
| ACTIVITY_CANCELLED | `{status,cancellationReason,cancelledAt}` |

以下为公告变更的契约示例片段，其他 ActivityChange 公共字段仍须返回；不是实际运行记录。首次发布的 before.announcement 为 null，不能返回空字符串或空对象。

```json
{"type":"ANNOUNCEMENT_PUBLISHED","before":{"announcement":null},"after":{"announcement":{"body":"请在图书馆门口集合","announcementVersion":"1","publishedAt":"2026-12-05T02:00:00Z"}}}
```

```json
{"type":"ANNOUNCEMENT_UPDATED","before":{"announcement":{"body":"请在图书馆门口集合","announcementVersion":"1","publishedAt":"2026-12-05T02:00:00Z"}},"after":{"announcement":{"body":"集合地点改为教学楼门口","announcementVersion":"2","publishedAt":"2026-12-05T03:00:00Z"}}}
```

## 7. 发布后的活动命令

以下均 owner 权限、CSRF 与 Idempotency-Key；成功 200，返回 ActivityMutation：`{activity:PublicActivity,changed,changeId}`。有效变化 changed=true，变更说明去首尾空白后 1–500 码点，configVersion 加一；多字段普通信息编辑也只产生一条变更。无实际变化 changed=false、changeId=null，版本、业务历史和通知不变；不是一次成功业务变更。

| 方法与路径 | 载荷（均含 expectedConfigVersion） | 约束与故事 |
|---|---|---|
| PATCH `/activities/{activityId}/info` | 实际编辑的 title/description/location＋reason | 开始后仍可，取消后禁止；3.1 |
| PUT `/activities/{activityId}/announcement` | `{body,reason,expectedAnnouncementVersion}` | 首次 expectedAnnouncementVersion=null；更新为当前字符串版本；3.2 |
| PATCH `/activities/{activityId}/schedule` | 实际编辑的 registrationOpensAt/registrationClosesAt/startsAt/endsAt＋reason | 开始前，按 D-037/D-038 原边界与实际变化范围校验；3.3 |
| POST `/activities/{activityId}/exit-policy` | `{exitPolicy,reason}` | 开始前，已有请求按已确认规则保留；3.4 |
| POST `/activities/{activityId}/enrollment-mode` | `{enrollmentMode,reason}` | 开始前，同事务迁移/补录；3.5 |
| POST `/activities/{activityId}/capacity` | `{capacity,reason}` | 开始前，不小于 CONFIRMED，必要补录同事务；3.6 |
| POST `/activities/{activityId}/cancel` | `{reason}` | 开始前；不同键重复取消 409；3.7 |

PATCH 省略字段为保留当前值；只有 endsAt 可显式 null 清空；其他已发布必填字段不能设 null。时间实际变化按解析后的 Instant 比较，等价时区表示归为同一时刻。到达原 open/close 后不能再改变对应边界；未变化的旧字段不妨碍其他合法修改。所有实际新设时间须在锁后与最终复核时严格为未来，合并后满足 open＜close≤start，end 未填或＞start；跨原 start 则不允许改期。

Story 3.3 已实现并通过人工复验，包含改期命令、`TIME_UPDATED` 变更记录与原名单通知。使用已有 `registration_closed_at` 保存截止事实，历史快照中的对应字段为 `admissionClosedAt`。有效改期按原边界复核，结束时间缺省与显式 null 的语义保持不同。D-064 的界面调整沿用该契约。参见[验证记录](verification/story-3-3.md)。

Story 3.4 已实现并通过人工验收，包含退出策略命令、`EXIT_POLICY_UPDATED` 变更及原名单通知。允许 `FREE` 和 `APPROVAL_REQUIRED` 双向切换。新执行到达活动开始时返回 409 `PROCESSING_CLOSED`，报名截止后仍可切换。切换本身保留参加资格、名额及已有请求。参见[验证和人工验收记录](verification/story-3-4.md)。

Story 3.5 已实现并通过人工验收，包含报名模式命令及 `ENROLLMENT_MODE_UPDATED`。待审和候补按锁下实际模式迁移，保留原次序，每次迁移推进对象版本。通知收件人取变更前的成功名单。开始时及以后拒绝新执行并返回 409 `PROCESSING_CLOSED`。同值仍保存无变化回执。参见[验证和人工验收记录](verification/story-3-5.md)。

Story 3.6 已实现并通过人工验收，包含容量命令和 `CAPACITY_UPDATED`。新容量低于锁下实际成功人数时返回 409 `STATE_CONFLICT`。先到先得扩容复用原序补录，报名截止状态保持，活动开始时拒绝新执行并返回 409 `PROCESSING_CLOSED`。参见[验证和人工验收记录](verification/story-3-6.md)。

Story 3.7 已实现取消命令和 `ACTIVITY_CANCELLED`，并通过人工验收。已取消的活动投影提供 `cancellationReason` 和 `cancelledAt`，未取消活动沿用原字段。取消后新增命令按取消状态拒绝，原成功回执仍按规则重放。待审、候补和待审退出进入 `CLOSED_ACTIVITY_CANCELLED`，关闭的参加历史 `endedAt` 取活动的 `cancelledAt`。原成功资格只作历史，保留数据库参加指针。活动广场先按取消状态分组，再按发布时间和数值 ID 倒序返回全量。参见[验证和人工验收记录](verification/story-3-7.md)。

2026-12-10，Epic 3 的 3.1–3.7 已在累计功能分支 `codex/story-3-7-cancel-activity` 通过逐故事人工验收和整体回归。已实现范围包括本节的配置、公告及取消命令，以及前述报名、历史、通知和公开读取的联动。[最终交接与验证结果](epic-3-final-handoff.md)

公告当前对象 Announcement：`{body,announcementVersion,publishedAt}`，无公告为 null。初次为 "1"、每次有效更新加一；publishedAt 为当前版本发布时间。公告命令同时核对 expectedConfigVersion 和 expectedAnnouncementVersion，首次在锁内验证不存在；有旧公告或配置已变而版本不匹配则 409，不覆盖。公告历史保留各版正文、时间和说明；开始后允许首次发布/更新，取消后禁止。正文去首尾空白后 1–5000 Unicode 码点纯文本，沿用 PRD FR-20/D-035 和 Story 3.2，不扩大富文本能力。

若本次提交的所有修改字段均与当前值相同（包括 enrollmentMode、exitPolicy、capacity 等字段），则不迁移、不补录、不发通知。不同设置生效时，原名单快照在迁移/补录/关闭前获取；本次新补录者不追加入该次原名单。configVersion 不因报名、参加审核、退出或已读单独变化；这些变化由对象版本表达。

## 8. 版本、幂等与失败原子性

版本初始为 "1"；有效的目标对象变更加一。参加状态迁移（包括模式切换导致的迁移）须提升对应 attempt 版本；退出请求创建/关闭同步提升父 attempt 版本；退出请求自身的状态变化提升请求版本。版本不复用、不回退；新 attempt/退出请求各从初始版本开始。活动配置与公告版本是不同维度，不能互相替代。

活动命令首次请求生成客户端随机键，发送 `Idempotency-Key`；同一次操作未知结果/网络重试沿用原键和原载荷。明确刷新后提交新的意图使用新键及当前版本。键在 actor 下唯一；会话和目标权限通过后查成功回执，同键同命令返回原 HTTP 成功状态和业务 data，`Idempotency-Replayed: true` 标识重放；requestId 属于本次请求，data 仍指原操作与当时版本。

回执摘要覆盖方法、资源目标、命令类型以及规范化请求载荷（包括 expected* 控制字段），不含 Cookie、CSRF、requestId。固定字段名顺序、对象键排序、数组保持顺序、时间规范化为 UTC/微秒；只使用已约定的字段 trim 规则，密码不规范化。缺省/null 仅在语义等价的字段合并，例如首次 expectedPreviousAttemptId；改期 endsAt 缺省与 null 必须不同。前端不自行计算摘要。

禁止同键重放时自动替换为最新 expectedVersion，否则它已经是不同命令。跨活动并发同键唯一冲突时，整个新事务回滚，再在独立读取阶段按原身份与目标核对回执；不能只捕获异常后继续提交半份业务。失败不保留成功回执；回滚重试重新取锁、取时和验证时限。

无变化请求只返回 changed=false，不新增活动变更/通知或提升版本；必须保存同事务成功回执，以便相同操作稳定重放。否则后续配置变化后，同一个原无变化请求在不同实现中会分别得到原结果或新冲突。该回执不是活动变更历史，不能用它触发第二次业务处理。

## 9. 统一错误与权限次序

| HTTP | error.code | 使用边界 |
|---|---|---|
| 400 | VALIDATION_ERROR | 字段、枚举、时间格式、缺失控制参数或非法键 |
| 401 | UNAUTHENTICATED / INVALID_CREDENTIALS | 未登录/会话失效；合法格式但登录凭据错误 |
| 403 | FORBIDDEN / CSRF_INVALID | 已登录但不是 owner/participant/recipient；缺失或伪造 CSRF |
| 404 | NOT_FOUND | 不存在；私人草稿对他人不可见；嵌套资源不属于目标活动 |
| 409 | STATE_CONFLICT | 对象/配置/公告版本、模式意图、指针、前次尝试或终态不匹配 |
| 409 | CAPACITY_FULL / REGISTRATION_NOT_OPEN / REGISTRATION_CLOSED / ALREADY_PARTICIPATING / PROCESSING_CLOSED / IDEMPOTENCY_CONFLICT / USERNAME_TAKEN | 满额、报名截止、开始/取消后的禁用命令、同键异载荷、重名等；页面据子码刷新/提示 |
| 503 | RETRYABLE_FAILURE | 数据库锁超时/死锁等基础设施错误，整体回滚；原键可重试 |

检查身份、资源归属与可见性，再处理成功回执；新执行才校验当前版本、状态和适用时限。无权请求不返回目标内容/回执。CSRF 由安全过滤链校验，缺令牌可能先返回 403，不承诺一切匿名写请求都先 401。公开查询 DRAFT 返回 404；仅 owner 可用的已发布活动管理接口，对其他已登录用户返回 403。不同端点不能随意交换错误，造成资源泄露。

## 10. 共同确认与实施证据

D-052 已确认精确资源命名、DTO 与版本字符串、公告双版本、无变化回执，以及 Vue 3 组件采用 JavaScript。这些是技术落地细节，不新增业务功能。对应故事实现时仍须补充真实请求/响应、边界与回滚证据；不能提前勾选联调或验收完成。

已批准故事/AC 不因具体契约被改写；若审阅发现真实业务冲突，先记录冲突并由用户确认所需变更。接口变动需同时更新本文、调用方和验收记录。

Story1.3实施细节：Idempotency-Key为1–128个ASCII字母、数字或`._:-`，按actor唯一。草稿全量PUT额外返回changed布尔值；无变化不提升版本，仍保存成功回执。当前容量为1–2147483647；边界/回滚实测见[草稿验证](verification/story-1-3.md)。

Story1.4阶段投影（历史边界，Story1.5已扩展）：发布成功与公开详情返回ActivityFields、activityId、status、configVersion、publishedAt、organizer、registrationPhase、hasStarted、hasEnded及detailUrl（相对路径`/activities/{activityId}`）。人数及公告/取消字段在对应故事真实接入前省略，不返回模拟人数。发布只接受expectedConfigVersion，其他字段400；草稿与不存在的公开详情404。该阶段边界沿用Story1.4的最小详情AC，不声称完整PublicActivity已交付。

Story1.5阶段：列表data为{items:[PublicActivity]}，每项及详情增加serverTime（本次SQL的UTC时点）、confirmedCount、availableSeats。列表各项时间来自同一SQL；空列表只返回items:[]。阶段显示优先hasEnded、hasStarted，再registrationPhase；不依赖客户端时钟。尚未开放的公告/取消字段继续省略。registration_closed_at仅由未来写命令维护，本轮读取不写。若存量数据已超容量则明确500 INTERNAL_ERROR，不伪装正常名额或截断成0。

Story2.1阶段（历史边界，Story2.2已扩展）：POST报名只接受expectedEnrollmentMode及expectedPreviousAttemptId，首次历史为空时后者可缺省/null；本阶段只创建CONFIRMED，不开放重报/候补/审核。MyParticipation增加activityId、exitPolicy；已有6个状态字段保留，退出引用及attempt.pendingExitRequestId本阶段为null。GET不接受身份查询参数。新增409 REGISTRATION_NOT_OPEN、ALREADY_PARTICIPATING分别用于未开放及已有当前申请；已有当前记录先返回重复提示，原成功回执仍优先于新模式/时间检查。

Story2.2增量：相同POST按锁下模式创建CONFIRMED或PENDING；审核模式即使满额也受理PENDING，退出策略不影响分支。PENDING不占位、不自动通过；hasParticipation=false。本人GET保留PENDING，开始后processingClosed=true，仅派生处理截止提示。原key/body回执优先当前模式/时限，客户端随后重新GET，不以回执覆盖当前结果。无新增字段、迁移或审核写入口。

Story2.3增量（历史边界，审核字段由2.4扩展）：实现既定GET participation-management，单SQL同时读取活动、全部尝试、当前指针和CONFIRMED计数，形成聚合与稳定顺序；私人no-store。匿名401，其他登录用户访问已发布活动403，未知/他人草稿404，本人草稿409 ACTIVITY_NOT_PUBLISHED；不接受ownerId/userId等查询参数。MyParticipation增canManage布尔能力，仅当前会话为活动发起者时true，页面据此显示管理入口，不向公开DTO增加ownerId。ManagedAttempt的participationReviewReason/exitRequest及pendingExitRequestId当前为null；名单可见列仅username/nickname/state，技术元数据仅用于定位。当前不提供审核、退出或重报写端点。

Story2.4增量：既定approve/reject两个POST，200 ParticipationMutation。approve仅expectedVersion；reject另接受可选reason，Unicode去首尾空白后至多500码点，null/空白按未提供。新Attempt及ManagedAttempt补participationReviewedAt、participationReviewReason（无审核为null）；审核人仅服务端存储。本人最近终态即使无当前指针仍返回理由/时间；公开及RosterEntry不带理由。既有回执保持原快照兼容，新执行检查当前指针、PENDING、版本及当前审核模式，开始时409 REVIEW_CLOSED，报名截止不影响既有审核；满额仅拒绝通过，不阻止拒绝。原成功回执在权限和目标归属核对后优先上述新执行门槛。客户端未知结果先重读管理聚合，再原key/body重试；不得将回执当当前资格。
