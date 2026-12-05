<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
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
    <p v-if="loading" role="status">正在读取活动…</p>
    <div v-if="failure" role="alert"><p>{{ failure }}</p><button type="button" @click="load">重新读取</button></div>
    <article v-if="activity">
      <p>已发布活动 · {{ phases[activity.registrationPhase] }}</p>
      <h1>{{ activity.title }}</h1>
      <p>发起者：{{ activity.organizer.displayName }}</p>
      <p class="description">{{ activity.description }}</p>
      <dl>
        <dt>活动地点</dt><dd>{{ activity.location }}</dd>
        <dt>活动容量</dt><dd>{{ activity.capacity }} 人</dd>
        <dt>报名模式</dt><dd>{{ labels[activity.enrollmentMode] }}</dd>
        <dt>退出条件</dt><dd>{{ activity.exitPolicy === 'APPROVAL_REQUIRED' ? '退出须发起者审核' : '自由退出' }}</dd>
        <dt>报名开始（北京时间）</dt><dd>{{ time(activity.registrationOpensAt) }}</dd>
        <dt>报名截止（北京时间）</dt><dd>{{ time(activity.registrationClosesAt) }}</dd>
        <dt>活动开始（北京时间）</dt><dd>{{ time(activity.startsAt) }}</dd>
        <dt>活动结束（北京时间，可选）</dt><dd>{{ time(activity.endsAt) }}</dd>
        <dt>发布时间（北京时间）</dt><dd>{{ time(activity.publishedAt) }}</dd>
      </dl>
    </article>
    <p><RouterLink to="/drafts">我的活动草稿</RouterLink></p>
  </main>
</template>

<style scoped>
.activity-page { max-width: 820px; margin: 32px auto; padding: 0 24px; }
.description { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.8; }
dt { color: #526a61; margin-top: 16px; } dd { margin: 6px 0 0; }
</style>
