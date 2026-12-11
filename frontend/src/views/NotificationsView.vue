<script setup>
import { inject } from 'vue'
import { RouterLink } from 'vue-router'
import { activityChangeLabels, beijingTime } from '../activityDisplay.js'
import AppIcon from '../components/AppIcon.vue'
import { notificationsKey } from '../composables/useNotifications.js'

const { actor, inbox, loading, failure, marking, refresh, markRead } = inject(notificationsKey)
</script>

<template>
  <main class="activity-page">
    <nav class="breadcrumb" aria-label="页面位置"><RouterLink to="/activities">活动广场</RouterLink><span>/</span><span>站内通知</span></nav>
    <header class="management-heading">
      <div><h1>站内通知</h1><p v-if="inbox" class="field-help">{{ inbox.unreadCount }} 条未读</p></div>
      <button v-if="actor" class="btn btn-secondary" type="button" :disabled="loading || Boolean(marking)" @click="refresh">
        <AppIcon name="refresh" :size="15" />刷新通知
      </button>
    </header>
    <section v-if="!actor" class="panel empty-state">
      <h2>请先登录</h2>
      <RouterLink class="btn btn-primary" :to="{ path: '/login', query: { returnTo: '/my/notifications' } }">登录后查看</RouterLink>
    </section>
    <p v-else-if="loading && !inbox" class="panel empty-state" role="status">正在读取通知…</p>
    <p v-if="failure" class="field-error" role="alert">{{ failure }}</p>
    <section v-if="inbox && !inbox.items.length" class="panel empty-state"><h2>暂无通知</h2></section>
    <div v-else-if="inbox" class="participation-records">
      <article v-for="item in inbox.items" :key="item.notificationId" class="panel participation-record">
        <header class="participation-record-header">
          <div>
            <span class="status-badge" :class="{ 'is-published': !item.readAt }">{{ item.readAt ? '已读' : '未读' }}</span>
            <h2>{{ activityChangeLabels[item.type] || '活动有变更' }}</h2>
            <p class="field-help">{{ beijingTime(item.createdAt) }} · 北京时间</p>
          </div>
          <RouterLink class="btn btn-secondary" :to="item.activityPath">查看活动 #{{ item.activityId }}</RouterLink>
        </header>
        <p class="description">{{ item.reason }}</p>
        <button v-if="!item.readAt" class="btn btn-quiet btn-small" type="button" :disabled="Boolean(marking)" @click="markRead(item.notificationId)">
          {{ marking === item.notificationId ? '正在标记…' : '标记已读' }}
        </button>
      </article>
    </div>
  </main>
</template>
