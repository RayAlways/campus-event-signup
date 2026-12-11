<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '../components/AppIcon.vue'
import ParticipationPanel from '../components/ParticipationPanel.vue'
import ActivityInformationEditor from '../components/ActivityInformationEditor.vue'
import { activityStage, participationHint, modeLabels, exitLabels, beijingTime } from '../activityDisplay.js'
import { readPublicActivity } from '../api/activities.js'
import { useSession } from '../composables/useSession.js'
const props = defineProps({ id: { type: String, required: true } })
const activity = ref(null), loading = ref(false), failure = ref(''), refreshing = ref(false), availabilityFailure = ref('')
const cancelled = computed(() => activity.value?.status === 'CANCELLED')
const editingAnnouncement = ref(false)
const announcementNotice = ref(''), announcementFeedback = ref(null)
const session = useSession()
let revision = 0
async function load() {
  const current = ++revision; loading.value = true; failure.value = ''; activity.value = null; refreshing.value = false; availabilityFailure.value = ''
  try { const data = await readPublicActivity(props.id); if (current === revision) activity.value = data }
  catch (error) { if (current === revision) failure.value = error.status === 404 ? '活动不存在或尚未发布。' : '暂时无法读取活动，请稍后重试。' }
  finally { if (current === revision) loading.value = false }
}
async function refreshAvailability() {
  const current = ++revision; refreshing.value = true; availabilityFailure.value = ''
  try { const data = await readPublicActivity(props.id); if (current === revision) activity.value = data }
  catch { if (current === revision) availabilityFailure.value = '活动信息暂时无法刷新，请重试。' }
  finally { if (current === revision) refreshing.value = false }
}
function openAnnouncementEditor() {
  announcementNotice.value = ''
  editingAnnouncement.value = true
}
async function announcementSaved(changed) {
  editingAnnouncement.value = false
  announcementNotice.value = changed ? '公告已保存，通知已发给变更前的成功名单。' : '没有变更。'
  if (changed) refreshAvailability()
  await nextTick()
  announcementFeedback.value?.focus()
}
watch(() => props.id, load, { immediate: true })
watch([() => props.id, () => session.state.status, () => session.state.user?.userId], () => {
  editingAnnouncement.value = false
  announcementNotice.value = ''
})
onBeforeUnmount(() => { ++revision })
</script>

<template>
  <main class="activity-page">
    <nav class="breadcrumb" aria-label="页面位置"><RouterLink to="/activities">活动广场</RouterLink><span>/</span><span>公开活动详情</span></nav>
    <div v-if="loading" class="panel empty-state" role="status"><AppIcon name="calendar" :size="35" /><p>正在读取活动…</p></div>
    <div v-if="failure" class="panel empty-state" role="alert"><AppIcon name="file" :size="38" /><h2>暂时无法查看活动</h2><p>{{ failure }}</p><button class="btn btn-secondary" type="button" @click="load"><AppIcon name="refresh" :size="15" />重新读取</button></div>
    <article v-if="activity" class="activity-layout">
      <div class="panel activity-main">
        <span class="status-badge" :class="{ 'is-published': !cancelled }"><AppIcon name="globe" :size="12" />{{ cancelled ? activityStage(activity) : '已发布活动 · ' + activityStage(activity) }}</span>
        <h1>{{ activity.title }}</h1>
        <p class="activity-organizer"><span class="user-avatar"><AppIcon name="users" :size="14" /></span>发起者：{{ activity.organizer.displayName }}</p>
        <section v-if="cancelled" class="activity-section" aria-labelledby="cancellation-reason">
          <h2 id="cancellation-reason">取消原因</h2>
          <p class="description">{{ activity.cancellationReason }}</p>
          <p class="field-help">取消于 {{ beijingTime(activity.cancelledAt) }}（北京时间）</p>
        </section>
        <section class="activity-section"><h2>活动介绍</h2><p class="description">{{ activity.description }}</p></section>
        <p v-if="announcementNotice" ref="announcementFeedback" class="review-notice" role="status" tabindex="-1">{{ announcementNotice }}</p>
        <section v-if="activity.announcement" class="activity-section" aria-labelledby="current-announcement">
          <h2 id="current-announcement">最新公告</h2>
          <p class="field-help">版本 {{ activity.announcement.announcementVersion }} · 发布于 {{ beijingTime(activity.announcement.publishedAt) }}（北京时间）</p>
          <p class="description">{{ activity.announcement.body }}</p>
        </section>
        <ActivityInformationEditor v-if="editingAnnouncement" :activity-id="props.id" kind="announcement"
          @close="editingAnnouncement = false" @announcement-saved="announcementSaved" />
        <section class="activity-section"><h2>时间安排 <span class="field-label-note">北京时间</span></h2><dl class="activity-timeline">
          <div><dt>报名开始</dt><dd>{{ beijingTime(activity.registrationOpensAt) }}</dd></div><div><dt>报名截止</dt><dd>{{ beijingTime(activity.registrationClosesAt) }}</dd></div>
          <div><dt>活动开始</dt><dd>{{ beijingTime(activity.startsAt) }}</dd></div><div><dt>活动结束（可选）</dt><dd>{{ beijingTime(activity.endsAt) }}</dd></div>
        </dl></section>
        <p class="field-help" style="margin-top: 28px">发布时间：{{ beijingTime(activity.publishedAt) }}（北京时间）</p>
      </div>
      <aside class="panel activity-sidebar" aria-label="活动参与信息">
        <p v-if="cancelled" class="confirmed-copy">历史成功 {{ activity.confirmedCount }} 人 · 原容量 {{ activity.capacity }} 人</p>
        <template v-else>
          <p class="capacity-label">剩余名额</p><p class="capacity-value">{{ refreshing || availabilityFailure ? '—' : activity.availableSeats }}<small>位</small></p><p class="confirmed-copy">已确认 {{ refreshing || availabilityFailure ? '待查询' : activity.confirmedCount }} 人 · 活动容量 {{ activity.capacity }} 人</p>
        </template>
        <p v-if="!refreshing && !availabilityFailure" class="participation-hint">{{ participationHint(activity) }}</p>
        <p v-if="refreshing" class="field-help" role="status">正在刷新活动名额…</p>
        <p v-if="availabilityFailure" class="field-error" role="alert">{{ availabilityFailure }}<button class="btn btn-quiet btn-small" type="button" @click="refreshAvailability">刷新活动信息</button></p>
        <ParticipationPanel :activity="activity" :availability-fresh="!refreshing && !availabilityFailure" @refresh="refreshAvailability">
          <template #management>
            <button v-if="!editingAnnouncement && (!cancelled || activity.announcement)" class="btn btn-secondary management-entry"
              type="button" :disabled="refreshing" @click="openAnnouncementEditor">
              {{ cancelled ? '查看公告版本' : activity.announcement ? '更新公告' : '发布公告' }}
            </button>
          </template>
        </ParticipationPanel>
        <dl class="activity-facts"><div><dt><AppIcon name="pin" :size="16" />活动地点</dt><dd>{{ activity.location }}</dd></div>
          <div><dt><AppIcon name="users" :size="16" />报名模式</dt><dd>{{ modeLabels[activity.enrollmentMode] }}</dd></div>
          <div><dt><AppIcon name="lock" :size="16" />退出条件</dt><dd>{{ exitLabels[activity.exitPolicy] }}</dd></div>
        </dl>
        <p class="field-help" v-if="activity.serverTime">状态读取于 {{ beijingTime(activity.serverTime) }}</p>
        <p class="share-note"><AppIcon name="globe" :size="14" />这是一份公开活动详情，<br />可以分享本页链接给同学。</p>
      </aside>
    </article>
  </main>
</template>
