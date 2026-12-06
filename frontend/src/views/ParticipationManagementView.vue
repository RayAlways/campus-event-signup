<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useSession } from '../composables/useSession.js'
import { readParticipationManagement } from '../api/participationManagement.js'
import { beijingTime, activityStage, modeLabels } from '../activityDisplay.js'
import AppIcon from '../components/AppIcon.vue'
const props = defineProps({ id: { type: String, required: true } })
const session = useSession(), data = ref(null), loading = ref(false), failure = ref(''), view = ref('applications')
const authenticated = computed(() => session.state.status === 'authenticated' && Boolean(session.state.user))
const loginTarget = computed(() => ({ path: '/login', query: { returnTo: '/activities/' + props.id + '/participation-management' } }))
const states = { PENDING: '待审核，尚未报名成功', CONFIRMED: '报名成功', WAITLISTED: '候补中', REJECTED: '申请已拒绝', WITHDRAWN: '申请已撤回', EXITED: '已退出', CLOSED_ACTIVITY_CANCELLED: '活动已取消' }
let revision = 0
async function load() {
  const ticket = ++revision, actor = session.state.user?.userId
  data.value = null; failure.value = ''; loading.value = false
  if (!authenticated.value) return
  loading.value = true
  try {
    const result = await readParticipationManagement(props.id)
    if (ticket === revision && authenticated.value && actor === session.state.user?.userId) data.value = result
  } catch (error) {
    if (ticket !== revision || actor !== session.state.user?.userId) return
    failure.value = error.status === 401 ? '登录已失效，请重新登录后查看。' : error.status === 403 ? '你没有权限查看这场活动的申请与名单。'
      : error.status === 404 ? '活动不存在或不可见。' : error.code === 'ACTIVITY_NOT_PUBLISHED' ? '活动尚未发布，暂不能查看参加管理。' : '暂时无法读取申请与名单，请稍后重试。'
    if (error.status === 401) session.restore?.()
  } finally { if (ticket === revision) loading.value = false }
}
watch([() => props.id, () => session.state.user?.userId ?? null, () => session.state.status], () => { view.value = 'applications'; load() }, { immediate: true })
onBeforeUnmount(() => { ++revision })
</script>

<template>
  <main class="activity-page management-page">
    <nav class="breadcrumb" aria-label="页面位置"><RouterLink to="/activities">活动广场</RouterLink><span>/</span><RouterLink :to="'/activities/' + props.id">活动详情</RouterLink><span>/</span><span>参加管理</span></nav>
    <section v-if="!authenticated" class="panel empty-state"><AppIcon name="lock" :size="35" /><h1>请先登录</h1><p>申请与名单仅活动发起者可见。</p><RouterLink class="btn btn-primary" :to="loginTarget">登录后管理活动</RouterLink></section>
    <section v-else-if="loading" class="panel empty-state" role="status"><p>正在读取申请与名单…</p></section>
    <section v-else-if="failure" class="panel empty-state" role="alert"><h1>暂时无法查看参加管理</h1><p>{{ failure }}</p><button class="btn btn-secondary" type="button" @click="load">重新读取</button></section>
    <template v-else-if="data">
      <header class="management-heading"><div><p class="eyebrow">活动参加管理</p><h1>{{ data.activity.title }}</h1><p class="field-help">{{ modeLabels[data.activity.enrollmentMode] }} · {{ activityStage(data.activity) }}</p></div><button class="btn btn-secondary management-refresh" type="button" @click="load"><AppIcon name="refresh" :size="15" />刷新申请与名单</button></header>
      <section class="management-summary" aria-label="活动人数汇总">
        <div class="panel"><span>活动容量</span><strong data-summary="capacity">{{ data.summary.capacity }}</strong></div>
        <div class="panel"><span>当前成功</span><strong data-summary="confirmed">{{ data.summary.confirmedCount }}</strong></div>
        <div class="panel"><span>待审核</span><strong data-summary="pending">{{ data.summary.pendingCount }}</strong></div>
        <div class="panel"><span>剩余名额</span><strong data-summary="available">{{ data.summary.availableSeats }}</strong></div>
      </section>
      <p v-if="data.activity.hasStarted" class="editor-warning" role="status">处理已截止：活动已开始，未处理申请保留原状态。</p>
      <section class="panel management-records">
        <div class="management-tabs" aria-label="参加管理视图"><button type="button" :aria-pressed="view === 'applications'" @click="view = 'applications'">申请记录（{{ data.applications.length }}）</button><button type="button" :aria-pressed="view === 'roster'" @click="view = 'roster'">当前成功名单（{{ data.roster.length }}）</button></div>
        <template v-if="view === 'applications'">
          <p class="field-help management-note">按原提交时间和受理序号排列。待审核不代表报名成功；历史记录不会计入当前人数。</p>
          <p v-if="!data.applications.length" class="management-empty">暂时没有参加申请。</p>
          <table v-else class="management-table application-table"><thead><tr><th scope="col">用户名</th><th scope="col">昵称</th><th scope="col">报名状态</th><th scope="col">原提交时间（北京时间）</th><th scope="col">记录类型</th></tr></thead><tbody><tr v-for="item in data.applications" :key="item.attemptId"><td>{{ item.username }}</td><td>{{ item.nickname }}</td><td><span class="management-state" :class="{ 'is-pending': item.state === 'PENDING' }">{{ states[item.state] || '状态待确认' }}</span></td><td>{{ beijingTime(item.submittedAt) }}</td><td>{{ item.isCurrent ? '当前记录' : '历史记录' }}</td></tr></tbody></table>
        </template>
        <template v-else><p class="field-help management-note">只列出当前报名成功、实际占用名额的参加者。</p><p v-if="!data.roster.length" class="management-empty">当前没有报名成功的参加者。</p><table v-else class="management-table roster-table"><thead><tr><th scope="col">用户名</th><th scope="col">昵称</th><th scope="col">报名状态</th></tr></thead><tbody><tr v-for="item in data.roster" :key="item.attemptId"><td>{{ item.username }}</td><td>{{ item.nickname }}</td><td>{{ states[item.state] || '状态待确认' }}</td></tr></tbody></table></template>
        <p class="management-read-time">数据读取于 {{ beijingTime(data.activity.serverTime) }} · 切换视图使用本次同一份数据</p>
      </section>
    </template>
  </main>
</template>
