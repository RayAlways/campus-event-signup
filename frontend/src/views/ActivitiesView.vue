<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '../components/AppIcon.vue'
import { listPublicActivities } from '../api/activities.js'
import { activityStage, participationHint, modeLabels, exitLabels, beijingTime } from '../activityDisplay.js'
const items = ref([]), loading = ref(false), loaded = ref(false), failure = ref('')
let revision = 0
async function load() {
  if (loading.value) return
  const current = ++revision; loading.value = true; loaded.value = false; failure.value = ''; items.value = []
  try { const result = await listPublicActivities(); if (current === revision) { items.value = result.items; loaded.value = true } }
  catch { if (current === revision) failure.value = '暂时无法读取活动，请检查网络后重试。' }
  finally { if (current === revision) loading.value = false }
}
onMounted(load)
onBeforeUnmount(() => { ++revision })
</script>

<template>
  <main class="workspace discovery-page">
    <div class="page-heading">
      <div><p class="eyebrow">EXPLORE YOUR CAMPUS</p><h1>活动广场</h1><p class="intro">发现班级与社团的活动，找到下一次值得参与的相聚。</p></div>
      <div class="discovery-actions"><button class="btn btn-secondary" type="button" :disabled="loading" @click="load"><AppIcon name="refresh" :size="15" />刷新活动</button><RouterLink class="btn btn-primary" to="/drafts"><AppIcon name="plus" :size="16" />发起活动</RouterLink></div>
    </div>
    <p v-if="loaded" class="discovery-count">共 {{ items.length }} 场已发布活动 <span>已取消活动排在最后 · 时间均为北京时间</span></p>
    <div v-if="loading" class="panel empty-state" role="status"><AppIcon name="calendar" :size="38" /><h2>正在加载活动</h2><p>正在读取最新活动信息与名额。</p></div>
    <div v-else-if="failure" class="panel empty-state" role="alert"><AppIcon name="refresh" :size="38" /><h2>暂时无法读取活动</h2><p>{{ failure }}</p><button class="btn btn-secondary" type="button" @click="load">重新读取</button></div>
    <div v-else-if="loaded && !items.length" class="panel empty-state"><AppIcon name="calendar" :size="42" /><h2>暂无已发布活动</h2><p>新活动发布后会显示在这里。<br />也可以从一份草稿开始，筹备你自己的活动。</p><RouterLink class="btn btn-primary" to="/drafts">准备一场活动 <AppIcon name="arrow" :size="16" /></RouterLink></div>
    <div v-else class="activity-grid">
      <RouterLink v-for="activity in items" :key="activity.activityId" class="panel activity-card" :to="activity.detailUrl" :aria-label="'查看活动：' + activity.title">
        <div class="activity-card-top"><span class="status-badge" :class="{ 'is-published': activity.registrationPhase === 'OPEN' && !activity.hasStarted }">{{ activityStage(activity) }}</span><span class="activity-mode">{{ modeLabels[activity.enrollmentMode] }}</span></div>
        <h2>{{ activity.title }}</h2><p class="activity-card-organizer">{{ activity.organizer.displayName }} 发起</p>
        <p class="activity-card-description">{{ activity.description }}</p>
        <div class="activity-card-meta"><p><AppIcon name="calendar" :size="15" />{{ beijingTime(activity.startsAt) }} 开始</p><p><AppIcon name="pin" :size="15" />{{ activity.location }}</p></div>
        <div v-if="activity.status === 'CANCELLED'" class="activity-card-seats"><span>历史成功 {{ activity.confirmedCount }} 人 · 原容量 {{ activity.capacity }} 人</span></div>
        <template v-else>
          <div class="activity-card-seats"><strong>剩余 {{ activity.availableSeats }} 位</strong><span>{{ activity.confirmedCount }} / {{ activity.capacity }} 人已确认</span></div>
          <p class="activity-card-hint">{{ participationHint(activity) }}</p>
        </template>
        <div class="activity-card-footer"><span><AppIcon name="lock" :size="12" />{{ exitLabels[activity.exitPolicy] }}</span><span class="detail-link">查看详情 <AppIcon name="arrow" :size="15" /></span></div>
      </RouterLink>
    </div>
  </main>
</template>
