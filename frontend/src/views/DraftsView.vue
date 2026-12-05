<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useSession } from '../composables/useSession.js'
import * as drafts from '../api/drafts.js'
const session = useSession()
const fields = reactive(drafts.emptyFields())
const listLoaded = ref(false)
const items = ref([]), id = ref(null), version = ref(null), busy = ref(false), loading = ref(false)
const failure = ref(''), notice = ref(''), errors = ref({}), uncertain = ref(false), command = ref(null)
const published = ref(null), publishCommand = ref(null), publishUncertain = ref(false), savedSignature = ref('')
const locked = computed(() => uncertain.value || publishUncertain.value)
const dirty = computed(() => Boolean(id.value) && JSON.stringify(fields) !== savedSignature.value)
const times = [ ['registrationOpensAt','报名开始'], ['registrationClosesAt','报名截止'], ['startsAt','活动开始'], ['endsAt','活动结束（可选）'] ]
let generation = 0, identity = null
function reset() {
  Object.assign(fields, drafts.emptyFields()); id.value = null; version.value = null
  command.value = null; uncertain.value = false; published.value = null; publishCommand.value = null; publishUncertain.value = false
  savedSignature.value = JSON.stringify(fields); errors.value = {}; notice.value = ''; failure.value = ''
}
function active(ticket, actor) { return ticket === generation && session.state.user?.userId === actor }
function message(error) {
  errors.value = error.fields ?? {}
  failure.value = error.status === 401 || error.status === 403 ? '登录或安全令牌已失效，请重新登录后再保存。'
    : error.code === 'STATE_CONFLICT' ? '活动状态或版本已变化。本次输入仍保留，请重新读取后再编辑。'
    : error.message || '操作失败，请检查网络后重试。'
}
async function list(ticket = generation, actor = identity) {
  try { const result = await drafts.listDrafts(); if (active(ticket, actor)) { items.value = result.items; listLoaded.value = true } }
  catch (error) { if (active(ticket, actor)) message(error) }
}
function apply(saved) {
  Object.assign(fields, Object.fromEntries(drafts.FIELD_NAMES.map(name => [name, saved[name] ?? null])))
  id.value = saved.activityId; version.value = saved.configVersion; savedSignature.value = JSON.stringify(fields)
  published.value = null; publishCommand.value = null; publishUncertain.value = false
}
async function open(draftId) {
  if (busy.value || locked.value) return
  const ticket = ++generation, actor = identity
  loading.value = true; failure.value = ''; notice.value = ''; errors.value = {}
  try { const saved = await drafts.readDraft(draftId); if (active(ticket, actor)) { apply(saved); command.value = null } }
  catch (error) { if (active(ticket, actor)) message(error) }
  finally { if (ticket === generation) loading.value = false }
}
function newDraft() { if (!busy.value && !locked.value) { ++generation; loading.value = false; reset() } }
async function submit() {
  if (busy.value || loading.value || publishUncertain.value || session.state.status !== 'authenticated') return
  const ticket = ++generation, actor = identity
  busy.value = true; failure.value = ''; notice.value = ''; errors.value = {}
  command.value ??= drafts.newSaveCommand(id.value, fields, version.value)
  try {
    const saved = await drafts.saveDraft(command.value)
    if (!active(ticket, actor)) return
    apply(saved); command.value = null; uncertain.value = false; notice.value = '草稿已保存，尚未发布。'
    await list(ticket, actor)
  } catch (error) {
    if (!active(ticket, actor)) return
    uncertain.value = uncertain.value || Boolean(error.uncertain)
    if (!uncertain.value) command.value = null
    message(error)
  } finally { if (ticket === generation) busy.value = false }
}
async function publish() {
  if (!id.value || dirty.value || busy.value || loading.value || uncertain.value || published.value || session.state.status !== 'authenticated') return
  const ticket = ++generation, actor = identity
  busy.value = true; failure.value = ''; notice.value = ''; errors.value = {}
  publishCommand.value ??= drafts.newPublishCommand(id.value, version.value)
  try {
    const result = await drafts.publishDraft(publishCommand.value)
    if (!active(ticket, actor)) return
    published.value = result; version.value = result.configVersion; publishCommand.value = null; publishUncertain.value = false
    notice.value = '活动已发布，可通过公开详情链接查看。'
    await list(ticket, actor)
  } catch (error) {
    if (!active(ticket, actor)) return
    publishUncertain.value = publishUncertain.value || Boolean(error.uncertain)
    if (!publishUncertain.value) publishCommand.value = null
    message(error)
  } finally { if (ticket === generation) busy.value = false }
}
watch(() => session.state.user?.userId ?? null, actor => {
  if (identity === actor) return
  identity = actor; listLoaded.value = false; ++generation; reset(); items.value = []; busy.value = false; loading.value = false
  if (actor && session.state.status === 'authenticated') list()
}, { immediate: true })
watch(() => session.state.status, status => { if (status === 'authenticated' && identity && !listLoaded.value) list() })
onBeforeUnmount(() => { ++generation })
</script>

<template>
  <main class="draft-page">
    <h1>我的活动草稿</h1>
    <p class="intro">草稿仅本人可见，全部内容都可以暂不填写。保存不会发布活动。</p>
    <p v-if="session.state.status !== 'authenticated'"><RouterLink to="/login">请先登录</RouterLink>，再查看和编辑本人的草稿。</p>
    <template v-else>
      <div v-if="failure" class="failure" role="alert">{{ failure }}</div>
      <p v-if="notice" class="success" role="status">{{ notice }}</p>
      <div class="draft-layout">
        <aside aria-label="草稿列表">
          <button type="button" :disabled="busy || locked" @click="newDraft">新建草稿</button>
          <p v-if="listLoaded && !items.length">暂无已保存草稿。</p>
          <ul><li v-for="item in items" :key="item.activityId">
            <button type="button" :disabled="busy || locked" @click="open(item.activityId)">{{ item.title || '未命名草稿' }}</button>
          </li></ul>
          <button type="button" :disabled="busy || loading" @click="list()">刷新列表</button>
        </aside>
        <section aria-labelledby="draft-editor-title">
          <h2 id="draft-editor-title">{{ published ? '活动已发布' : id ? '编辑草稿 · 未发布' : '新草稿 · 未发布' }}</h2>
          <p v-if="id">编号 {{ id }} · 配置版本 {{ version }}</p>
          <p v-if="loading" role="status">正在读取草稿…</p>
          <form v-if="!published" @submit.prevent="submit" novalidate :aria-busy="busy || loading">
            <fieldset :disabled="busy || loading || locked">
              <label for="title">活动标题</label>
              <input id="title" v-model="fields.title" :aria-invalid="Boolean(errors.title)" />
              <p v-if="errors.title" class="field-error">{{ errors.title }}</p>
              <label for="description">活动说明（纯文本）</label>
              <textarea id="description" v-model="fields.description" rows="5" :aria-invalid="Boolean(errors.description)"></textarea>
              <p v-if="errors.description" class="field-error">{{ errors.description }}</p>
              <label for="location">活动地点</label><input id="location" v-model="fields.location" />
              <p v-if="errors.location" class="field-error">{{ errors.location }}</p>
              <label for="capacity">容量（正整数）</label>
              <input id="capacity" type="number" min="1" max="2147483647" step="1" :value="fields.capacity" @input="fields.capacity = $event.target.value === '' ? null : Number($event.target.value)" />
              <p v-if="errors.capacity" class="field-error">{{ errors.capacity }}</p>
              <label for="enrollmentMode">报名模式</label>
              <select id="enrollmentMode" v-model="fields.enrollmentMode"><option :value="null">未设置</option><option value="FIRST_COME_FIRST_SERVED">先到先得</option><option value="APPROVAL_REQUIRED">发起者审核</option></select>
              <p v-if="errors.enrollmentMode" class="field-error">{{ errors.enrollmentMode }}</p>
              <label for="exitPolicy">退出策略</label>
              <select id="exitPolicy" v-model="fields.exitPolicy"><option :value="null">未设置</option><option value="FREE">自由退出</option><option value="APPROVAL_REQUIRED">退出须审核</option></select>
              <p v-if="errors.exitPolicy" class="field-error">{{ errors.exitPolicy }}</p>
              <template v-for="[name,label] in times" :key="name">
                <label :for="name">{{ label }}（北京时间）</label>
                <input :id="name" type="datetime-local" step="0.001" :value="drafts.beijingInput(fields[name])" @input="fields[name] = drafts.utcInput($event.target.value)" />
                <p v-if="errors[name]" class="field-error">{{ errors[name] }}</p>
              </template>
            </fieldset>
            <p v-if="uncertain">本次结果尚未确认，暂时保留原内容和请求编号；请重试原保存。</p>
            <button type="submit" :disabled="busy || loading || publishUncertain">{{ busy ? '正在保存…' : uncertain ? '重试原保存' : '保存草稿' }}</button>
            <button v-if="id && !locked" type="button" :disabled="busy || loading" @click="open(id)">重新读取（放弃本次输入）</button>
          </form>
          <template v-if="id && !published">
            <p v-if="dirty" role="status">当前有未保存的修改，请先保存成功后再发布。</p>
            <p v-if="publishUncertain">发布结果尚未确认，请重试原发布，不要更换请求。</p>
            <button type="button" :disabled="dirty || busy || loading || uncertain" @click="publish">{{ publishUncertain ? '重试原发布' : '发布活动' }}</button>
          </template>
          <p v-if="published"><RouterLink :to="published.detailUrl">查看公开详情</RouterLink></p>
        </section>
      </div>
    </template>
  </main>
</template>

<style scoped>
.draft-page { max-width: 1100px; margin: 32px auto; padding: 0 24px; }
.draft-layout { display: grid; grid-template-columns: 240px 1fr; gap: 32px; }
fieldset { border: 0; padding: 0; margin: 0; }
input, textarea, select { box-sizing: border-box; width: 100%; padding: 10px; margin: 6px 0 12px; border: 1px solid #aebfb8; border-radius: 6px; font: inherit; }
label { display: block; }
button { cursor: pointer; margin: 8px 0; }
ul { padding-left: 20px; }
@media (max-width: 700px) { .draft-layout { grid-template-columns: 1fr; } }
</style>
