<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '../components/AppIcon.vue'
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
function updatedLabel(value) {
  return value ? new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false }).format(new Date(value)) + ' 更新' : ''
}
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
  <main class="workspace">
    <div class="page-heading">
      <div><p class="eyebrow">MY WORKSPACE</p><h1>我的活动草稿</h1><p class="intro">把想法慢慢完善，准备好后再与同学分享。</p></div>
      <span class="privacy-note"><AppIcon name="lock" :size="15" />草稿仅本人可见</span>
    </div>
    <section v-if="session.state.status !== 'authenticated'" class="panel empty-state">
      <AppIcon name="file" :size="42" /><h2>登录后，继续筹备你的活动</h2>
      <p>请先登录，再查看和编辑本人的草稿。<br />没有准备完整也没关系，想法可以先存下来。</p>
      <RouterLink class="btn btn-primary" to="/login">前往登录 <AppIcon name="arrow" :size="16" /></RouterLink>
    </section>
    <template v-else>
      <div v-if="failure" class="failure" role="alert" style="margin: 0 0 18px">{{ failure }}</div>
      <p v-if="notice" class="success" role="status" style="margin: 0 0 18px">{{ notice }}</p>
      <div class="draft-layout">
        <aside class="panel draft-sidebar" aria-label="草稿列表">
          <div class="sidebar-title"><h2>我的草稿箱</h2><span v-if="listLoaded" class="count-badge">{{ items.length }} 份草稿</span></div>
          <button class="btn btn-primary new-draft" type="button" :disabled="busy || locked" @click="newDraft"><AppIcon name="plus" :size="16" />新建草稿</button>
          <div v-if="listLoaded && !items.length" class="sidebar-empty"><AppIcon name="file" :size="30" />暂无已保存草稿。<br />先从右边记录一个想法吧。</div>
          <ul class="draft-list"><li v-for="item in items" :key="item.activityId">
            <button class="draft-list-item" :class="{ 'is-active': item.activityId === id && !published }" type="button" :disabled="busy || locked"
              :aria-label="item.title || '未命名草稿'" :aria-current="item.activityId === id && !published ? 'true' : undefined" @click="open(item.activityId)">
              <AppIcon name="file" :size="16" /><span><span class="draft-item-title">{{ item.title || '未命名草稿' }}</span><span v-if="item.updatedAt" class="draft-item-meta">{{ updatedLabel(item.updatedAt) }}</span></span>
            </button>
          </li></ul>
          <div class="sidebar-footer"><button class="btn btn-quiet btn-small" type="button" :disabled="busy || loading" @click="list()"><AppIcon name="refresh" :size="14" />刷新列表</button></div>
          <p class="sidebar-caption"><AppIcon name="lock" :size="11" />保存草稿不会发布活动</p>
        </aside>
        <section class="panel editor-panel" aria-labelledby="draft-editor-title">
          <div class="editor-heading">
            <div><h2 id="draft-editor-title">{{ published ? '活动已发布' : id ? '编辑活动草稿' : '创建活动草稿' }}</h2><p>{{ published ? '活动已准备就绪，可通过公开链接分享。' : '信息可以分次完善，所有字段都允许暂不填写。' }}</p></div>
            <span class="status-badge" :class="{ 'is-published': published }"><AppIcon :name="published ? 'check' : 'file'" :size="12" />{{ published ? '已发布' : dirty ? '有未保存修改' : id ? '草稿 · 未发布' : '尚未保存' }}</span>
          </div>
          <p v-if="loading" class="intro" role="status" style="padding-top: 18px">正在读取草稿…</p>
          <form v-if="!published" @submit.prevent="submit" novalidate :aria-busy="busy || loading">
            <fieldset :disabled="busy || loading || locked">
              <section class="form-section" aria-labelledby="basics-title">
                <div class="section-heading"><span class="section-index">01</span><div><h3 id="basics-title">基本信息</h3><p>介绍活动内容与举办地点</p></div></div>
                <div class="field-grid">
                  <div class="form-field field-span"><label for="title">活动标题</label><input id="title" v-model="fields.title" placeholder="给活动起一个清晰的名字" :aria-invalid="Boolean(errors.title)" aria-describedby="title-error" /><p v-if="errors.title" id="title-error" class="field-error">{{ errors.title }}</p></div>
                  <div class="form-field field-span"><label for="description">活动说明 <span class="field-label-note">纯文本</span></label><textarea id="description" v-model="fields.description" rows="4" placeholder="介绍活动内容、参与方式，以及需要提前准备的物品…" :aria-invalid="Boolean(errors.description)" aria-describedby="description-error"></textarea><p v-if="errors.description" id="description-error" class="field-error">{{ errors.description }}</p></div>
                </div>
                <div class="field-grid location-row" style="margin-top: 20px">
                  <div class="form-field"><label for="location">活动地点</label><input id="location" v-model="fields.location" placeholder="例如：教学楼 301 教室" :aria-invalid="Boolean(errors.location)" /><p v-if="errors.location" class="field-error">{{ errors.location }}</p></div>
                  <div class="form-field"><label for="capacity">活动容量 <span class="field-label-note">人</span></label><input id="capacity" type="number" min="1" max="2147483647" step="1" placeholder="填写正整数" :value="fields.capacity" :aria-invalid="Boolean(errors.capacity)" @input="fields.capacity = $event.target.value === '' ? null : Number($event.target.value)" /><p v-if="errors.capacity" class="field-error">{{ errors.capacity }}</p></div>
                </div>
              </section>
              <section class="form-section" aria-labelledby="participation-title">
                <div class="section-heading"><span class="section-index">02</span><div><h3 id="participation-title">报名与退出</h3><p>两项规则可以独立选择</p></div></div>
                <div class="field-grid">
                  <div class="form-field"><label for="enrollmentMode">报名模式</label><select id="enrollmentMode" v-model="fields.enrollmentMode" :aria-invalid="Boolean(errors.enrollmentMode)"><option :value="null">未设置</option><option value="FIRST_COME_FIRST_SERVED">先到先得</option><option value="APPROVAL_REQUIRED">发起者审核</option></select><p class="field-help">决定报名后直接加入，还是先由你审核。</p><p v-if="errors.enrollmentMode" class="field-error">{{ errors.enrollmentMode }}</p></div>
                  <div class="form-field"><label for="exitPolicy">退出策略</label><select id="exitPolicy" v-model="fields.exitPolicy" :aria-invalid="Boolean(errors.exitPolicy)"><option :value="null">未设置</option><option value="FREE">自由退出</option><option value="APPROVAL_REQUIRED">退出须审核</option></select><p class="field-help">决定成功参加后，退出是否需要审核。</p><p v-if="errors.exitPolicy" class="field-error">{{ errors.exitPolicy }}</p></div>
                </div>
              </section>
              <section class="form-section" aria-labelledby="schedule-title">
                <div class="section-heading"><span class="section-index">03</span><div><h3 id="schedule-title">时间安排</h3><p>设置报名时间和活动时间</p></div><span class="timezone-label">北京时间 · UTC+8</span></div>
                <div class="field-grid"><div v-for="[name,label] in times" :key="name" class="form-field"><label :for="name">{{ label }}</label><input :id="name" type="datetime-local" step="0.001" :aria-invalid="Boolean(errors[name])" :value="drafts.beijingInput(fields[name])" @input="fields[name] = drafts.utcInput($event.target.value)" /><p v-if="errors[name]" class="field-error">{{ errors[name] }}</p></div></div>
              </section>
            </fieldset>
            <p v-if="uncertain" class="editor-warning">本次结果尚未确认，暂时保留原内容和请求编号；请重试原保存。</p>
            <p v-if="id && dirty" class="editor-warning" role="status">当前有未保存的修改，请先保存成功后再发布。</p>
            <p v-if="publishUncertain" class="editor-warning">发布结果尚未确认，请重试原发布，不要更换请求。</p>
            <div class="editor-actions">
              <button class="btn" :class="id && !dirty ? 'btn-secondary' : 'btn-primary'" type="submit" :disabled="busy || loading || publishUncertain"><AppIcon :name="uncertain ? 'refresh' : 'file'" :size="15" />{{ busy ? '正在处理…' : uncertain ? '重试原保存' : '保存草稿' }}</button>
              <button v-if="id && !locked" class="btn btn-quiet reload-action" type="button" :disabled="busy || loading" @click="open(id)"><AppIcon name="refresh" :size="13" />重新读取（放弃本次输入）</button>
              <button v-if="id" class="btn btn-primary" type="button" :disabled="dirty || busy || loading || uncertain" @click="publish"><AppIcon :name="publishUncertain ? 'refresh' : 'globe'" :size="15" />{{ publishUncertain ? '重试原发布' : '发布活动' }}</button>
            </div>
          </form>
          <div v-if="published" class="published-result"><span class="published-symbol"><AppIcon name="check" :size="27" /></span><h3>活动已准备就绪</h3><p>公开详情已经生成。<br />把链接分享给同学，让大家了解这场活动。</p><RouterLink class="btn btn-primary" :to="published.detailUrl">查看公开详情 <AppIcon name="arrow" :size="16" /></RouterLink></div>
          <details v-if="id" class="editor-record"><summary>草稿记录</summary><p>编号 {{ id }} · 配置版本 {{ version }}</p></details>
        </section>
      </div>
    </template>
  </main>
</template>
