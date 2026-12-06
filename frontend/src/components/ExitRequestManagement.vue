<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { useSession } from '../composables/useSession.js'
import { readExitRequests } from '../api/exitRequests.js'
import { beijingTime } from '../activityDisplay.js'
const props = defineProps({ activityId: { type: String, required: true } })
const session = useSession(), result = ref(null), loading = ref(false), failure = ref('')
let revision = 0
async function load() {
  const ticket = ++revision, actor = session.state.user?.userId
  result.value = null; failure.value = ''; loading.value = false
  if (session.state.status !== 'authenticated' || !actor) return
  loading.value = true
  try {
    const data = await readExitRequests(props.activityId)
    if (ticket === revision && actor === session.state.user?.userId && session.state.status === 'authenticated') result.value = data
  } catch (error) {
    if (ticket !== revision || actor !== session.state.user?.userId) return
    failure.value = error.status === 403 ? '你没有权限查看这场活动的退出申请。' : error.message || '暂时无法读取退出申请。'
    if (error.status === 401) session.restore?.()
  } finally { if (ticket === revision) loading.value = false }
}
watch([() => props.activityId, () => session.state.user?.userId, () => session.state.status], load, { immediate: true })
onBeforeUnmount(() => { ++revision })
</script>

<template>
  <section class="exit-request-management" aria-label="私人退出申请">
    <div class="exit-request-heading"><h2>退出申请</h2><button type="button" class="btn btn-secondary exit-requests-refresh" :disabled="loading" @click="load">刷新退出申请</button></div>
    <p class="field-help">退出理由仅申请人和本活动发起者可见；退出待审核仍在名单中占位。</p>
    <p v-if="loading" role="status">正在读取退出申请…</p>
    <p v-else-if="failure" class="field-error" role="alert">{{ failure }}</p>
    <template v-else-if="result">
      <p v-if="result.processingClosed" class="editor-warning">活动已开始，未处理请求保留，处理已截止。</p>
      <p v-if="!result.items.length" class="management-empty">当前没有退出申请记录。</p>
      <table v-else class="management-table exit-requests-table">
        <thead><tr><th>申请人</th><th>退出申请状态</th><th>退出理由</th><th>时间与记录</th></tr></thead>
        <tbody><tr v-for="item in result.items" :key="item.exitRequestId">
          <td>{{ item.nickname }}<small>{{ item.username }}</small></td>
          <td>{{ item.state === 'PENDING' ? '退出待审核，仍报名成功' : item.state === 'WITHDRAWN' ? '退出申请已撤回' : '历史退出请求' }}</td>
          <td class="exit-request-reason">{{ item.reason }}</td>
          <td><span>提交于 {{ beijingTime(item.submittedAt) }}</span><small v-if="item.resolvedAt">处理于 {{ beijingTime(item.resolvedAt) }}</small><details><summary>记录详情</summary><small>退出申请 #{{ item.exitRequestId }} · 版本 {{ item.version }}</small><small>报名记录 #{{ item.attemptId }} · 版本 {{ item.attemptVersion }}</small></details></td>
        </tr></tbody>
      </table>
    </template>
  </section>
</template>
