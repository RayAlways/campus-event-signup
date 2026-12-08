<script setup>
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue'
import { readActivityChanges, updateActivityInformation } from '../api/activityInformation.js'
import { readPublicActivity } from '../api/activities.js'
import { refreshCsrf } from '../api/auth.js'
import { beijingTime } from '../activityDisplay.js'
import { useSession } from '../composables/useSession.js'
import { notificationsKey } from '../composables/useNotifications.js'

const props = defineProps({ activityId: { type: String, required: true } })
const emit = defineEmits(['updated', 'close'])
const session = useSession()
const notifications = inject(notificationsKey, null)
const fields = [
  { name: 'title', label: '标题', limit: 100 },
  { name: 'description', label: '活动说明', limit: 5000, multiline: true },
  { name: 'location', label: '地点', limit: 200 },
]
const activity = ref(null), changes = ref(null), form = ref({}), reason = ref('')
const loading = ref(false), submitting = ref(false), failure = ref(''), notice = ref(''), errors = ref({})
const actor = computed(() => session.state.status === 'authenticated' ? session.state.user?.userId : null)
const storageKey = computed(() => 'campus:activity-info:' + actor.value + ':' + props.activityId)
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
  form.value = Object.fromEntries(fields.map(({ name }) => [name, current[name]]))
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
    changes.value = history.items
    activity.value = latest
    if (resetForm && !command.value) syncForm(latest)
    return true
  } catch (error) {
    if (active(ticket, key) && request === revision) {
      failure.value = '无法读取最新活动信息与变更记录，请重试。'
      activity.value = null
      changes.value = null
      if (error.status === 401) session.restore()
    }
    return false
  } finally {
    if (request === revision) loading.value = false
  }
}

function validate() {
  const values = { reason: reason.value, ...form.value }
  for (const { name, label, limit, multiline } of [...fields, { name: 'reason', label: '变更说明', limit: 500 }]) {
    const value = values[name] ?? ''
    if (!value.trim()) errors.value[name] = '请填写' + label + '。'
    else if ([...(multiline ? value : value.trim())].length > limit) errors.value[name] = '请控制在 ' + limit + ' 个字符内。'
  }
  return Object.keys(errors.value).length === 0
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
    if (!original) {
      const changed = Object.fromEntries(fields.filter(({ name }) => form.value[name] !== activity.value[name])
        .map(({ name }) => [name, form.value[name]]))
      storeCommand(key, { key: crypto.randomUUID(), body: JSON.stringify({
        ...changed, reason: reason.value, expectedConfigVersion: activity.value.configVersion,
      }) })
    }
    sent = true
    const result = await updateActivityInformation(props.activityId, command.value, csrf)
    if (!active(ticket, key)) return
    storeCommand(key, null)
    reason.value = ''
    notice.value = result.changed ? '活动信息已更新，通知已发给变更前的成功名单。' : '没有变更。'
    if (result.changed) {
      emit('updated')
      notifications?.refresh()
    }
    await load()
  } catch (error) {
    if (!active(ticket, key)) return
    const definitive = [400, 409].includes(error.status) || (!original && [401, 403, 404].includes(error.status))
    if (sent && definitive) storeCommand(key, null)
    errors.value = sent ? (error.fields ?? {}) : {}
    failure.value = !sent ? '无法取得安全令牌，本次未发送编辑请求。'
      : command.value ? '编辑结果尚未确认，请重新读取后重试原请求。'
        : error.message || '活动信息提交失败，请重试。'
    if (error.status === 401) session.restore()
    else if (sent && error.status === 409) await load()
  } finally {
    if (ticket === generation) submitting.value = false
  }
}

function reload() {
  failure.value = ''
  return load()
}

watch([actor, () => props.activityId], () => {
  ++generation
  ++revision
  command.value = actor.value ? readCommand(storageKey.value) : null
  activity.value = null; changes.value = null; submitting.value = false
  loading.value = false; failure.value = ''; notice.value = ''; errors.value = {}; reason.value = ''; form.value = {}
  load()
}, { immediate: true })
onBeforeUnmount(() => { ++generation; ++revision })
</script>

<template>
  <section class="panel review-editor activity-info-editor" aria-label="编辑活动信息">
    <div class="participation-record-header">
      <h2>编辑活动信息</h2>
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
    <form v-else-if="activity" novalidate @submit.prevent="submit">
      <div v-for="field in fields" :key="field.name" class="activity-info-field">
        <label :for="'activity-info-' + field.name">{{ field.label }}</label>
        <textarea v-if="field.multiline" :id="'activity-info-' + field.name" v-model="form[field.name]" rows="4"
          required :disabled="submitting" :aria-invalid="Boolean(errors[field.name])" />
        <input v-else :id="'activity-info-' + field.name" v-model="form[field.name]"
          required :disabled="submitting" :aria-invalid="Boolean(errors[field.name])" />
        <p v-if="errors[field.name]" class="field-error">{{ errors[field.name] }}</p>
      </div>
      <div class="activity-info-field">
        <label for="activity-info-reason">变更说明</label>
        <textarea id="activity-info-reason" v-model="reason" rows="3" required :disabled="submitting" :aria-invalid="Boolean(errors.reason)" aria-describedby="activity-info-reason-help" />
        <small id="activity-info-reason-help" class="field-help">必填，最多 500 字符。变更说明将发送给变更前的成功报名者。</small>
        <p v-if="errors.reason" class="field-error">{{ errors.reason }}</p>
      </div>
      <button class="btn btn-primary" type="submit" :disabled="submitting || loading">保存活动信息</button>
    </form>
    <section v-if="changes" class="activity-section">
      <h3>变更记录</h3>
      <p v-if="!changes.length" class="field-help">暂无变更记录。</p>
      <article v-for="change in changes" :key="change.changeId" class="attempt-history-entry">
        <h4>活动信息更新 · 版本 {{ change.configVersion }}</h4>
        <p class="field-help">{{ beijingTime(change.occurredAt) }} · 北京时间</p>
        <p class="description">{{ change.reason }}</p>
        <dl v-if="change.type === 'INFO_UPDATED'" class="activity-info-diff">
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
