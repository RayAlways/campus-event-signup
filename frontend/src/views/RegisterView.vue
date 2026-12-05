<script setup>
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
  <main class="page">
    <section class="card" aria-labelledby="title">
      <p class="eyebrow">校园活动报名</p>
      <h1 id="title">创建你的账号</h1>
      <p class="intro">填写以下信息，建立你的校园活动账号。</p>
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
        <button type="submit" :disabled="submitting">{{ submitting ? '正在注册…' : '注册账号' }}</button>
      </form>
      <p><a href="/login">已有账号？前往登录</a></p>
    </section>
  </main>
</template>

<style>
:root { font-family: system-ui, 'Microsoft YaHei', sans-serif; color: #183b35; background: #f1f5f2; font-synthesis: none; }
* { box-sizing: border-box; }
body { margin: 0; }
.page { min-height: 100vh; display: grid; place-items: center; padding: 40px 20px; }
.card { width: min(100%, 480px); background: white; border: 1px solid #d8e4df; border-radius: 18px; padding: 36px; box-shadow: 0 12px 45px #163a3010; }
.eyebrow { color: #39725e; font-size: 14px; letter-spacing: .12em; }
h1 { font-size: 28px; margin: 12px 0; }
.intro { color: #67766f; line-height: 1.7; margin-bottom: 28px; }
label { display: block; font-weight: 600; margin: 22px 0 8px; }
input { display: block; width: 100%; padding: 12px; border: 1px solid #aebfb6; border-radius: 7px; font: inherit; }
input:focus { outline: 3px solid #d4e9de; border-color: #28785b; }
input[aria-invalid='true'] { border-color: #a5352a; }
small { display: block; color: #69796f; font-size: 12px; margin-top: 7px; line-height: 1.6; }
button { margin-top: 26px; width: 100%; padding: 13px; border: 0; border-radius: 7px; background: #1c654e; color: white; font: inherit; font-weight: 600; cursor: pointer; }
button:disabled { opacity: .6; cursor: wait; }
.field-error, .failure { color: #9b3028; font-size: 14px; }
.failure, .success { border-radius: 7px; padding: 12px 16px; margin-top: 18px; background: #fcf0ec; overflow-wrap: anywhere; }
.success { background: #e9f5ed; line-height: 1.7; }
@media (max-width: 500px) { .card { padding: 26px 22px; } }
</style>