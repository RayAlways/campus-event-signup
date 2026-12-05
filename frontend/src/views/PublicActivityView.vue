<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '../components/AppIcon.vue'
import { readPublicActivity } from '../api/activities.js'
const props = defineProps({ id: { type: String, required: true } })
const activity = ref(null), loading = ref(false), failure = ref('')
let revision = 0
const labels = { FIRST_COME_FIRST_SERVED: '先到先得', APPROVAL_REQUIRED: '发起者审核', FREE: '自由退出' }
const phases = { NOT_OPEN: '报名尚未开始', OPEN: '处于报名时间内', CLOSED: '报名已截止' }
function time(value) {
  return value ? new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false }).format(new Date(value)) : '未设置'
}
async function load() {
  const current = ++revision; loading.value = true; failure.value = ''; activity.value = null
  try { const data = await readPublicActivity(props.id); if (current === revision) activity.value = data }
  catch (error) { if (current === revision) failure.value = error.status === 404 ? '活动不存在或尚未发布。' : '暂时无法读取活动，请稍后重试。' }
  finally { if (current === revision) loading.value = false }
}
watch(() => props.id, load, { immediate: true })
onBeforeUnmount(() => { ++revision })
</script>

<template>
  <main class="activity-page">
    <nav class="breadcrumb" aria-label="页面位置"><RouterLink to="/drafts">我的活动草稿</RouterLink><span>/</span><span>公开活动详情</span></nav>
    <div v-if="loading" class="panel empty-state" role="status"><AppIcon name="calendar" :size="35" /><p>正在读取活动…</p></div>
    <div v-if="failure" class="panel empty-state" role="alert"><AppIcon name="file" :size="38" /><h2>暂时无法查看活动</h2><p>{{ failure }}</p><button class="btn btn-secondary" type="button" @click="load"><AppIcon name="refresh" :size="15" />重新读取</button></div>
    <article v-if="activity" class="activity-layout">
      <div class="panel activity-main">
        <span class="status-badge is-published"><AppIcon name="globe" :size="12" />已发布活动 · {{ phases[activity.registrationPhase] }}</span>
        <h1>{{ activity.title }}</h1>
        <p class="activity-organizer"><span class="user-avatar"><AppIcon name="users" :size="14" /></span>发起者：{{ activity.organizer.displayName }}</p>
        <section class="activity-section"><h2>活动介绍</h2><p class="description">{{ activity.description }}</p></section>
        <section class="activity-section"><h2>时间安排 <span class="field-label-note">北京时间</span></h2><dl class="activity-timeline">
          <div><dt>报名开始</dt><dd>{{ time(activity.registrationOpensAt) }}</dd></div><div><dt>报名截止</dt><dd>{{ time(activity.registrationClosesAt) }}</dd></div>
          <div><dt>活动开始</dt><dd>{{ time(activity.startsAt) }}</dd></div><div><dt>活动结束（可选）</dt><dd>{{ time(activity.endsAt) }}</dd></div>
        </dl></section>
        <p class="field-help" style="margin-top: 28px">发布时间：{{ time(activity.publishedAt) }}（北京时间）</p>
      </div>
      <aside class="panel activity-sidebar" aria-label="活动参与信息">
        <p class="capacity-label">活动容量</p><p class="capacity-value">{{ activity.capacity }}<small>人</small></p>
        <dl class="activity-facts"><div><dt><AppIcon name="pin" :size="16" />活动地点</dt><dd>{{ activity.location }}</dd></div>
          <div><dt><AppIcon name="users" :size="16" />报名模式</dt><dd>{{ labels[activity.enrollmentMode] }}</dd></div>
          <div><dt><AppIcon name="lock" :size="16" />退出条件</dt><dd>{{ activity.exitPolicy === 'APPROVAL_REQUIRED' ? '退出须发起者审核' : '自由退出' }}</dd></div>
        </dl>
        <p class="share-note"><AppIcon name="globe" :size="14" />这是一份公开活动详情，<br />可以分享本页链接给同学。</p>
      </aside>
    </article>
  </main>
</template>
