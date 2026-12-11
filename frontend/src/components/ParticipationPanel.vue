<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useSession } from '../composables/useSession.js'
import * as api from '../api/enrollments.js'
import * as withdrawalApi from '../api/participationWithdrawals.js'
import * as exits from '../api/participationExits.js'
import AppIcon from './AppIcon.vue'
import ExitRequestPanel from './ExitRequestPanel.vue'
import { beijingTime, waitingLabel, closedByCancellation, historicalConfirmation } from '../activityDisplay.js'
const props = defineProps({ activity: { type: Object, required: true }, availabilityFresh: { type: Boolean, default: true } })
const emit = defineEmits(['refresh'])
const session = useSession(), result = ref(null), loaded = ref(false), loading = ref(false), submitting = ref(false)
const queryError = ref(''), submitError = ref(''), uncertain = ref(false), command = ref(null)
const withdrawalCommand = ref(null), withdrawalUncertain = ref(false), withdrawalError = ref('')
const exitTarget = ref(null), exitCommand = ref(null), exitUncertain = ref(false), exitFailure = ref('')
let generation = 0, queryRevision = 0, actor = null
const authenticated = computed(() => session.state.status === 'authenticated' && Boolean(session.state.user))
const cancelled = computed(() => props.activity.status === 'CANCELLED')
const approval = computed(() => props.activity.enrollmentMode === 'APPROVAL_REQUIRED')
const originalApproval = computed(() => command.value ? JSON.parse(command.value.body).expectedEnrollmentMode === 'APPROVAL_REQUIRED' : approval.value)
const canJoin = computed(() => authenticated.value && loaded.value && result.value && !result.value.currentAttempt && (!result.value.latestAttempt || ['REJECTED', 'WITHDRAWN', 'EXITED'].includes(result.value.latestAttempt.state))
  && props.availabilityFresh && ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED'].includes(props.activity.enrollmentMode) && props.activity.registrationPhase === 'OPEN'
  && !cancelled.value && !props.activity.hasStarted && !props.activity.hasEnded && (approval.value || props.activity.availableSeats > 0))
const loginTarget = computed(() => ({ path: '/login', query: { returnTo: '/activities/' + props.activity.activityId } }))
const isWithdrawable = attempt => ['PENDING', 'WAITLISTED'].includes(attempt?.state)
const canWithdraw = computed(() => authenticated.value && loaded.value && isWithdrawable(result.value?.currentAttempt)
  && !result.value.processingClosed && props.availabilityFresh && !props.activity.hasStarted && props.activity.status !== 'CANCELLED')
const canExit = computed(() => !cancelled.value && authenticated.value && loaded.value && result.value?.canExit === true
  && result.value?.hasParticipation && result.value?.currentAttempt?.state === 'CONFIRMED')
function resetExit() { exitTarget.value = null; exitCommand.value = null; exitUncertain.value = false; exitFailure.value = '' }
function matchesExit(data) {
  return data.currentAttempt?.attemptId === exitTarget.value?.attemptId
    && data.currentAttempt?.version === exitTarget.value?.version && data.currentAttempt?.state === 'CONFIRMED'
}
function chooseExit() {
  if (!canExit.value || submitting.value || loading.value) return
  resetExit(); exitTarget.value = { ...result.value.currentAttempt }
}
function active(view) { return generation === view && session.state.user?.userId === actor }
async function loadOwn() {
  if (!authenticated.value) return null
  const view = generation, query = ++queryRevision
  loading.value = true; loaded.value = false; result.value = null; queryError.value = ''
  try {
    const data = await api.myParticipation(props.activity.activityId)
    if (!active(view) || query !== queryRevision) return null
    result.value = data; loaded.value = true
    if (exitTarget.value && (!matchesExit(data) || !data.canExit)) resetExit()
    if (data.currentAttempt) submitError.value = ''
    if (command.value && (data.currentAttempt || (data.latestAttempt?.attemptId ?? null) !== JSON.parse(command.value.body).expectedPreviousAttemptId)) { uncertain.value = false; command.value = null; submitError.value = '' }
    if (withdrawalCommand.value && (data.currentAttempt?.attemptId !== withdrawalCommand.value.attemptId
      || !isWithdrawable(data.currentAttempt) || data.currentAttempt?.version !== JSON.parse(withdrawalCommand.value.body).expectedVersion)) {
      withdrawalCommand.value = null; withdrawalUncertain.value = false; withdrawalError.value = ''
    }
    return data
  } catch (error) {
    if (active(view) && query === queryRevision) {
      queryError.value = error.status === 401 ? '登录已失效，请重新登录后确认本人结果。' : '暂时无法确认本人状态，请重新查询。'
      if (error.status === 401) session.restore?.()
    }
    return null
  } finally { if (active(view) && query === queryRevision) loading.value = false }
}
async function submitExit() {
  if (!authenticated.value || submitting.value || loading.value || !exitTarget.value) return
  const view = generation
  submitting.value = true; exitFailure.value = ''
  try {
    // Reconcile first, including before the first write from a page left open for a while.
    const fresh = await loadOwn()
    if (!active(view) || !fresh || !exitTarget.value || !matchesExit(fresh) || !fresh.canExit) return
    exitCommand.value ??= exits.newExitCommand(props.activity.activityId, exitTarget.value)
    await exits.exitParticipation(exitCommand.value)
    if (!active(view)) return
    resetExit()
    await loadOwn()
  } catch (error) {
    if (!active(view)) return
    const keep = exitUncertain.value || error.uncertain || error.status >= 500
    if ([400, 401, 403, 404, 409].includes(error.status) || !keep) exitCommand.value = null
    exitUncertain.value = Boolean(keep && ![400, 401, 403, 404, 409].includes(error.status))
    exitFailure.value = error.message || '退出提交失败，请重新查询本人结果。'
    if (error.status === 401) session.restore?.()
    await loadOwn()
  } finally {
    if (active(view)) { submitting.value = false; emit('refresh') }
  }
}
async function refreshOwn() { await loadOwn(); emit('refresh') }
async function submit() {
  if (!authenticated.value || submitting.value || loading.value || (!command.value && !canJoin.value)) return
  const view = generation; submitting.value = true; submitError.value = ''
  try {
    if (command.value || result.value?.latestAttempt) {
      command.value ??= api.newEnrollmentCommand(props.activity.activityId, props.activity.enrollmentMode, result.value?.latestAttempt?.attemptId ?? null)
      const fresh = await loadOwn()
      if (!active(view) || !fresh) return
      if (!command.value) { emit('refresh'); return }
    }
    command.value ??= api.newEnrollmentCommand(props.activity.activityId, props.activity.enrollmentMode, result.value?.latestAttempt?.attemptId ?? null)
    await api.enroll(command.value)
    if (!active(view)) return
    command.value = null; uncertain.value = false
    await loadOwn(); if (active(view)) emit('refresh')
  } catch (error) {
    if (!active(view)) return
    const keep = (uncertain.value && error.status === 403 && error.code === 'CSRF_INVALID')
      || (![400, 401, 403, 404, 409].includes(error.status) && (uncertain.value || error.uncertain || error.status >= 500))
    uncertain.value = Boolean(keep)
    if (!keep) command.value = null
    submitError.value = error.message || '提交失败，请重新查询后重试。'
    await loadOwn(); if (active(view)) emit('refresh')
  } finally { if (active(view)) submitting.value = false }
}
async function withdraw() {
  if (!authenticated.value || submitting.value || loading.value || (!withdrawalCommand.value && !canWithdraw.value)) return
  const view = generation; submitting.value = true; withdrawalError.value = ''
  try {
    if (withdrawalCommand.value) {
      const fresh = await loadOwn()
      if (!active(view) || !fresh) return
      if (!withdrawalCommand.value) { emit('refresh'); return }
    }
    withdrawalCommand.value ??= withdrawalApi.newWithdrawalCommand(props.activity.activityId, result.value.currentAttempt)
    await withdrawalApi.withdrawParticipation(withdrawalCommand.value)
    if (!active(view)) return
    withdrawalCommand.value = null; withdrawalUncertain.value = false
    await loadOwn(); if (active(view)) emit('refresh')
  } catch (error) {
    if (!active(view)) return
    const keep = error.status !== 409 && (withdrawalUncertain.value || error.uncertain || error.status >= 500)
    withdrawalUncertain.value = error.status !== 409 && (withdrawalUncertain.value || Boolean(error.uncertain) || error.status >= 500)
    if (!keep) withdrawalCommand.value = null
    withdrawalError.value = error.message || '撤回失败，请重新查询本人结果。'
    await loadOwn(); if (active(view)) emit('refresh')
  } finally { if (active(view)) submitting.value = false }
}
watch([() => props.activity.activityId, () => session.state.user?.userId ?? null], ([id, identity]) => {
  ++generation; ++queryRevision; actor = identity; result.value = null; loaded.value = false; loading.value = false; submitting.value = false
  queryError.value = ''; submitError.value = ''; uncertain.value = false; command.value = null
  withdrawalCommand.value = null; withdrawalUncertain.value = false; withdrawalError.value = ''
  resetExit()
  if (identity && authenticated.value) loadOwn()
}, { immediate: true })
watch(() => session.state.status, status => { if (status === 'authenticated' && !loaded.value && !loading.value && !submitting.value) loadOwn() })
watch(cancelled, value => { if (value && authenticated.value && !submitting.value) loadOwn() })
onBeforeUnmount(() => { ++generation; ++queryRevision })
</script>

<template>
  <section class="participation-panel" aria-label="本人报名">
    <h3>我的报名</h3>
    <template v-if="!authenticated"><p class="field-help">{{ cancelled ? '登录后可查看本人历史。' : '登录后可以报名，并查看本人的最新结果。' }}</p><RouterLink class="btn btn-primary enrollment-button" :to="loginTarget">{{ cancelled ? '登录后查看' : '登录后报名' }} <AppIcon name="arrow" :size="15" /></RouterLink></template>
    <template v-else>
      <p v-if="loading" class="field-help" role="status">正在查询本人报名状态…</p>
      <p v-else-if="cancelled && result?.currentAttempt?.state === 'CONFIRMED'" class="field-help" role="status">{{ historicalConfirmation }}，活动已取消。</p>
      <p v-else-if="result?.latestAttempt?.state === 'CLOSED_ACTIVITY_CANCELLED'" class="field-help" role="status">{{ closedByCancellation }}</p>
      <div v-else-if="result?.hasParticipation && !cancelled" class="enrollment-success" role="status"><span><AppIcon name="check" :size="16" />报名成功</span><p>已进入活动名单，以本次服务器查询为准。</p><small>退出策略：{{ result.exitPolicy === 'FREE' ? '自由退出' : '退出须发起者审核' }}</small></div>
      <div v-else-if="result?.currentAttempt?.state === 'PENDING'" class="enrollment-pending" role="status">
        <strong>{{ result.processingClosed ? '待审核，处理已截止' : '待审核，尚未报名成功' }}</strong>
        <p>{{ result.processingClosed ? '活动已开始，原申请记录保留。' : '申请已受理，审核通过后才会进入活动名单；待审核不占用名额。' }}</p>
        <small v-if="result.currentAttempt.submittedAt">提交于 {{ beijingTime(result.currentAttempt.submittedAt) }} · 受理序号 {{ result.currentAttempt.applicationSeq }}</small>
      </div>
      <div v-else-if="result?.currentAttempt?.state === 'WAITLISTED'" class="enrollment-pending" role="status">
        <strong>{{ waitingLabel }}</strong>
        <p>{{ result.processingClosed ? '活动已开始，候补处理已截止，原申请记录保留。' : '出现空位时按原申请顺序补录，候补期间不占名额。' }}</p>
        <small>提交于 {{ beijingTime(result.currentAttempt.submittedAt) }} · 受理序号 {{ result.currentAttempt.applicationSeq }}</small>
      </div>
      <p v-else-if="result?.currentAttempt" class="field-help">已有当前报名记录，请以最新查询结果为准。</p>
      <div v-else-if="result?.latestAttempt?.state === 'REJECTED'" class="enrollment-rejected" role="status"><strong>参加申请未通过</strong><p v-if="result.latestAttempt.participationReviewReason">拒绝理由：{{ result.latestAttempt.participationReviewReason }}</p><p v-else>发起者未填写拒绝理由。</p><small v-if="result.latestAttempt.participationReviewedAt">审核于 {{ beijingTime(result.latestAttempt.participationReviewedAt) }}</small></div>
      <div v-else-if="result?.latestAttempt?.state === 'WITHDRAWN'" class="enrollment-withdrawn" role="status"><strong>参加申请已撤回</strong><p>当前没有有效申请，原申请记录保留。</p><small v-if="result.latestAttempt.withdrawnAt">撤回于 {{ beijingTime(result.latestAttempt.withdrawnAt) }}</small></div>
      <div v-else-if="result?.latestAttempt?.state === 'EXITED'" class="enrollment-exited" role="status"><strong>已退出活动</strong><p>本次参加已结束，原报名记录保留。</p><small v-if="result.latestAttempt.exitedAt">退出于 {{ beijingTime(result.latestAttempt.exitedAt) }}</small></div>
      <p v-else-if="result?.latestAttempt" class="field-help">当前没有有效参加资格，原报名记录仍保留。</p>
      <p v-else-if="loaded" class="field-help">你尚未报名这场活动。</p>
      <p v-if="queryError" class="field-error" role="alert">{{ queryError }}</p>
      <p v-if="submitError" class="field-error" role="alert">{{ submitError }}</p>
      <p v-if="withdrawalError" class="field-error" role="alert">{{ withdrawalError }}</p>
      <p v-if="withdrawalUncertain" class="editor-warning">撤回结果尚未确认，保留原请求；重试前先查询本人状态。</p>
      <button v-if="withdrawalCommand || canWithdraw" class="btn btn-secondary withdrawal-button" type="button" :disabled="submitting || loading" @click="withdraw">{{ submitting ? '正在撤回…' : withdrawalCommand ? '重试原撤回' : '撤回参加申请' }}</button>
      <p v-if="uncertain" class="editor-warning">结果尚未确认，保留原请求；重试前会先查询本人状态。</p>
      <p v-if="exitFailure" class="field-error" role="alert">{{ exitFailure }}</p>
      <p v-if="exitUncertain" class="editor-warning">退出结果尚未确认，保留原请求；请重新查询本人结果。</p>
      <div v-if="exitTarget && (!cancelled || exitCommand)" class="exit-confirmation">
        <p>确认退出这次活动？退出后本次参加结束；报名仍开放时可重新申请，按新顺序受理。</p>
        <p v-if="exitTarget.pendingExitRequestId" class="field-help">直接退出会同时关闭本次待审核的退出申请。</p>
        <button class="btn btn-secondary exit-submit" type="button" :disabled="submitting || loading" @click="submitExit">{{ submitting ? '正在核对退出结果…' : exitCommand ? '重试原退出' : '确认退出活动' }}</button>
        <button class="btn btn-quiet exit-cancel" type="button" :disabled="submitting || Boolean(exitCommand)" @click="resetExit">取消</button>
      </div>
      <button v-else-if="canExit" class="btn btn-secondary exit-button" type="button" :disabled="submitting || loading" @click="chooseExit">退出活动</button>
      <p v-else-if="result?.hasParticipation && !cancelled" class="field-help">{{ result.processingClosed ? '活动已开始，不能退出。' : result.currentExitRequest ? '退出申请待审核，当前仍保留参加资格。' : result.exitPolicy !== 'FREE' ? '此活动退出须审核，不能直接退出；可在下方填写退出理由。' : '请重新查询本人结果以确认可用操作。' }}</p>
      <button v-if="command || (!cancelled && !result?.currentAttempt && (!result?.latestAttempt || ['REJECTED', 'WITHDRAWN', 'EXITED'].includes(result.latestAttempt.state) && props.activity.registrationPhase === 'OPEN') && ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED'].includes(props.activity.enrollmentMode))" class="btn btn-primary enrollment-button" type="button" :disabled="submitting || loading || (!command && !canJoin)" @click="submit">{{ submitting ? (originalApproval ? '正在提交申请…' : '正在确认报名…') : command ? (originalApproval ? '重试原申请' : '重试原报名') : result?.latestAttempt ? (approval ? '重新提交参加申请' : '重新报名') : approval ? '提交参加申请' : '报名参加' }}</button>
      <p v-if="!cancelled && loaded && result?.latestAttempt && !result.currentAttempt && !canJoin && !command" class="field-help">{{ props.activity.hasStarted ? '活动已开始，不能重新申请。' : props.activity.registrationPhase === 'CLOSED' ? '报名已截止，历史记录仍可查看。' : props.activity.registrationPhase === 'NOT_OPEN' ? '报名尚未开始。' : props.activity.enrollmentMode === 'FIRST_COME_FIRST_SERVED' && props.activity.availableSeats < 1 ? '当前名额已满，暂时无法重新报名。' : '请刷新活动和本人结果后确认是否可以重新申请。' }}</p>
      <ExitRequestPanel :activity-id="props.activity.activityId" :participation="result" :cancelled="cancelled" :ready="loaded" :busy="loading || submitting" :reload="loadOwn" @changed="emit('refresh')" />
      <template v-if="result?.canManage">
        <RouterLink class="btn btn-secondary management-entry" :to="'/activities/' + props.activity.activityId + '/participation-management'">管理申请与名单</RouterLink>
        <slot name="management" />
      </template>
      <button class="btn btn-quiet btn-small own-state-refresh" type="button" :disabled="submitting || loading" @click="refreshOwn"><AppIcon name="refresh" :size="13" />重新查询本人结果</button>
    </template>
  </section>
</template>
