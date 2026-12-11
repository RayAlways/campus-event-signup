<script setup>
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue'
import { readActivityChanges, updateActivityInformation, updateAnnouncement, updateSchedule, updateExitPolicy, updateEnrollmentMode, updateCapacity, cancelActivity } from '../api/activityInformation.js'
import { readPublicActivity } from '../api/activities.js'
import { refreshCsrf } from '../api/auth.js'
import { beijingInput, utcInput } from '../api/drafts.js'
import { activityChangeLabels, beijingTime, exitLabels, modeLabels } from '../activityDisplay.js'
import { useSession } from '../composables/useSession.js'
import { notificationsKey } from '../composables/useNotifications.js'

const props = defineProps({
  activityId: { type: String, required: true },
  kind: { type: String, default: 'info' },
})
const emit = defineEmits(['updated', 'close', 'announcement-saved', 'schedule-saved', 'exit-policy-saved', 'enrollment-mode-saved', 'capacity-saved', 'cancelled'])
const session = useSession()
const notifications = inject(notificationsKey, null)
const informationFields = [
  { name: 'title', label: '标题', limit: 100 },
  { name: 'description', label: '活动说明', limit: 5000, multiline: true },
  { name: 'location', label: '地点', limit: 200 },
]
const scheduleFields = [
  { name: 'registrationOpensAt', label: '报名开始' },
  { name: 'registrationClosesAt', label: '报名截止' },
  { name: 'startsAt', label: '活动开始' },
  { name: 'endsAt', label: '活动结束' },
]
const isAnnouncement = computed(() => props.kind === 'announcement')
const isSchedule = computed(() => props.kind === 'schedule')
const isCapacity = computed(() => props.kind === 'capacity')
const isCancellation = computed(() => props.kind === 'cancel')
const setting = computed(() => ({
  exitPolicy: { label: '退出策略', options: exitLabels },
  enrollmentMode: { label: '报名模式', options: modeLabels },
  capacity: { label: '活动容量' },
})[props.kind])
const preserveDraft = computed(() => isAnnouncement.value || isSchedule.value || isCancellation.value || Boolean(setting.value))
const fields = computed(() => setting.value ? [{ name: props.kind, label: setting.value.label }] : ({
  info: informationFields,
  announcement: [{ name: 'body', label: '公告正文', limit: 5000, multiline: true }],
  schedule: scheduleFields,
  cancel: [],
})[props.kind])
const fieldPrefix = computed(() => 'activity-' + props.kind + '-')
const title = computed(() => ({ info: '编辑活动信息', announcement: '编辑活动公告', schedule: '调整活动时间', exitPolicy: '修改退出策略', enrollmentMode: '切换报名模式', capacity: '调整活动容量', cancel: '取消活动' })[props.kind])
const saveLabel = computed(() => setting.value ? '保存' + setting.value.label
  : ({ info: '保存活动信息', announcement: '保存公告', schedule: '保存活动时间', cancel: '确认取消活动' })[props.kind])
const activity = ref(null), changes = ref(null), form = ref({}), reason = ref('')
const activityCancelled = computed(() => activity.value?.status === 'CANCELLED')
const editingClosed = computed(() => activityCancelled.value
  || (activity.value?.hasStarted && (isSchedule.value || isCancellation.value || Boolean(setting.value))))
const reasonLabel = computed(() => isCancellation.value ? '取消原因' : '变更说明')
const loading = ref(false), submitting = ref(false), failure = ref(''), notice = ref(''), errors = ref({})
const actor = computed(() => session.state.status === 'authenticated' ? session.state.user?.userId : null)
const storageKey = computed(() => 'campus:activity-' + props.kind + ':' + actor.value + ':' + props.activityId)
const command = ref(null)
let generation = 0, revision = 0
let scheduleBaseline = {}
let settingBaseline

function readCommand(key) {
  try { return JSON.parse(sessionStorage.getItem(key)) } catch { return null }
}
function storeCommand(key, value) {
  command.value = value
  try {
    if (value) sessionStorage.setItem(key, JSON.stringify(value))
    else sessionStorage.removeItem(key)
  } catch { /* 存储不可用时，保留本页内的原请求。 */ }
}
function syncForm(current) {
  form.value = isAnnouncement.value ? { body: current.announcement?.body ?? '' }
    : Object.fromEntries(fields.value.map(({ name }) => [name, isSchedule.value ? beijingInput(current[name]) : current[name]]))
  if (isSchedule.value) scheduleBaseline = { ...form.value }
}
function scheduleDraft() {
  return Object.fromEntries(scheduleFields.filter(({ name }) => Object.hasOwn(form.value, name)
    && (!Object.hasOwn(scheduleBaseline, name) || utcInput(form.value[name]) !== utcInput(scheduleBaseline[name])))
    .map(({ name }) => [name, form.value[name]]))
}
function scheduleInputs(patch) {
  return Object.fromEntries(scheduleFields.filter(({ name }) => Object.hasOwn(patch, name))
    .map(({ name }) => [name, beijingInput(patch[name])]))
}
function active(ticket, key) {
  return ticket === generation && Boolean(actor.value) && key === storageKey.value && !session.state.pending
}

async function load(resetForm = true) {
  const ticket = generation, key = storageKey.value, request = ++revision
  if (!active(ticket, key)) return false
  loading.value = true
  try {
    const history = await readActivityChanges(props.activityId)
    const latest = await readPublicActivity(props.activityId)
    if (!active(ticket, key) || request !== revision) return false
    const types = {
      info: ['INFO_UPDATED'], announcement: ['ANNOUNCEMENT_PUBLISHED', 'ANNOUNCEMENT_UPDATED'],
      schedule: ['TIME_UPDATED'], exitPolicy: ['EXIT_POLICY_UPDATED'], enrollmentMode: ['ENROLLMENT_MODE_UPDATED'],
      capacity: ['CAPACITY_UPDATED'],
      cancel: ['ACTIVITY_CANCELLED'],
    }
    changes.value = history.items.filter(change => types[props.kind].includes(change.type))
    activity.value = latest
    if (isSchedule.value) {
      const draft = command.value ? scheduleInputs(JSON.parse(command.value.body)) : resetForm ? {} : scheduleDraft()
      syncForm(latest)
      Object.assign(form.value, draft)
    } else if (setting.value) {
      const field = props.kind
      const draft = form.value[field]
      const keep = command.value || (!resetForm && (isCapacity.value || draft !== settingBaseline))
      settingBaseline = isCapacity.value ? String(latest[field]) : latest[field]
      form.value = { [field]: keep ? draft ?? settingBaseline : settingBaseline }
    } else if (resetForm && !command.value) syncForm(latest)
    return true
  } catch (error) {
    if (active(ticket, key) && request === revision) {
      failure.value = '无法读取最新活动信息与变更记录，请重试。'
      activity.value = null
      changes.value = null
      if (error.status === 401 && !preserveDraft.value) session.restore()
    }
    return false
  } finally {
    if (request === revision) loading.value = false
  }
}

function validate() {
  const values = { reason: reason.value, ...form.value }
  for (const { name, label, limit } of [...fields.value, { name: 'reason', label: reasonLabel.value, limit: 500 }]) {
    const value = values[name] ?? ''
    const trimmed = name === 'capacity' ? value.trim()
      : value.replace(/^[\p{Z}\u0009-\u000d\u001c-\u001f]+|[\p{Z}\u0009-\u000d\u001c-\u001f]+$/gu, '')
    if (!trimmed && !(isSchedule.value && name === 'endsAt')) errors.value[name] = '请填写' + label + '。'
    else if (name === 'capacity' && (!/^\d+$/.test(trimmed) || Number(trimmed) < 1 || Number(trimmed) > 2147483647)) {
      errors.value[name] = '容量须为 1 至 2147483647 的整数。'
    } else if (limit && [...(name === 'description' ? value : trimmed)].length > limit) errors.value[name] = '请控制在 ' + limit + ' 个字符内。'
  }
  return Object.keys(errors.value).length === 0
}

function changedTimes() {
  // 编辑器只支持毫秒。未编辑的值必须省略，保留服务端原有微秒。
  return Object.fromEntries(Object.entries(scheduleDraft()).map(([name, value]) => [name, utcInput(value)]))
}

function timeLocked(name) {
  const current = activity.value
  return !current || editingClosed.value
    || (name === 'registrationOpensAt' && current.registrationPhase !== 'NOT_OPEN')
    || (name === 'registrationClosesAt' && current.registrationPhase === 'CLOSED')
}

function newCommand() {
  const current = activity.value
  const fieldsToSend = isAnnouncement.value
    ? { body: form.value.body, expectedAnnouncementVersion: current.announcement?.announcementVersion ?? null }
    : isSchedule.value ? changedTimes() : isCapacity.value ? { capacity: Number(form.value.capacity.trim()) }
      : setting.value ? { [props.kind]: form.value[props.kind] }
      : Object.fromEntries(fields.value.filter(({ name }) => form.value[name] !== current[name])
      .map(({ name }) => [name, form.value[name]]))
  return { key: crypto.randomUUID(), body: JSON.stringify({
    ...fieldsToSend, reason: reason.value, expectedConfigVersion: current.configVersion,
  }) }
}

async function submit() {
  const ticket = generation, key = storageKey.value, original = command.value
  if (!active(ticket, key) || submitting.value || loading.value) return
  failure.value = ''; notice.value = ''; errors.value = {}
  if (!original && (!activity.value || editingClosed.value || !validate())) return
  submitting.value = true
  let sent = false
  try {
    if (original && !await load(false)) return
    const csrf = await refreshCsrf()
    if (!active(ticket, key)) return
    if (!original) storeCommand(key, newCommand())
    sent = true
    const write = { info: updateActivityInformation, announcement: updateAnnouncement,
      schedule: updateSchedule, exitPolicy: updateExitPolicy, enrollmentMode: updateEnrollmentMode,
      capacity: updateCapacity, cancel: cancelActivity }[props.kind]
    const result = await write(props.activityId, command.value, csrf)
    if (!active(ticket, key)) return
    storeCommand(key, null)
    reason.value = ''
    if (result.changed) notifications?.refresh()
    if (isCancellation.value) {
      emit('cancelled', result.changed)
      return
    }
    if (isAnnouncement.value) {
      emit('announcement-saved', result.changed)
      return
    }
    if (isSchedule.value) {
      emit('schedule-saved', result.changed)
      return
    }
    if (setting.value) {
      const events = { exitPolicy: 'exit-policy-saved', enrollmentMode: 'enrollment-mode-saved', capacity: 'capacity-saved' }
      emit(events[props.kind], result.changed)
      return
    }
    notice.value = result.changed ? '活动信息已更新，通知已发给变更前的成功名单。' : '没有变更。'
    if (result.changed) emit('updated')
    await load()
  } catch (error) {
    if (!active(ticket, key)) return
    const definitive = [400, 409].includes(error.status) || (!original && [401, 403, 404].includes(error.status))
    if (sent && definitive) storeCommand(key, null)
    errors.value = sent ? (error.fields ?? {}) : {}
    failure.value = !sent ? '无法取得安全令牌，本次未发送编辑请求。'
      : command.value ? '编辑结果尚未确认，请重新读取后重试原请求。'
        : error.message || '活动信息提交失败，请重试。'
    if (error.status === 401 && !preserveDraft.value) session.restore()
    else if (sent && error.status === 409) await load(!preserveDraft.value)
  } finally {
    if (ticket === generation) submitting.value = false
  }
}

function reload() {
  failure.value = ''
  return load(!preserveDraft.value || Object.keys(form.value).length === 0)
}

function displayChange(value) {
  if (isSchedule.value) return beijingTime(value)
  return setting.value?.options ? setting.value.options[value] : value
}

watch([actor, () => props.activityId, () => props.kind], () => {
  ++generation
  ++revision
  command.value = actor.value ? readCommand(storageKey.value) : null
  activity.value = null; changes.value = null; submitting.value = false
  loading.value = false; failure.value = ''; notice.value = ''; errors.value = {}; reason.value = ''; form.value = {}
  scheduleBaseline = {}
  settingBaseline = undefined
  if (preserveDraft.value && command.value) {
    try {
      const pending = JSON.parse(command.value.body)
      form.value = isSchedule.value ? scheduleInputs(pending)
        : isCapacity.value ? { capacity: String(pending.capacity) }
          : setting.value ? { [props.kind]: pending[props.kind] }
            : isCancellation.value ? {} : { body: pending.body }
      reason.value = pending.reason
    } catch {
      storeCommand(storageKey.value, null)
    }
  }
  load()
}, { immediate: true })
onBeforeUnmount(() => { ++generation; ++revision })
</script>

<template>
  <section class="panel review-editor activity-info-editor" :aria-label="title">
    <div class="participation-record-header">
      <h2>{{ title }}</h2>
      <button class="btn btn-quiet btn-small" type="button" :disabled="submitting || Boolean(command)" @click="$emit('close')">收起编辑</button>
    </div>
    <p v-if="loading" class="field-help" role="status">正在读取最新活动信息…</p>
    <p v-if="notice" class="review-notice" role="status">{{ notice }}</p>
    <p v-if="failure" class="field-error" role="alert">{{ failure }}</p>
    <button v-if="!activity && !loading" class="btn btn-secondary" type="button" @click="reload">重新读取</button>
    <template v-if="command">
      <p class="editor-warning">上次编辑结果尚未确认。重试会先查询最新信息，再使用原请求。</p>
      <button class="btn btn-primary" type="button" :disabled="submitting || loading" @click="submit">重试原编辑</button>
    </template>
    <form v-if="preserveDraft ? (activity || command || reason || Object.keys(form).length) : (activity && !command)" novalidate @submit.prevent="submit">
      <p v-if="activityCancelled" class="editor-warning">活动已取消，仍可查看变更记录。</p>
      <p v-else-if="isCancellation" class="editor-warning">
        {{ editingClosed ? '活动已开始，不能取消。' : '确认后将关闭报名及待处理申请，并通知变更前的成功报名者。此操作无法撤销。' }}
      </p>
      <p v-if="isSchedule" class="field-help">全部时间使用北京时间。到达原报名开始或截止后，对应时间锁定。清空活动结束时间可移除结束安排。</p>
      <p v-if="isSchedule && activity?.hasStarted && !activityCancelled" class="editor-warning">活动已开始，时间变更记录仍可查看。</p>
      <p v-if="setting && editingClosed && !activityCancelled" class="editor-warning">当前只能查看{{ setting.label }}变更记录。</p>
      <p v-if="kind === 'enrollmentMode' && !editingClosed" class="field-help">
        切到先到先得时，原待审申请按提交顺序录入，满额后转候补。切回审核时，候补转为待审。已报名成功者保留名额。
      </p>
      <p v-if="isCapacity && activity && !editingClosed" class="field-help">
        当前成功 {{ activity.confirmedCount }} 人。先到先得活动扩容后，新增名额优先补录旧候补。
      </p>
      <div v-for="field in fields" :key="field.name" class="activity-info-field">
        <label :for="fieldPrefix + field.name">{{ field.label }}</label>
        <input v-if="isSchedule" :id="fieldPrefix + field.name" v-model="form[field.name]" type="datetime-local" step="0.001"
          :required="field.name !== 'endsAt'" :disabled="submitting || Boolean(command) || timeLocked(field.name)" :aria-invalid="Boolean(errors[field.name])" />
        <select v-else-if="setting?.options" :id="fieldPrefix + field.name" v-model="form[field.name]"
          required :disabled="submitting || Boolean(command) || editingClosed" :aria-invalid="Boolean(errors[field.name])">
          <option v-for="(label, value) in setting.options" :key="value" :value="value">{{ label }}</option>
        </select>
        <input v-else-if="isCapacity" :id="fieldPrefix + field.name" v-model="form[field.name]" inputmode="numeric"
          required :disabled="submitting || Boolean(command) || editingClosed" :aria-invalid="Boolean(errors[field.name])" />
        <textarea v-else-if="field.multiline" :id="fieldPrefix + field.name" v-model="form[field.name]" rows="4"
          required :disabled="submitting || Boolean(command) || editingClosed" :aria-invalid="Boolean(errors[field.name])" />
        <input v-else :id="fieldPrefix + field.name" v-model="form[field.name]"
          required :disabled="submitting || Boolean(command) || editingClosed" :aria-invalid="Boolean(errors[field.name])" />
        <p v-if="errors[field.name]" class="field-error">{{ errors[field.name] }}</p>
      </div>
      <div v-if="!editingClosed || command || reason" class="activity-info-field">
        <label :for="fieldPrefix + 'reason'">{{ reasonLabel }}</label>
        <textarea :id="fieldPrefix + 'reason'" v-model="reason" rows="3" required :disabled="submitting || Boolean(command) || editingClosed" :aria-invalid="Boolean(errors.reason)" :aria-describedby="fieldPrefix + 'reason-help'" />
        <small :id="fieldPrefix + 'reason-help'" class="field-help">必填，最多 500 字符。{{ reasonLabel }}将发送给变更前的成功报名者。</small>
        <p v-if="errors.reason" class="field-error">{{ errors.reason }}</p>
      </div>
      <button v-if="!command && !editingClosed" class="btn btn-primary" type="submit" :disabled="submitting || loading || !activity">{{ saveLabel }}</button>
    </form>
    <section v-if="changes" class="activity-section">
      <h3>{{ isAnnouncement ? '公告版本记录' : '变更记录' }}</h3>
      <p v-if="!changes.length" class="field-help">暂无变更记录。</p>
      <article v-for="change in changes" :key="change.changeId" class="attempt-history-entry">
        <h4>{{ activityChangeLabels[change.type] }} · 版本 {{ isAnnouncement ? change.after.announcement.announcementVersion : change.configVersion }}</h4>
        <p class="field-help">{{ beijingTime(isAnnouncement ? change.after.announcement.publishedAt : change.occurredAt) }} · 北京时间</p>
        <p class="description">{{ isAnnouncement ? '变更说明：' : '' }}{{ change.reason }}</p>
        <p v-if="isAnnouncement" class="description">{{ change.after.announcement.body }}</p>
        <dl v-else-if="!isCancellation" class="activity-info-diff">
          <template v-for="field in fields" :key="field.name">
            <template v-if="change.before[field.name] !== change.after[field.name]">
              <dt>{{ field.label }}</dt>
              <dd><p class="description">原内容：{{ displayChange(change.before[field.name]) }}</p><p class="description">更新后：{{ displayChange(change.after[field.name]) }}</p></dd>
            </template>
          </template>
        </dl>
        <p v-if="isSchedule && change.after.admissionClosedAt" class="field-help">报名截止已记载于 {{ beijingTime(change.after.admissionClosedAt) }}（北京时间）</p>
      </article>
    </section>
  </section>
</template>

<style scoped>
.activity-info-editor { margin-bottom: 20px; }
.activity-info-field { margin-bottom: 16px; }
.activity-info-field label { display: block; margin-bottom: 6px; font-weight: 700; }
.activity-info-editor h4 { margin: 0; }
.activity-info-diff dd { margin: 0 0 12px; overflow-wrap: anywhere; }
</style>
