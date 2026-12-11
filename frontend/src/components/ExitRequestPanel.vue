<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useSession } from '../composables/useSession.js'
import * as api from '../api/exitRequests.js'
import { beijingTime, exitClosedByDirectExit, closedByCancellation } from '../activityDisplay.js'
const props = defineProps({
  cancelled: Boolean,
  activityId: { type: String, required: true }, participation: { type: Object, default: null },
  ready: Boolean, busy: Boolean, reload: { type: Function, required: true },
})
const emit = defineEmits(['changed'])
const session = useSession()
const reason = ref(''), command = ref(null), submitting = ref(false), uncertain = ref(false), failure = ref('')
let generation = 0
const pending = computed(() => props.ready ? props.participation?.currentExitRequest : null)
const latest = computed(() => props.ready ? props.participation?.latestExitRequest : null)
const canCreate = computed(() => props.ready && props.participation?.hasParticipation
  && props.participation.currentAttempt?.state === 'CONFIRMED' && props.participation.exitPolicy === 'APPROVAL_REQUIRED'
  && !props.participation.processingClosed && !pending.value)
const visible = computed(() => Boolean(command.value || pending.value || latest.value || (props.ready && props.participation?.hasParticipation && props.participation.exitPolicy === 'APPROVAL_REQUIRED')))
const active = ticket => ticket === generation && session.state.status === 'authenticated'
const matches = (data, cmd) => data.hasParticipation && data.currentAttempt?.state === 'CONFIRMED'
  && data.currentAttempt?.attemptId === cmd.attemptId && (cmd.withdraw
    ? data.currentExitRequest?.exitRequestId === cmd.exitRequestId && data.currentExitRequest?.state === 'PENDING' && data.currentExitRequest?.version === cmd.version
    : data.currentAttempt?.version === cmd.version && !data.currentExitRequest)
function clear() { command.value = null; uncertain.value = false; failure.value = '' }
function reconcile(data) {
  if (data && command.value && !matches(data, command.value)) { clear(); reason.value = '' }
}
watch(() => [props.ready, props.participation], () => { if (props.ready) reconcile(props.participation) })
watch([() => props.activityId, () => session.state.user?.userId], () => {
  ++generation; clear(); reason.value = ''; submitting.value = false
})
onBeforeUnmount(() => { ++generation })
async function act(withdraw) {
  if (submitting.value || props.busy || session.state.status !== 'authenticated') return
  if (!command.value && (withdraw ? !pending.value || props.participation.processingClosed : !canCreate.value)) return
  const ticket = generation
  submitting.value = true; failure.value = ''
  const wasUncertain = uncertain.value
  command.value ??= api.newExitRequestCommand(props.activityId, withdraw ? pending.value : props.participation.currentAttempt, reason.value, withdraw)
  try {
    const fresh = await props.reload()
    if (!active(ticket) || !fresh) return
    reconcile(fresh)
    if (!command.value) return
    if (!wasUncertain && (fresh.processingClosed || (!command.value.withdraw && fresh.exitPolicy !== 'APPROVAL_REQUIRED'))) {
      clear(); return
    }
    await api.changeExitRequest(command.value)
    if (!active(ticket)) return
    clear(); reason.value = ''
    await props.reload()
    if (active(ticket)) emit('changed')
  } catch (error) {
    if (!active(ticket)) return
    const definite = [400, 401, 403, 404, 409].includes(error.status)
    uncertain.value = !definite && (uncertain.value || Boolean(error.uncertain) || error.status >= 500)
    if (!uncertain.value) command.value = null
    failure.value = error.fields?.reason || error.message || '退出申请操作失败，请重新查询。'
    if (error.status === 401) session.restore?.()
    await props.reload()
    if (active(ticket)) emit('changed')
  } finally { if (active(ticket)) submitting.value = false }
}
</script>

<template>
  <section v-if="visible" class="exit-request-panel" aria-label="本人退出申请">
    <h4>退出申请</h4>
    <template v-if="props.ready">
      <div v-if="pending" class="exit-request-current" role="status">
        <strong>报名成功，退出待审核</strong>
        <p>{{ props.participation.canExit ? '仍在活动名单中并占用名额。直接退出会关闭这条申请。' : '仍在活动名单中并占用名额，审核通过后才退出。' }}</p>
        <p class="exit-request-reason">{{ pending.reason }}</p>
        <small>提交于 {{ beijingTime(pending.submittedAt) }}</small>
      </div>
      <div v-else-if="latest" class="exit-request-last" role="status">
        <strong>{{ ({ WITHDRAWN: props.cancelled ? '退出申请已撤回' : '退出申请已撤回，报名仍然有效', APPROVED: '退出申请已通过，已退出活动', REJECTED: props.cancelled ? '退出申请已拒绝' : '退出申请已拒绝，报名仍然有效', CLOSED_ACTIVITY_CANCELLED: closedByCancellation, CLOSED_PARTICIPATION_ENDED: exitClosedByDirectExit })[latest.state] || '退出申请记录' }}</strong>
        <p class="exit-request-reason">{{ latest.reason }}</p>
        <small v-if="latest.reviewedAt">审核于 {{ beijingTime(latest.reviewedAt) }}</small><small v-else-if="latest.resolvedAt">处理于 {{ beijingTime(latest.resolvedAt) }}</small>
      </div>
      <p v-if="props.participation.processingClosed" class="field-help">{{ props.cancelled ? '活动已取消，退出申请历史仍可查看。' : '活动已开始，退出申请处理已截止，原记录保留。' }}</p>
    </template>
    <p v-else class="field-help">暂时无法确认退出申请状态，请先重新查询本人结果。</p>
    <p v-if="failure" class="field-error" role="alert">{{ failure }}</p>
    <p v-if="uncertain" class="editor-warning">结果尚未确认，保留原请求；重试前先查询本人状态。</p>
    <form v-if="canCreate || command && !command.withdraw" @submit.prevent="act(false)">
      <label for="exit-request-reason">退出理由（必填，仅本人和发起者可见）</label>
      <textarea id="exit-request-reason" v-model="reason" rows="3" required :disabled="submitting || Boolean(command)" />
      <small class="field-help">{{ [...reason.trim()].length }} / 500 字符，申请不会立即退出。</small>
      <button type="submit" class="btn btn-secondary exit-request-submit" :disabled="submitting || props.busy">{{ submitting ? '正在核对…' : command ? '重试原退出申请' : '提交退出申请' }}</button>
    </form>
    <button v-if="pending && !props.participation.processingClosed || command?.withdraw" class="btn btn-secondary exit-request-withdraw" type="button" :disabled="submitting || props.busy" @click="act(true)">{{ submitting ? '正在核对…' : command ? '重试原撤回' : '撤回退出申请' }}</button>
  </section>
</template>
