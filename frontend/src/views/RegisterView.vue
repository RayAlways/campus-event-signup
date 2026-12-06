<script setup>
import AuthIntro from '../components/AuthIntro.vue'
import AppIcon from '../components/AppIcon.vue'
import { reactive, ref, nextTick } from 'vue'
import { registerAccount, ApiError, SubmissionError } from '../api/auth.js'
import { useSession } from '../composables/useSession.js'
const session = useSession()

const fields = reactive({ username: '', nickname: '', password: '' })
const submitting = ref(false)
const errors = ref({})
const failure = ref('')
const requestId = ref('')
const registered = ref(null)
const form = ref(null)

async function submit() {
  if (submitting.value) return
  submitting.value = true
  errors.value = {}
  failure.value = ''
  requestId.value = ''
  registered.value = null
  try {
    registered.value = await registerAccount({ ...fields })
    fields.password = ''
  } catch (error) {
    if (error instanceof ApiError) {
      errors.value = error.fields
      failure.value = error.message
      requestId.value = error.requestId
    } else if (error instanceof SubmissionError) {
      failure.value = error.message
      requestId.value = error.requestId
    } else {
      failure.value = '无法确认注册结果，请检查网络后重试；若提示用户名已使用，请保留原账号信息。'
    }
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
    <section class="auth-card" aria-labelledby="title">
      <p class="eyebrow">JOIN YOUR CAMPUS</p>
      <h1 id="title">创建你的账号</h1>
      <p class="intro">创建账号，开始筹备你的第一场活动。</p>
      <div v-if="registered" class="success" role="status" data-registration-success>
        <strong>注册成功</strong>
        <p>账号：{{ registered.username }} · 昵称：{{ registered.nickname }}</p>
        <p>新账号已保存，未自动登录。</p>
        <p v-if="session.state.status === 'authenticated' && session.state.user">当前仍登录为：{{ session.state.user.nickname }}（{{ session.state.user.username }}）。</p>
        <p v-else-if="session.state.status === 'anonymous'">当前尚未登录。</p>
        <p v-else>当前登录状态尚未确认，请确认当前身份。</p>
        <a href="/login">前往登录</a>
      </div>
      <form v-else ref="form" @submit.prevent="submit" novalidate :aria-busy="submitting">
        <label for="username">用户名</label>
        <input id="username" v-model="fields.username" name="username" required autocomplete="username"
          autocapitalize="none" spellcheck="false" :disabled="submitting"
          :aria-invalid="Boolean(errors.username)" aria-describedby="username-help username-error" />
        <small id="username-help">3–32位英文字母、数字或下划线，不区分大小写</small>
        <p id="username-error" class="field-error" v-if="errors.username">{{ errors.username }}</p>
        <label for="nickname">昵称</label>
        <input id="nickname" v-model="fields.nickname" name="nickname" required autocomplete="nickname" :disabled="submitting"
          :aria-invalid="Boolean(errors.nickname)" aria-describedby="nickname-help nickname-error" />
        <small id="nickname-help">1–32个字符，供校园活动中展示</small>
        <p id="nickname-error" class="field-error" v-if="errors.nickname">{{ errors.nickname }}</p>
        <label for="password">密码</label>
        <input id="password" v-model="fields.password" name="password" required type="password" autocomplete="new-password" :disabled="submitting"
          :aria-invalid="Boolean(errors.password)" aria-describedby="password-help password-error" />
        <small id="password-help">至少8个字符，UTF-8最多72字节；空格会原样保留</small>
        <p id="password-error" class="field-error" v-if="errors.password">{{ errors.password }}</p>
        <div v-if="failure" class="failure" role="alert">
          <p>{{ failure }}</p><small v-if="requestId">请求编号：{{ requestId }}</small>
        </div>
        <button class="btn btn-primary form-submit" type="submit" :disabled="submitting">{{ submitting ? '正在注册…' : '注册账号' }}</button>
      </form>
      <p class="auth-switch">已有账号？<a href="/login">前往登录 <AppIcon name="arrow" :size="15" /></a></p>
    </section>
  </main>
</template>
