<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useSession } from '../composables/useSession.js'
import { readMyParticipations, readParticipationHistory } from '../api/participationHistory.js'
import { beijingTime, modeLabels, activityStage, exitLabels, exitClosedByDirectExit, waitingLabel, closedByCancellation, historicalConfirmation } from '../activityDisplay.js'
import AppIcon from '../components/AppIcon.vue'
const session = useSession(), items = ref(null), loading = ref(false), failure = ref(''), histories = ref({})
const names = { PENDING: '待审核，尚未报名成功', CONFIRMED: '报名成功', REJECTED: '参加申请已拒绝', WITHDRAWN: '参加申请已撤回', EXITED: '已退出活动', WAITLISTED: waitingLabel, CLOSED_ACTIVITY_CANCELLED: closedByCancellation }
const exitNames = { PENDING: '退出待审核，仍参加活动', APPROVED: '退出已获批', REJECTED: '退出申请已拒绝', WITHDRAWN: '退出申请已撤回', CLOSED_ACTIVITY_CANCELLED: closedByCancellation, CLOSED_PARTICIPATION_ENDED: exitClosedByDirectExit }
function participationLabel(item, state) {
  return item.activity.status === 'CANCELLED' && state === 'CONFIRMED' ? historicalConfirmation : names[state]
}
function exitLabel(item, state) {
  const label = exitNames[state] || state
  return item.activity.status !== 'CANCELLED' && ['REJECTED', 'WITHDRAWN'].includes(state)
    ? label + '，参加资格保留' : label
}
let generation = 0, revision = 0
const valid = (ticket, actor) => ticket === generation && session.state.status === 'authenticated' && actor === session.state.user?.userId
async function load() {
  const ticket = generation, request = ++revision, actor = session.state.user?.userId
  items.value = null; histories.value = {}; failure.value = ''; loading.value = false
  if (session.state.status !== 'authenticated' || !actor) return
  loading.value = true
  try {
    const data = await readMyParticipations()
    if (valid(ticket, actor) && request === revision) items.value = data.items
  } catch (error) {
    if (!valid(ticket, actor) || request !== revision) return
    failure.value = error.status === 401 ? '登录已失效，请重新登录后查看。' : '暂时无法读取本人报名记录，请重试。'
    if (error.status === 401) session.restore?.()
  } finally { if (valid(ticket, actor) && request === revision) loading.value = false }
}
async function expand(id) {
  const existing = histories.value[id]
  if (existing?.loading) return
  if (existing?.data && existing.open) { existing.open = false; return }
  const ticket = generation, actor = session.state.user?.userId
  const state = { open: true, loading: true, failure: '', data: null }
  histories.value[id] = state
  const entry = histories.value[id]
  try {
    const data = await readParticipationHistory(id)
    if (valid(ticket, actor) && histories.value[id] === entry) entry.data = data
  } catch (error) {
    if (!valid(ticket, actor) || histories.value[id] !== entry) return
    entry.failure = error.status === 401 ? '登录已失效，请重新登录。' : '历史记录读取失败，请重试。'
    if (error.status === 401) session.restore?.()
  } finally { if (valid(ticket, actor) && histories.value[id] === entry) entry.loading = false }
}
function overview(item) {
  const data = histories.value[item.activity.activityId]?.data
  if (!data) return item.myParticipation
  const current = data.items.find(row => row.attempt.attemptId === data.currentAttemptId)
  return { ...item.myParticipation, currentAttempt: current?.attempt ?? null, latestAttempt: data.items[0]?.attempt ?? null,
    currentExitRequest: current?.exitRequests.find(q => q.exitRequestId === current.attempt.pendingExitRequestId && q.state === 'PENDING') ?? null }
}
function currentLabel(item) {
  if (item.activity.status === 'CANCELLED') return '活动已取消，无当前参加资格'
  const own = overview(item)
  if (!own.currentAttempt) return '当前无有效申请'
  if (own.currentAttempt.state === 'CONFIRMED' && own.currentExitRequest) return '报名成功，退出待审核'
  return names[own.currentAttempt.state] || '请查询最新状态'
}
function attemptLabel(item, entry) {
  if (entry.attempt.state === 'EXITED') return entry.exitRequests.some(q => q.state === 'APPROVED') ? '退出获批，已退出活动' : '已自由退出活动'
  return participationLabel(item, entry.attempt.state) || entry.attempt.state
}
function reapplyLink(item) {
  const own = overview(item), activity = item.activity
  return !own.currentAttempt && ['REJECTED', 'WITHDRAWN', 'EXITED'].includes(own.latestAttempt?.state)
    && activity.registrationPhase === 'OPEN' && !activity.hasStarted && (activity.enrollmentMode === 'APPROVAL_REQUIRED' || activity.availableSeats > 0)
}
watch([() => session.state.status, () => session.state.user?.userId], () => { ++generation; load() }, { immediate: true })
onBeforeUnmount(() => { ++generation; ++revision })
</script>

<template>
  <main class="activity-page my-participations-page">
    <nav class="breadcrumb" aria-label="页面位置"><RouterLink to="/activities">活动广场</RouterLink><span>/</span><span>我的报名</span></nav>
    <header class="management-heading"><div><p class="eyebrow">我的活动记录</p><h1>我的报名</h1><p class="field-help">当前资格与过往记录分别展示，最近申请的活动排在前面。</p></div><button v-if="session.state.status === 'authenticated'" class="btn btn-secondary my-participations-refresh" :disabled="loading" @click="load"><AppIcon name="refresh" :size="15" />刷新全部记录</button></header>
    <section v-if="session.state.status !== 'authenticated'" class="panel empty-state"><h2>请先登录</h2><p>报名历史仅本人可见。</p><RouterLink class="btn btn-primary" :to="{ path: '/login', query: { returnTo: '/my/participations' } }">登录后查看</RouterLink></section>
    <section v-else-if="loading" class="panel empty-state" role="status">正在读取本人报名记录…</section>
    <section v-else-if="failure" class="panel empty-state" role="alert"><p>{{ failure }}</p><button class="btn btn-secondary" @click="load">重新读取</button></section>
    <section v-else-if="items && !items.length" class="panel empty-state my-participations-empty"><AppIcon name="calendar" :size="36" /><h2>还没有报名记录</h2><p>报名或提交参加申请后，会在这里保留记录。</p><RouterLink class="btn btn-primary" to="/activities">去活动广场看看</RouterLink></section>
    <div v-else-if="items" class="participation-records">
      <article v-for="item in items" :key="item.activity.activityId" class="panel participation-record" :data-activity-id="item.activity.activityId">
        <header class="participation-record-header"><div><span class="status-badge">{{ modeLabels[item.activity.enrollmentMode] }} · {{ activityStage(item.activity) }}</span><h2><RouterLink :to="'/activities/' + item.activity.activityId">{{ item.activity.title }}</RouterLink></h2><p class="field-help">活动开始 {{ beijingTime(item.activity.startsAt) }} · {{ item.activity.location }}</p></div><RouterLink class="btn btn-secondary history-detail-link" :to="'/activities/' + item.activity.activityId">{{ item.activity.status === 'CANCELLED' ? '查看活动详情' : reapplyLink(item) ? '查看活动并重新申请' : '查看活动与操作' }}</RouterLink></header>
        <div class="participation-record-summary"><div><small>当前资格</small><strong class="history-current-status">{{ currentLabel(item) }}</strong></div><div><small>最近一次结果</small><strong>{{ participationLabel(item, overview(item).latestAttempt?.state) || '暂无记录' }}</strong></div><div><small>最近一次报名提交</small><span>{{ beijingTime(overview(item).latestAttempt?.submittedAt || item.latestSubmittedAt) }}</span></div></div>
        <p v-if="exitLabels[item.activity.exitPolicy]" class="field-help">当前退出策略：{{ exitLabels[item.activity.exitPolicy] }}</p>
        <button type="button" class="btn btn-quiet history-toggle" :disabled="histories[item.activity.activityId]?.loading" :aria-expanded="Boolean(histories[item.activity.activityId]?.open)" @click="expand(item.activity.activityId)">{{ histories[item.activity.activityId]?.loading ? '正在读取历史…' : histories[item.activity.activityId]?.open ? '收起报名历史' : '查看报名历史' }}</button>
        <section v-if="histories[item.activity.activityId]?.open" class="attempt-history" aria-label="本活动报名历史">
          <p v-if="histories[item.activity.activityId].failure" class="field-error" role="alert">{{ histories[item.activity.activityId].failure }}<button class="btn btn-quiet history-retry" @click="expand(item.activity.activityId)">重试历史查询</button></p>
          <template v-else-if="histories[item.activity.activityId].data">
            <p v-if="!histories[item.activity.activityId].data.items.length" class="field-help">本活动暂无本人报名历史。</p>
            <article v-for="entry in histories[item.activity.activityId].data.items" :key="entry.attempt.attemptId" class="attempt-history-entry" :data-attempt-id="entry.attempt.attemptId">
              <div class="attempt-history-title"><h3>{{ attemptLabel(item, entry) }}</h3><span v-if="item.activity.status !== 'CANCELLED' && entry.attempt.attemptId === histories[item.activity.activityId].data.currentAttemptId" class="status-badge">当前有效记录</span><span v-else class="field-help">历史记录</span></div>
              <p>提交于 {{ beijingTime(entry.attempt.submittedAt) }}<small class="field-help"> · 记录 #{{ entry.attempt.attemptId }} · 受理序号 {{ entry.attempt.applicationSeq }}</small></p>
              <p v-if="entry.participationReviewedAt" class="field-help">参加审核于 {{ beijingTime(entry.participationReviewedAt) }}</p><p v-if="entry.participationReviewReason" class="history-private-reason">参加拒绝理由：{{ entry.participationReviewReason }}</p>
              <p v-if="entry.endedAt" class="field-help">{{ entry.attempt.state === 'WITHDRAWN' ? '撤回于' : '退出于' }} {{ beijingTime(entry.endedAt) }}</p>
              <ul v-if="entry.exitRequests.length" class="exit-history-list"><li v-for="request in entry.exitRequests" :key="request.exitRequestId"><strong>{{ exitLabel(item, request.state) }}</strong><p class="history-private-reason">退出理由：{{ request.reason }}</p><small>提交于 {{ beijingTime(request.submittedAt) }}<span v-if="request.resolvedAt"> · {{ request.reviewedAt ? '审核于' : '处理于' }} {{ beijingTime(request.reviewedAt || request.resolvedAt) }}</span></small></li></ul>
            </article>
          </template>
        </section>
      </article>
    </div>
  </main>
</template>
