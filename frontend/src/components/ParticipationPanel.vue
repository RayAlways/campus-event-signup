<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useSession } from '../composables/useSession.js'
import * as api from '../api/enrollments.js'
import AppIcon from './AppIcon.vue'
import { beijingTime } from '../activityDisplay.js'
const props = defineProps({ activity: { type: Object, required: true }, availabilityFresh: { type: Boolean, default: true } })
const emit = defineEmits(['refresh'])
const session = useSession(), result = ref(null), loaded = ref(false), loading = ref(false), submitting = ref(false)
const queryError = ref(''), submitError = ref(''), uncertain = ref(false), command = ref(null)
let generation = 0, queryRevision = 0, actor = null
const authenticated = computed(() => session.state.status === 'authenticated' && Boolean(session.state.user))
const approval = computed(() => props.activity.enrollmentMode === 'APPROVAL_REQUIRED')
const originalApproval = computed(() => command.value ? JSON.parse(command.value.body).expectedEnrollmentMode === 'APPROVAL_REQUIRED' : approval.value)
const canJoin = computed(() => authenticated.value && loaded.value && result.value && !result.value.currentAttempt && !result.value.latestAttempt
  && props.availabilityFresh && ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED'].includes(props.activity.enrollmentMode) && props.activity.registrationPhase === 'OPEN'
  && !props.activity.hasStarted && !props.activity.hasEnded && (approval.value || props.activity.availableSeats > 0))
const loginTarget = computed(() => ({ path: '/login', query: { returnTo: '/activities/' + props.activity.activityId } }))
function active(view) { return generation === view && session.state.user?.userId === actor }
async function loadOwn() {
  if (!authenticated.value) return null
  const view = generation, query = ++queryRevision
  loading.value = true; loaded.value = false; result.value = null; queryError.value = ''
  try {
    const data = await api.myParticipation(props.activity.activityId)
    if (!active(view) || query !== queryRevision) return null
    result.value = data; loaded.value = true
    if (data.currentAttempt || data.latestAttempt) { uncertain.value = false; command.value = null; submitError.value = '' }
    return data
  } catch (error) {
    if (active(view) && query === queryRevision) {
      queryError.value = error.status === 401 ? '登录已失效，请重新登录后确认本人结果。' : '暂时无法确认本人状态，请重新查询。'
      if (error.status === 401) session.restore?.()
    }
    return null
  } finally { if (active(view) && query === queryRevision) loading.value = false }
}
async function submit() {
  if (!authenticated.value || submitting.value || loading.value || (!command.value && !canJoin.value)) return
  const view = generation; submitting.value = true; submitError.value = ''
  try {
    if (command.value) {
      const fresh = await loadOwn()
      if (!active(view) || !fresh) return
      if (fresh.currentAttempt || fresh.latestAttempt) { emit('refresh'); return }
    }
    command.value ??= api.newEnrollmentCommand(props.activity.activityId, props.activity.enrollmentMode)
    await api.enroll(command.value)
    if (!active(view)) return
    command.value = null; uncertain.value = false
    await loadOwn(); if (active(view)) emit('refresh')
  } catch (error) {
    if (!active(view)) return
    const keep = error.status !== 409 && (uncertain.value || error.uncertain || error.status >= 500)
    uncertain.value = error.status !== 409 && (uncertain.value || Boolean(error.uncertain))
    if (!keep) command.value = null
    submitError.value = error.message || '提交失败，请重新查询后重试。'
    await loadOwn(); if (active(view)) emit('refresh')
  } finally { if (active(view)) submitting.value = false }
}
watch([() => props.activity.activityId, () => session.state.user?.userId ?? null], ([id, identity]) => {
  ++generation; ++queryRevision; actor = identity; result.value = null; loaded.value = false; loading.value = false; submitting.value = false
  queryError.value = ''; submitError.value = ''; uncertain.value = false; command.value = null
  if (identity && authenticated.value) loadOwn()
}, { immediate: true })
watch(() => session.state.status, status => { if (status === 'authenticated' && !loaded.value && !loading.value && !submitting.value) loadOwn() })
onBeforeUnmount(() => { ++generation; ++queryRevision })
</script>

<template>
  <section class="participation-panel" aria-label="本人报名">
    <h3>我的报名</h3>
    <template v-if="!authenticated"><p class="field-help">登录后可以报名，并查看本人的最新结果。</p><RouterLink class="btn btn-primary enrollment-button" :to="loginTarget">登录后报名 <AppIcon name="arrow" :size="15" /></RouterLink></template>
    <template v-else>
      <p v-if="loading" class="field-help" role="status">正在查询本人报名状态…</p>
      <div v-else-if="result?.hasParticipation" class="enrollment-success" role="status"><span><AppIcon name="check" :size="16" />报名成功</span><p>已进入活动名单，以本次服务器查询为准。</p><small>退出策略：{{ result.exitPolicy === 'FREE' ? '自由退出' : '退出须发起者审核' }}</small></div>
      <div v-else-if="result?.currentAttempt?.state === 'PENDING'" class="enrollment-pending" role="status">
        <strong>{{ result.processingClosed ? '待审核，处理已截止' : '待审核，尚未报名成功' }}</strong>
        <p>{{ result.processingClosed ? '活动已开始，原申请记录保留。' : '申请已受理，审核通过后才会进入活动名单；待审核不占用名额。' }}</p>
        <small v-if="result.currentAttempt.submittedAt">提交于 {{ beijingTime(result.currentAttempt.submittedAt) }} · 受理序号 {{ result.currentAttempt.applicationSeq }}</small>
      </div>
      <p v-else-if="result?.currentAttempt" class="field-help">已有当前报名记录，请以最新查询结果为准。</p>
      <div v-else-if="result?.latestAttempt?.state === 'REJECTED'" class="enrollment-rejected" role="status"><strong>参加申请未通过</strong><p v-if="result.latestAttempt.participationReviewReason">拒绝理由：{{ result.latestAttempt.participationReviewReason }}</p><p v-else>发起者未填写拒绝理由。</p><small v-if="result.latestAttempt.participationReviewedAt">审核于 {{ beijingTime(result.latestAttempt.participationReviewedAt) }}</small></div>
      <p v-else-if="result?.latestAttempt" class="field-help">当前没有有效参加资格，原报名记录仍保留。</p>
      <p v-else-if="loaded" class="field-help">你尚未报名这场活动。</p>
      <p v-if="queryError" class="field-error" role="alert">{{ queryError }}</p>
      <p v-if="submitError" class="field-error" role="alert">{{ submitError }}</p>
      <p v-if="uncertain" class="editor-warning">结果尚未确认，保留原请求；重试前会先查询本人状态。</p>
      <button v-if="command || (!result?.currentAttempt && !result?.latestAttempt && ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED'].includes(props.activity.enrollmentMode))" class="btn btn-primary enrollment-button" type="button" :disabled="submitting || loading || (!command && !canJoin)" @click="submit">{{ submitting ? (originalApproval ? '正在提交申请…' : '正在确认报名…') : command ? (originalApproval ? '重试原申请' : '重试原报名') : approval ? '提交参加申请' : '报名参加' }}</button>
      <RouterLink v-if="result?.canManage" class="btn btn-secondary management-entry" :to="'/activities/' + props.activity.activityId + '/participation-management'">管理申请与名单</RouterLink>
      <button class="btn btn-quiet btn-small own-state-refresh" type="button" :disabled="submitting || loading" @click="loadOwn"><AppIcon name="refresh" :size="13" />重新查询本人结果</button>
    </template>
  </section>
</template>
