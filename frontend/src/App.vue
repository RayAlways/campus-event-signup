<script setup>
import { onMounted } from 'vue'
import { RouterLink, RouterView } from 'vue-router'
import { useSession } from './composables/useSession.js'
const session = useSession()
onMounted(session.restore)
</script>

<template>
  <header class="session-bar">
    <nav><RouterLink to="/drafts">我的草稿</RouterLink> · <RouterLink to="/login">登录</RouterLink> · <RouterLink to="/register">注册</RouterLink></nav>
    <span v-if="session.state.restoring">正在确认登录状态…</span>
    <span v-else-if="session.state.pending">{{ session.state.pendingAction === 'logout' ? '正在退出，请等待服务器确认…' : '正在登录，请等待服务器确认…' }}</span>
    <span v-else-if="session.state.status === 'unknown'">当前登录状态尚未确认。</span>
    <template v-else-if="session.state.user">
      <span data-session-user>{{ session.state.user.nickname }}（{{ session.state.user.username }}）</span>
      <button class="session-action" :disabled="session.state.pending" @click="session.logout">{{ session.state.pending ? '正在退出…' : '退出登录' }}</button>
    </template>
    <span v-else>当前尚未登录</span>
    <button class="session-action" :disabled="session.state.pending || session.state.restoring" @click="session.restore">确认当前身份</button>
    <p v-if="session.state.notice" role="status">{{ session.state.notice }}</p>
    <div v-if="session.state.failure" class="failure" role="alert">{{ session.state.failure }}
    </div>
  </header>
  <RouterView />
</template>

<style>
.session-bar { padding: 14px 24px; background: white; border-bottom: 1px solid #d8e4df; }
.session-bar nav { display: inline; margin-right: 24px; }
.session-action { width: auto; margin: 0 0 0 16px; padding: 8px 12px; }
.session-bar p { margin: 8px 0 0; }
a { color: #1c654e; }
</style>
