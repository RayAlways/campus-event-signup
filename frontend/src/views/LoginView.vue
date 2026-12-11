<script setup>
import AuthIntro from '../components/AuthIntro.vue'
import AppIcon from '../components/AppIcon.vue'
import { computed, nextTick, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useSession } from '../composables/useSession.js'
const props = defineProps({ returnTo: { type: String, default: '' } })
const returnPath = computed(() => props.returnTo === '/my/notifications' || /^\/activities\/[1-9][0-9]{0,18}(\/participation-management)?$/.test(props.returnTo) ? props.returnTo : null)
const returnLabel = computed(() => returnPath.value === '/my/notifications' ? '返回站内通知'
  : returnPath.value?.endsWith('/participation-management') ? '返回参加管理' : '返回活动继续报名')
const session = useSession()
const fields = reactive({ username: '', password: '' })
const errors = ref({}), failure = ref(''), requestId = ref(''), submitting = ref(false), form = ref(null)
async function submit() {
  if (submitting.value || session.state.pending) return
  submitting.value = true; errors.value = {}; failure.value = ''; requestId.value = ''
  try { await session.login({ ...fields }); fields.password = '' }
  catch (error) {
    errors.value = error.fields ?? {}; failure.value = error.message || '登录失败，请重试。'; requestId.value = error.requestId ?? ''
  } finally {
    submitting.value = false
    await nextTick()
    form.value?.querySelector('[aria-invalid="true"]')?.focus()
  }
}
</script>

<template>
  <main class="auth-page">
    <AuthIntro />
    <section class="auth-card" aria-labelledby="login-title">
      <p class="eyebrow">WELCOME BACK</p>
      <h1 id="login-title">登录你的账号</h1>
      <p class="intro">登录后，继续准备和管理你的活动。</p>
      <p v-if="session.state.pending || session.state.restoring" role="status">正在确认当前身份…</p>
      <div v-else-if="session.state.status === 'authenticated' && session.state.user" class="success" role="status">当前已登录：{{ session.state.user.nickname }}（{{ session.state.user.username }}）<p v-if="returnPath" style="margin-top: 10px"><RouterLink class="btn btn-primary btn-small" :to="returnPath">{{ returnLabel }} <AppIcon name="arrow" :size="14" /></RouterLink></p></div>
      <form v-else ref="form" @submit.prevent="submit" novalidate :aria-busy="submitting">
        <label for="username">用户名</label>
        <input id="username" name="username" v-model="fields.username" required autocomplete="username" autocapitalize="none"
          spellcheck="false" :disabled="submitting || session.state.pending" :aria-invalid="Boolean(errors.username)" aria-describedby="username-error" />
        <p v-if="errors.username" id="username-error" class="field-error">{{ errors.username }}</p>
        <label for="password">密码</label>
        <input id="password" name="password" v-model="fields.password" required type="password" autocomplete="current-password"
          :disabled="submitting || session.state.pending" :aria-invalid="Boolean(errors.password)" aria-describedby="password-help password-error" />
        <small id="password-help">密码中的空格会原样保留。</small>
        <p v-if="errors.password" id="password-error" class="field-error">{{ errors.password }}</p>
        <div v-if="failure" class="failure" role="alert"><p>{{ failure }}</p><small v-if="requestId">请求编号：{{ requestId }}</small></div>
        <button class="btn btn-primary form-submit" type="submit" :disabled="submitting || session.state.pending">{{ submitting ? '正在登录…' : '登录' }}</button>
      </form>
      <p class="auth-switch">还没有账号？<RouterLink to="/register">注册账号 <AppIcon name="arrow" :size="15" /></RouterLink></p>
    </section>
  </main>
</template>
