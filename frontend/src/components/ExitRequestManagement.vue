<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { useSession } from '../composables/useSession.js'
import * as api from '../api/exitRequests.js'
import { beijingTime, exitClosedByDirectExit, closedByCancellation } from '../activityDisplay.js'
const props = defineProps({ activityId: { type: String, required: true }, exitPolicy: String, cancelled: Boolean })
const emit = defineEmits(['changed', 'busy'])
const session = useSession(), result = ref(null), loading = ref(false), failure = ref('')
const selected = ref(null), command = ref(null), submitting = ref(false), uncertain = ref(false), reviewFailure = ref('')
const labels = { PENDING: '退出待审核，仍报名成功', WITHDRAWN: '退出申请已撤回', APPROVED: '退出已通过，已退出活动', REJECTED: '退出申请已拒绝', CLOSED_ACTIVITY_CANCELLED: closedByCancellation, CLOSED_PARTICIPATION_ENDED: exitClosedByDirectExit }
let revision = 0, generation = 0
const active = (ticket, actor) => ticket === generation && session.state.status === 'authenticated' && actor === session.state.user?.userId
function clear() { selected.value = null; command.value = null; uncertain.value = false; reviewFailure.value = '' }
function canReview(item) { return !props.cancelled && item.isCurrent && item.hasParticipation && item.state === 'PENDING' && !result.value?.processingClosed }
function choose(item, action) {
  if (submitting.value || selected.value || command.value || !canReview(item)) return
  selected.value = { exitRequestId: item.exitRequestId, version: item.version, nickname: item.nickname, action }
}
function matches(data, target) {
  return data.items.some(item => item.exitRequestId === target.exitRequestId && item.version === target.version && item.state === 'PENDING' && item.isCurrent && item.hasParticipation)
}
async function load() {
  const ticket = ++revision, actor = session.state.user?.userId
  result.value = null; failure.value = ''; loading.value = false
  if (session.state.status !== 'authenticated' || !actor) return null
  loading.value = true
  try {
    const data = await api.readExitRequests(props.activityId)
    if (ticket !== revision || actor !== session.state.user?.userId || session.state.status !== 'authenticated') return null
    result.value = data
    return data
  } catch (error) {
    if (ticket !== revision || actor !== session.state.user?.userId) return null
    failure.value = error.status === 403 ? '你没有权限查看这场活动的退出申请。' : error.message || '暂时无法读取退出申请。'
    if (error.status === 401) session.restore?.()
  } finally { if (ticket === revision) loading.value = false }
  return null
}
async function act() {
  if (!selected.value || submitting.value || (props.cancelled && !command.value) || session.state.status !== 'authenticated') return
  const ticket = generation, actor = session.state.user?.userId, wasUncertain = uncertain.value
  submitting.value = true; reviewFailure.value = ''
  command.value ??= api.newExitReviewCommand(props.activityId, selected.value)
  try {
    const fresh = await load()
    if (!active(ticket, actor) || !fresh) return
    if (!matches(fresh, command.value) || (!wasUncertain && fresh.processingClosed)) { clear(); emit('changed'); return }
    await api.reviewExitRequest(command.value)
    if (!active(ticket, actor)) return
    clear(); await load()
    if (active(ticket, actor)) emit('changed')
  } catch (error) {
    if (!active(ticket, actor)) return
    const definite = [400, 401, 403, 404, 409].includes(error.status)
    uncertain.value = !definite && (uncertain.value || Boolean(error.uncertain) || error.status >= 500)
    if (!uncertain.value) { command.value = null; selected.value = null }
    reviewFailure.value = error.message || '审核失败，请重新查询后重试。'
    if (error.status === 401) session.restore?.()
    const fresh = await load()
    if (active(ticket, actor) && fresh && command.value && !matches(fresh, command.value)) { clear(); emit('changed') }
  } finally { if (active(ticket, actor)) submitting.value = false }
}
watch([() => props.activityId, () => session.state.user?.userId, () => session.state.status], () => {
  ++generation; clear(); submitting.value = false; load()
}, { immediate: true })
watch(() => props.cancelled, value => {
  if (!value) return
  if (!command.value) clear()
  if (!submitting.value) load()
})
watch(() => Boolean(selected.value || command.value || submitting.value), value => emit('busy', value), { immediate: true })
onBeforeUnmount(() => { ++revision; ++generation; emit('busy', false) })
</script>

<template>
  <section class="exit-request-management" aria-label="私人退出申请">
    <div class="exit-request-heading"><h2>退出申请</h2><button type="button" class="btn btn-secondary exit-requests-refresh" :disabled="loading || submitting" @click="load">刷新退出申请</button></div>
    <p class="field-help">退出理由仅申请人和本活动发起者可见。{{ props.cancelled ? '' : '退出待审核仍在名单中占位。' }}</p>
    <p v-if="loading" role="status">正在读取退出申请…</p>
    <p v-else-if="failure" class="field-error" role="alert">{{ failure }}</p>
    <p v-if="reviewFailure" class="field-error" role="alert">{{ reviewFailure }}</p>
    <section v-if="selected && (!props.cancelled || command)" class="review-editor" aria-label="确认审核退出申请">
      <h3>{{ selected.action === 'approve' ? '确认通过退出申请' : '确认拒绝退出申请' }}</h3>
      <p>申请人：{{ selected.nickname }}。{{ selected.action === 'approve' ? '通过后将移出活动名单，并释放一个名额。' : props.exitPolicy === 'FREE' ? '拒绝后保留参加资格，对方仍可直接退出。' : '拒绝后继续占用原名额，参加资格保留；对方仍可重新申请退出。' }}</p>
      <p v-if="uncertain" class="editor-warning">结果尚未确认，保留原审核请求；重试前先重新读取。</p>
      <div class="review-editor-actions"><button class="btn btn-primary exit-review-submit" type="button" :disabled="submitting || loading" @click="act">{{ submitting ? '正在核对…' : command ? '重试原退出审核' : selected.action === 'approve' ? '确认通过退出' : '确认拒绝退出' }}</button><button class="btn btn-quiet" type="button" :disabled="submitting || Boolean(command)" @click="clear">取消</button></div>
    </section>
    <template v-if="result && !loading">
      <p v-if="result.processingClosed" class="editor-warning">{{ props.cancelled ? '活动已取消，退出申请历史仍可查看。' : '活动已开始，未处理请求保留，处理已截止。' }}</p>
      <p v-if="!result.items.length" class="management-empty">当前没有退出申请记录。</p>
      <table v-else class="management-table exit-requests-table">
        <thead><tr><th>申请人</th><th>退出申请状态</th><th>退出理由</th><th>时间与记录</th><th>操作</th></tr></thead>
        <tbody><tr v-for="item in result.items" :key="item.exitRequestId">
          <td>{{ item.nickname }}<small>{{ item.username }}</small></td>
          <td>{{ labels[item.state] || '历史退出请求' }}{{ !props.cancelled && item.state === 'REJECTED' ? '，继续参加活动' : '' }}</td>
          <td class="exit-request-reason">{{ item.reason }}</td>
          <td><span>提交于 {{ beijingTime(item.submittedAt) }}</span><small v-if="item.reviewedAt">审核于 {{ beijingTime(item.reviewedAt) }}</small><small v-else-if="item.resolvedAt">处理于 {{ beijingTime(item.resolvedAt) }}</small><details><summary>记录详情</summary><small>退出申请 #{{ item.exitRequestId }} · 版本 {{ item.version }}</small><small>报名记录 #{{ item.attemptId }} · 版本 {{ item.attemptVersion }}</small></details></td>
          <td><div v-if="canReview(item)" class="review-row-actions"><button class="btn btn-small btn-secondary exit-review-approve" type="button" :disabled="submitting || Boolean(selected)" @click="choose(item, 'approve')">通过退出</button><button class="btn btn-small btn-quiet exit-review-reject" type="button" :disabled="submitting || Boolean(selected)" @click="choose(item, 'reject')">拒绝退出</button></div><span v-else class="field-help">—</span></td>
        </tr></tbody>
      </table>
    </template>
  </section>
</template>
