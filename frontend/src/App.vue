<script setup>
import { inject, onBeforeUnmount, onMounted, provide, watch } from 'vue'
import { RouterLink, RouterView, routeLocationKey } from 'vue-router'
import { useSession } from './composables/useSession.js'
import { createNotifications, notificationsKey } from './composables/useNotifications.js'
import AppIcon from './components/AppIcon.vue'
const session = useSession()
const route = inject(routeLocationKey, null)
const notifications = createNotifications(session)
const { actor, inbox, reset, refresh } = notifications
provide(notificationsKey, notifications)
watch([actor, () => session.state.pending], () => { reset(); refresh() }, { immediate: true })
watch(() => route?.path, refresh)
onMounted(() => {
  session.restore()
  window.addEventListener('focus', refresh)
})
onBeforeUnmount(() => {
  window.removeEventListener('focus', refresh)
  reset()
})
</script>

<template>
  <div class="app-shell">
    <header class="topbar">
      <div class="topbar-inner">
        <RouterLink class="brand" to="/activities" aria-label="校园活动工作台">
          <span class="brand-mark"><AppIcon name="grid" :size="21" /></span>
          <span class="brand-copy">校园活动<small>CAMPUS EVENTS</small></span>
        </RouterLink>
        <nav class="primary-nav" aria-label="主导航"><RouterLink to="/activities"><AppIcon name="grid" :size="17" /> 活动广场</RouterLink><RouterLink to="/my/participations"><AppIcon name="users" :size="17" /> 我的报名</RouterLink><RouterLink to="/drafts"><AppIcon name="file" :size="17" /> 我的草稿</RouterLink><RouterLink v-if="actor" to="/my/notifications">站内通知 <span v-if="inbox?.unreadCount" class="notification-count" :aria-label="inbox.unreadCount + ' 条未读'">{{ inbox.unreadCount }}</span></RouterLink></nav>
        <div class="account-area">
          <span v-if="session.state.restoring" class="account-state">正在确认登录状态…</span>
          <span v-else-if="session.state.pending" class="account-state">{{ session.state.pendingAction === 'logout' ? '正在退出，请等待服务器确认…' : '正在登录，请等待服务器确认…' }}</span>
          <span v-else-if="session.state.status === 'unknown'" class="account-state">当前登录状态尚未确认。</span>
          <template v-else-if="session.state.user">
            <span class="account-user" data-session-user :title="session.state.user.nickname + '（' + session.state.user.username + '）'"><span class="user-avatar"><AppIcon name="users" :size="16" /></span>{{ session.state.user.nickname }}<small>（{{ session.state.user.username }}）</small></span>
            <button class="btn btn-quiet btn-small" :disabled="session.state.pending" @click="session.logout">退出登录</button>
          </template>
          <span v-else class="account-state">当前尚未登录</span>
          <button class="btn btn-quiet btn-small identity-action" :disabled="session.state.pending || session.state.restoring" @click="session.restore"><AppIcon name="refresh" :size="14" />确认当前身份</button>
          <nav v-if="!session.state.user" class="auth-nav" aria-label="账号入口"><RouterLink class="login-link" to="/login">登录</RouterLink><RouterLink class="btn btn-primary btn-small" to="/register">注册</RouterLink></nav>
        </div>
      </div>
    </header>
    <div v-if="session.state.failure || (session.state.notice && session.state.notice !== '请登录后继续。')" class="session-feedback">
      <p v-if="session.state.notice && session.state.notice !== '请登录后继续。'" class="notice-inline" role="status"><AppIcon name="check" :size="15" />{{ session.state.notice }}</p>
      <p v-if="session.state.failure" class="failure" role="alert">{{ session.state.failure }}</p>
    </div>
    <RouterView />
    <footer class="site-footer"><span>校园活动工作台</span><span>为班级与社团的每一次相聚</span></footer>
  </div>
</template>

<style scoped>
.notification-count {
  border-radius: 999px;
  background: #2458be;
  color: #fff;
  padding: 1px 7px;
  font-size: 12px;
}
</style>
