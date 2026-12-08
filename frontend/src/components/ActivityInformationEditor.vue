<script setup>
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue'
import { readActivityChanges, updateActivityInformation, updateAnnouncement } from '../api/activityInformation.js'
import { readPublicActivity } from '../api/activities.js'
import { refreshCsrf } from '../api/auth.js'
import { activityChangeLabels, beijingTime } from '../activityDisplay.js'
import { useSession } from '../composables/useSession.js'
import { notificationsKey } from '../composables/useNotifications.js'

const props = defineProps({
  activityId: { type: String, required: true },
  kind: { type: String, default: 'info' },
})
const emit = defineEmits(['updated', 'close', 'announcement-saved'])
const session = useSession()
const notifications = inject(notificationsKey, null)
const informationFields = [
  { name: 'title', label: '标题', limit: 100 },
  { name: 'description', label: '活动说明', limit: 5000, multiline: true },
  { name: 'location', label: '地点', limit: 200 },
]
const isAnnouncement = computed(() => props.kind === 'announcement')
const fields = computed(() => isAnnouncement.value
  ? [{ name: 'body', label: '公告正文', limit: 5000, multiline: true }]
  : informationFields)
const fieldPrefix = computed(() => isAnnouncement.value ? 'activity-announcement-' : 'activity-info-')
const title = computed(() => isAnnouncement.value ? '编辑活动公告' : '编辑活动信息')
const activity = ref(null), changes = ref(null), form = ref({}), reason = ref('')
const loading = ref(false), submitting = ref(false), failure = ref(''), notice = ref(''), errors = ref({})
const actor = computed(() => session.state.status === 'authenticated' ? session.state.user?.userId : null)
const storageKey = computed(() => 'campus:activity-' + props.kind + ':' + actor.value + ':' + props.activityId)
const command = ref(null)
let generation = 0, revision = 0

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
    : Object.fromEntries(fields.value.map(({ name }) => [name, current[name]]))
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
    changes.value = history.items.filter(change => isAnnouncement.value
      ? change.type === 'ANNOUNCEMENT_PUBLISHED' || change.type === 'ANNOUNCEMENT_UPDATED'
      : change.type === 'INFO_UPDATED')
    activity.value = latest
    if (resetForm && !command.value) syncForm(latest)
    return true
  } catch (error) {
    if (active(ticket, key) && request === revision) {
      failure.value = '无法读取最新活动信息与变更记录，请重试。'
      activity.value = null
      changes.value = null
      if (error.status === 401 && !isAnnouncement.value) session.restore()
    }
    return false
  } finally {
    if (request === revision) loading.value = false
  }
}

function validate() {
  const values = { reason: reason.value, ...form.value }
  for (const { name, label, limit } of [...fields.value, { name: 'reason', label: '变更说明', limit: 500 }]) {
    const value = values[name] ?? ''
    const trimmed = value.replace(/^[\p{Z}\u0009-\u000d\u001c-\u001f]+|[\p{Z}\u0009-\u000d\u001c-\u001f]+$/gu, '')
    if (!trimmed) errors.value[name] = '请填写' + label + '。'
    else if ([...(name === 'description' ? value : trimmed)].length > limit) errors.value[name] = '请控制在 ' + limit + ' 个字符内。'
  }
  return Object.keys(errors.value).length === 0
}

function newCommand() {
  const current = activity.value
  const fieldsToSend = isAnnouncement.value
    ? { body: form.value.body, expectedAnnouncementVersion: current.announcement?.announcementVersion ?? null }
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
  if (!original && (!activity.value || !validate())) return
  submitting.value = true
  let sent = false
  try {
    if (original && !await load(false)) return
    const csrf = await refreshCsrf()
    if (!active(ticket, key)) return
    if (!original) storeCommand(key, newCommand())
    sent = true
    const write = isAnnouncement.value ? updateAnnouncement : updateActivityInformation
    const result = await write(props.activityId, command.value, csrf)
    if (!active(ticket, key)) return
    storeCommand(key, null)
    reason.value = ''
    if (result.changed) notifications?.refresh()
    if (isAnnouncement.value) {
      emit('announcement-saved', result.changed)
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
    if (error.status === 401 && !isAnnouncement.value) session.restore()
    else if (sent && error.status === 409) await load(!isAnnouncement.value)
  } finally {
    if (ticket === generation) submitting.value = false
  }
}

function reload() {
  failure.value = ''
  return load(!isAnnouncement.value || form.value.body === undefined)
}

watch([actor, () => props.activityId, () => props.kind], () => {
  ++generation
  ++revision
  command.value = actor.value ? readCommand(storageKey.value) : null
  activity.value = null; changes.value = null; submitting.value = false
  loading.value = false; failure.value = ''; notice.value = ''; errors.value = {}; reason.value = ''; form.value = {}
  if (isAnnouncement.value && command.value) {
    try {
      const pending = JSON.parse(command.value.body)
      form.value = { body: pending.body }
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
    <form v-if="isAnnouncement ? (activity || form.body !== undefined) : (activity && !command)" novalidate @submit.prevent="submit">
      <div v-for="field in fields" :key="field.name" class="activity-info-field">
        <label :for="fieldPrefix + field.name">{{ field.label }}</label>
        <textarea v-if="field.multiline" :id="fieldPrefix + field.name" v-model="form[field.name]" rows="4"
          required :disabled="submitting || Boolean(command)" :aria-invalid="Boolean(errors[field.name])" />
        <input v-else :id="fieldPrefix + field.name" v-model="form[field.name]"
          required :disabled="submitting || Boolean(command)" :aria-invalid="Boolean(errors[field.name])" />
        <p v-if="errors[field.name]" class="field-error">{{ errors[field.name] }}</p>
      </div>
      <div class="activity-info-field">
        <label :for="fieldPrefix + 'reason'">变更说明</label>
        <textarea :id="fieldPrefix + 'reason'" v-model="reason" rows="3" required :disabled="submitting || Boolean(command)" :aria-invalid="Boolean(errors.reason)" :aria-describedby="fieldPrefix + 'reason-help'" />
        <small :id="fieldPrefix + 'reason-help'" class="field-help">必填，最多 500 字符。变更说明将发送给变更前的成功报名者。</small>
        <p v-if="errors.reason" class="field-error">{{ errors.reason }}</p>
      </div>
      <button v-if="!command" class="btn btn-primary" type="submit" :disabled="submitting || loading || !activity">{{ isAnnouncement ? '保存公告' : '保存活动信息' }}</button>
    </form>
    <section v-if="changes" class="activity-section">
      <h3>{{ isAnnouncement ? '公告版本记录' : '变更记录' }}</h3>
      <p v-if="!changes.length" class="field-help">暂无变更记录。</p>
      <article v-for="change in changes" :key="change.changeId" class="attempt-history-entry">
        <h4>{{ activityChangeLabels[change.type] }} · 版本 {{ isAnnouncement ? change.after.announcement.announcementVersion : change.configVersion }}</h4>
        <p class="field-help">{{ beijingTime(isAnnouncement ? change.after.announcement.publishedAt : change.occurredAt) }} · 北京时间</p>
        <p class="description">{{ isAnnouncement ? '变更说明：' : '' }}{{ change.reason }}</p>
        <p v-if="isAnnouncement" class="description">{{ change.after.announcement.body }}</p>
        <dl v-else class="activity-info-diff">
          <template v-for="field in fields" :key="field.name">
            <template v-if="change.before[field.name] !== change.after[field.name]">
              <dt>{{ field.label }}</dt>
              <dd><p class="description">原内容：{{ change.before[field.name] }}</p><p class="description">更新后：{{ change.after[field.name] }}</p></dd>
            </template>
          </template>
        </dl>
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
