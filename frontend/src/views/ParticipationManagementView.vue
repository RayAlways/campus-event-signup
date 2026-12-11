<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useSession } from '../composables/useSession.js'
import { readParticipationManagement } from '../api/participationManagement.js'
import * as reviews from '../api/participationReviews.js'
import { beijingTime, activityStage, modeLabels, exitLabels, waitingLabel, closedByCancellation, historicalConfirmation } from '../activityDisplay.js'
import AppIcon from '../components/AppIcon.vue'
import ExitRequestManagement from '../components/ExitRequestManagement.vue'
import ActivityInformationEditor from '../components/ActivityInformationEditor.vue'
const props = defineProps({ id: { type: String, required: true } })
const session = useSession(), data = ref(null), loading = ref(false), failure = ref(''), view = ref('applications')
const authenticated = computed(() => session.state.status === 'authenticated' && Boolean(session.state.user))
const loginTarget = computed(() => ({ path: '/login', query: { returnTo: '/activities/' + props.id + '/participation-management' } }))
const states = { PENDING: '待审核，尚未报名成功', CONFIRMED: '报名成功', WAITLISTED: waitingLabel, REJECTED: '申请已拒绝', WITHDRAWN: '申请已撤回', EXITED: '已退出', CLOSED_ACTIVITY_CANCELLED: closedByCancellation }
const cancelled = computed(() => data.value?.activity.status === 'CANCELLED')
function participationLabel(state) {
  return cancelled.value && state === 'CONFIRMED' ? historicalConfirmation : states[state] || '状态待确认'
}
const exitReviewBusy = ref(false)
const editorKind = ref('')
const settingsNotice = ref(''), settingsFeedback = ref(null)
const selected = ref(null), reason = ref(''), command = ref(null), uncertain = ref(false), submitting = ref(false), reviewFailure = ref(''), notice = ref('')
const reasonLength = computed(() => [...reason.value.trim()].length)
const listedApplications = computed(() => {
  const applications = data.value?.applications ?? []
  return view.value === 'waitlist'
    ? applications.filter(item => item.isCurrent && item.state === 'WAITLISTED')
    : applications
})
let revision = 0, generation = 0
function active(ticket, actor, id) { return ticket === generation && authenticated.value && actor === session.state.user?.userId && id === props.id }
function resetReview() { selected.value = null; reason.value = ''; command.value = null; uncertain.value = false; reviewFailure.value = '' }
function canReview(item) { return !cancelled.value && item.isCurrent && item.state === 'PENDING' && data.value?.activity.enrollmentMode === 'APPROVAL_REQUIRED' && !data.value.activity.hasStarted }
function chooseReview(item, action) { if (submitting.value || command.value || !canReview(item)) return; resetReview(); notice.value = ''; selected.value = { attemptId: item.attemptId, version: item.version, username: item.username, nickname: item.nickname, action } }
async function submitReview() {
  if (!selected.value || submitting.value || !authenticated.value) return
  const ticket = generation, actor = session.state.user.userId, id = props.id
  submitting.value = true; reviewFailure.value = ''; notice.value = ''
  try {
    if (command.value) { const fresh = await load(); if (!active(ticket, actor, id) || !fresh || !command.value) return }
    if (!command.value && selected.value.action === 'reject' && reasonLength.value > 500) { reviewFailure.value = '拒绝理由至多500个字符。'; return }
    command.value ??= reviews.newReviewCommand(id, selected.value, reason.value)
    await reviews.reviewParticipation(command.value)
    if (!active(ticket, actor, id)) return
    resetReview()
    const fresh = await load(); if (active(ticket, actor, id) && fresh) notice.value = '已重新读取最新结果，请查看申请与名单。'
  } catch (error) {
    if (!active(ticket, actor, id)) return
    const keep = error.status !== 409 && (uncertain.value || error.uncertain || error.status >= 500)
    uncertain.value = error.status !== 409 && (uncertain.value || Boolean(error.uncertain))
    if (!keep) { command.value = null; if ([401, 403, 404, 409].includes(error.status)) { selected.value = null; reason.value = '' } }
    reviewFailure.value = error.message || '审核提交失败，请重新读取后重试。'
    if (error.status === 401) session.restore?.()
    await load()
  } finally { if (active(ticket, actor, id)) submitting.value = false }
}
async function load({ keepRecords = false } = {}) {
  const ticket = ++revision, actor = session.state.user?.userId
  if (!keepRecords) data.value = null
  failure.value = ''; loading.value = false
  if (!authenticated.value) return
  loading.value = true
  try {
    const result = await readParticipationManagement(props.id)
    if (ticket === revision && authenticated.value && actor === session.state.user?.userId) {
      data.value = result
      if (command.value) {
        const target = result.applications.find(item => item.attemptId === command.value.attemptId)
        if (!target || !target.isCurrent || target.state !== 'PENDING') { resetReview(); notice.value = '申请状态已变化，已显示最新记录。' }
      }
      return result
    }
  } catch (error) {
    if (ticket !== revision || actor !== session.state.user?.userId) return
    data.value = null
    failure.value = error.status === 401 ? '登录已失效，请重新登录后查看。' : error.status === 403 ? '你没有权限查看这场活动的申请与名单。'
      : error.status === 404 ? '活动不存在或不可见。' : error.code === 'ACTIVITY_NOT_PUBLISHED' ? '活动尚未发布，暂不能查看参加管理。' : '暂时无法读取申请与名单，请稍后重试。'
    if (error.status === 401) session.restore?.()
  } finally { if (ticket === revision) loading.value = false }
  return null
}
function openSettingsEditor(kind) {
  settingsNotice.value = ''
  editorKind.value = kind
}
async function settingsSaved(changed, label) {
  editorKind.value = ''
  settingsNotice.value = changed ? label + '，通知已发给变更前的成功名单。' : '没有变更。'
  if (changed) load({ keepRecords: true })
  await nextTick()
  settingsFeedback.value?.focus()
}
watch([() => props.id, () => session.state.user?.userId ?? null, () => session.state.status], () => { ++generation; resetReview(); submitting.value = false; notice.value = ''; settingsNotice.value = ''; view.value = 'applications'; exitReviewBusy.value = false; editorKind.value = ''; load() }, { immediate: true })
onBeforeUnmount(() => { ++revision; ++generation })
</script>

<template>
  <main class="activity-page management-page">
    <nav class="breadcrumb" aria-label="页面位置"><RouterLink to="/activities">活动广场</RouterLink><span>/</span><RouterLink :to="'/activities/' + props.id">活动详情</RouterLink><span>/</span><span>参加管理</span></nav>
    <section v-if="!authenticated" class="panel empty-state"><AppIcon name="lock" :size="35" /><h1>请先登录</h1><p>申请与名单仅活动发起者可见。</p><RouterLink class="btn btn-primary" :to="loginTarget">登录后管理活动</RouterLink></section>
    <section v-else-if="loading" class="panel empty-state" role="status"><p>正在读取申请与名单…</p></section>
    <section v-else-if="failure" class="panel empty-state" role="alert"><h1>暂时无法查看参加管理</h1><p>{{ failure }}</p><button class="btn btn-secondary" type="button" @click="load">重新读取</button><button v-if="command" class="btn btn-primary" type="button" :disabled="submitting" @click="submitReview">重试原审核</button></section>
    <template v-else-if="data">
      <header class="management-heading">
        <div><p class="eyebrow">活动参加管理</p><h1>{{ data.activity.title }}</h1><p class="field-help">{{ modeLabels[data.activity.enrollmentMode] }} · {{ activityStage(data.activity) }}</p><p class="field-help">当前退出策略：{{ exitLabels[data.activity.exitPolicy] }}</p></div>
        <div class="management-actions">
        <div class="review-row-actions management-toolbar">
          <button v-if="!editorKind" class="btn btn-secondary" type="button" @click="editorKind = 'info'">{{ cancelled ? '查看信息变更' : '编辑活动信息' }}</button>
          <button v-if="!editorKind" class="btn btn-secondary" type="button" @click="openSettingsEditor('schedule')">
            {{ cancelled || data.activity.hasStarted ? '查看时间变更' : '调整活动时间' }}
          </button>
          <button v-if="!editorKind" class="btn btn-secondary" type="button" :disabled="exitReviewBusy" @click="openSettingsEditor('exitPolicy')">
            {{ data.activity.hasStarted || data.activity.status === 'CANCELLED' ? '查看退出策略变更' : '修改退出策略' }}
          </button>
          <button v-if="!editorKind" class="btn btn-secondary" type="button" :disabled="exitReviewBusy" @click="openSettingsEditor('enrollmentMode')">
            {{ data.activity.hasStarted || data.activity.status === 'CANCELLED' ? '查看报名模式变更' : '切换报名模式' }}
          </button>
          <button v-if="!editorKind" class="btn btn-secondary" type="button" @click="openSettingsEditor('capacity')">
            {{ data.activity.hasStarted || data.activity.status === 'CANCELLED' ? '查看容量变更' : '调整活动容量' }}
          </button>
          <button class="btn btn-secondary management-refresh" type="button" :disabled="submitting || exitReviewBusy" @click="load"><AppIcon name="refresh" :size="15" />刷新申请与名单</button>
        </div>
        <button v-if="!editorKind && (cancelled || !data.activity.hasStarted)" class="btn btn-secondary management-cancel" type="button"
          :disabled="submitting || exitReviewBusy || Boolean(command)" @click="openSettingsEditor('cancel')">
          {{ cancelled ? '查看取消记录' : '取消活动' }}
        </button>
        </div>
      </header>
    </template>
    <p v-if="settingsNotice" ref="settingsFeedback" class="review-notice" role="status" tabindex="-1">{{ settingsNotice }}</p>
    <ActivityInformationEditor v-if="editorKind && authenticated" :activity-id="props.id" :kind="editorKind"
      @close="editorKind = ''" @updated="load" @schedule-saved="settingsSaved($event, '活动时间已调整')"
      @exit-policy-saved="settingsSaved($event, '退出策略已修改')"
      @enrollment-mode-saved="settingsSaved($event, '报名模式已切换')"
      @capacity-saved="settingsSaved($event, '活动容量已调整')"
      @cancelled="settingsSaved($event, '活动已取消')" />
    <template v-if="authenticated && data">
      <section class="management-summary" aria-label="活动人数汇总">
        <div class="panel"><span>活动容量</span><strong data-summary="capacity">{{ data.summary.capacity }}</strong></div>
        <div class="panel"><span>{{ cancelled ? '历史成功' : '当前成功' }}</span><strong data-summary="confirmed">{{ data.summary.confirmedCount }}</strong></div>
        <div class="panel"><span>待审核</span><strong data-summary="pending">{{ data.summary.pendingCount }}</strong></div>
        <div v-if="!cancelled" class="panel"><span>剩余名额</span><strong data-summary="available">{{ data.summary.availableSeats }}</strong></div>
      </section>
      <p v-if="cancelled" class="editor-warning" role="status">活动已取消。报名、退出及相关历史仍可查看。</p>
      <p v-else-if="data.activity.hasStarted" class="editor-warning" role="status">处理已截止：活动已开始，未处理申请保留原状态。</p>
      <p v-if="notice" class="review-notice" role="status">{{ notice }}</p>
      <p v-if="reviewFailure" class="field-error" role="alert">{{ reviewFailure }}</p>
      <section v-if="selected && (!cancelled || command)" class="panel review-editor" aria-label="确认审核申请">
        <h2>{{ selected.action === 'approve' ? '确认通过申请' : '确认拒绝申请' }}</h2>
        <p>申请人：{{ selected.nickname }}（{{ selected.username }}）</p>
        <p class="field-help">本次仅处理选中的这次申请。{{ selected.action === 'approve' ? '通过后将占用一个名额。' : '拒绝后保留申请记录，不影响其他参加者。' }}</p>
        <template v-if="selected.action === 'reject'"><label class="review-reason-label" for="review-reason">拒绝理由（选填，仅本人和发起者可见）</label><textarea id="review-reason" v-model="reason" :disabled="submitting || Boolean(command)" rows="3" /><small class="field-help">{{ reasonLength }} / 500 字符</small></template>
        <p v-if="uncertain" class="editor-warning">结果尚未确认，保留原审核请求；重试前先重新读取。</p>
        <div class="review-editor-actions"><button class="btn btn-primary review-submit" type="button" :disabled="submitting || loading || (!command && selected.action === 'reject' && reasonLength > 500)" @click="submitReview">{{ submitting ? '正在核对审核结果…' : command ? '重试原审核' : selected.action === 'approve' ? '确认通过' : '确认拒绝' }}</button><button class="btn btn-quiet" type="button" :disabled="submitting || Boolean(command)" @click="resetReview">取消</button></div>
      </section>
      <section class="panel management-records">
        <div class="management-tabs" aria-label="参加管理视图">
          <button type="button" :aria-pressed="view === 'applications'" :disabled="exitReviewBusy" @click="view = 'applications'">申请记录（{{ data.applications.length }}）</button>
          <button type="button" :aria-pressed="view === 'roster'" :disabled="exitReviewBusy" @click="view = 'roster'">{{ cancelled ? '历史成功名单' : '当前成功名单' }}（{{ data.roster.length }}）</button>
          <button type="button" :aria-pressed="view === 'exitRequests'" :disabled="submitting || Boolean(command) || exitReviewBusy" @click="resetReview(); view = 'exitRequests'">退出申请</button>
          <button type="button" :aria-pressed="view === 'waitlist'" :disabled="exitReviewBusy" @click="view = 'waitlist'">候补名单（{{ data.summary.waitlistedCount }}）</button>
        </div>
        <template v-if="view === 'applications' || view === 'waitlist'">
          <p class="field-help management-note" v-if="view === 'waitlist'">按原提交时间和受理序号排列，补录成功后才占用名额。</p>
          <p class="field-help management-note" v-else>按原提交时间和受理序号排列。待审核不代表报名成功；历史记录不会计入当前人数。</p>
          <p v-if="!listedApplications.length" class="management-empty">{{ view === 'waitlist' ? '当前没有候补申请。' : '暂时没有参加申请。' }}</p>
          <table v-else class="management-table application-table"><thead><tr><th scope="col">用户名</th><th scope="col">昵称</th><th scope="col">报名状态</th><th scope="col">原提交时间（北京时间）</th><th scope="col">记录类型</th><th scope="col">操作</th></tr></thead><tbody><tr v-for="item in listedApplications" :key="item.attemptId"><td>{{ item.username }}</td><td>{{ item.nickname }}</td><td><span class="management-state" :class="{ 'is-pending': item.state === 'PENDING' }">{{ participationLabel(item.state) }}</span><small v-if="item.exitedAt" class="review-metadata">退出于 {{ beijingTime(item.exitedAt) }}</small><small v-if="item.participationReviewedAt" class="review-metadata">审核于 {{ beijingTime(item.participationReviewedAt) }}</small><small v-if="item.participationReviewReason" class="review-reason-copy">拒绝理由：{{ item.participationReviewReason }}</small></td><td>{{ beijingTime(item.submittedAt) }}</td><td>{{ item.isCurrent && !cancelled ? '当前记录' : '历史记录' }}</td><td><div v-if="canReview(item)" class="review-row-actions"><button class="btn btn-small btn-secondary review-approve" type="button" :disabled="submitting || Boolean(command) || data.summary.availableSeats < 1" @click="chooseReview(item, 'approve')">通过</button><button class="btn btn-small btn-quiet review-reject" type="button" :disabled="submitting || Boolean(command)" @click="chooseReview(item, 'reject')">拒绝</button></div><span v-else class="field-help">—</span></td></tr></tbody></table>
        </template>
        <template v-else-if="view === 'roster'"><p class="field-help management-note">{{ cancelled ? '取消前已报名成功的历史名单。' : '只列出当前报名成功、实际占用名额的参加者。' }}</p><p v-if="!data.roster.length" class="management-empty">{{ cancelled ? '取消前没有报名成功的参加者。' : '当前没有报名成功的参加者。' }}</p><table v-else class="management-table roster-table"><thead><tr><th scope="col">用户名</th><th scope="col">昵称</th><th scope="col">报名状态</th></tr></thead><tbody><tr v-for="item in data.roster" :key="item.attemptId"><td>{{ item.username }}</td><td>{{ item.nickname }}</td><td>{{ participationLabel(item.state) }}</td></tr></tbody></table></template>
        <ExitRequestManagement v-else :activity-id="props.id" :exit-policy="data.activity.exitPolicy" :cancelled="cancelled" @changed="load" @busy="exitReviewBusy = $event" />
        <p v-if="view !== 'exitRequests'" class="management-read-time">数据读取于 {{ beijingTime(data.activity.serverTime) }} · 切换视图使用本次同一份数据</p>
      </section>
    </template>
  </main>
</template>

<style scoped>
.management-actions { display: grid; justify-items: end; gap: 6px; flex-shrink: 0; max-width: 80%; }
.management-toolbar { justify-content: flex-end; }
.management-toolbar .btn, .management-cancel { width: 140px; min-height: 42px; justify-content: center; }
</style>
