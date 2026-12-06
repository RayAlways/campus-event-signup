import { reactive, readonly } from 'vue'
import * as auth from '../api/auth.js'

export function createSession() {
  const state = reactive({ user: null, status: 'unknown', restoring: false, pending: false, pendingAction: '', notice: '', failure: '' })
  let revision = 0
  const loginPrompt = '请登录后继续。'
  async function restore() {
    const current = ++revision
    state.restoring = true
    state.pending = false; state.pendingAction = ''
    state.status = 'unknown'
    state.failure = ''; state.notice = ''
    try {
      const user = await auth.currentUser()
      if (revision === current) { state.user = user; state.status = 'authenticated' }
    } catch (error) {
      if (revision !== current) return
      state.user = null
      if (error.code === 'UNAUTHENTICATED') { state.status = 'anonymous'; state.notice = loginPrompt }
      else state.failure = '暂时无法确认当前身份，请检查网络后重试。'
    } finally { if (revision === current) state.restoring = false }
  }
  async function renewToken(current) {
    try { await auth.refreshCsrf() } catch {
      if (revision === current) state.failure = '安全令牌获取失败，下次操作请重试。'
    }
  }
  async function login(fields) {
    const current = ++revision
    state.pending = true; state.pendingAction = 'login'
    state.restoring = false
    state.failure = ''; state.notice = ''
    try {
      const user = await auth.loginAccount(fields)
      if (revision === current) {
        state.user = user; state.status = 'authenticated'; state.notice = '登录成功。'
        state.pending = false; state.pendingAction = ''
        await renewToken(current)
      }
    } catch (error) {
      if (revision === current) {
        if (error.status === 401) { state.user = null; state.status = 'anonymous'; state.notice = loginPrompt }
        else if (!(error instanceof auth.ApiError) && error.stage !== 'csrf') {
          state.user = null; state.status = 'unknown'; state.failure = error.message
        }
      }
      throw error
    } finally { if (revision === current) { state.pending = false; state.pendingAction = '' } }
  }
  async function logout() {
    const current = ++revision
    state.pending = true; state.pendingAction = 'logout'; state.restoring = false
    state.failure = ''; state.notice = ''
    try {
      await auth.logoutAccount()
      if (revision === current) {
        state.user = null; state.status = 'anonymous'; state.notice = '已退出登录。'
        state.pending = false; state.pendingAction = ''
        await renewToken(current)
      }
    } catch (error) {
      if (revision !== current) return
      state.user = null; state.status = 'unknown'; state.restoring = true
      // Reconcile uncertain or rejected logout with the server, never with an old local identity.
      try {
        const user = await auth.currentUser()
        if (revision === current) { state.user = user; state.status = 'authenticated' }
      } catch (identityError) {
        if (revision !== current) return
        if (identityError.code === 'UNAUTHENTICATED') { state.status = 'anonymous'; state.notice = loginPrompt }
      }
      if (revision === current) state.failure = error.message
    } finally {
      if (revision === current) { state.pending = false; state.pendingAction = ''; state.restoring = false }
    }
  }
  return { state: readonly(state), restore, login, logout }
}

const session = createSession()
export const useSession = () => session
