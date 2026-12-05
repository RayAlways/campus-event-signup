import { it, expect, vi, afterEach } from 'vitest'
import { createSession } from './useSession.js'
import * as auth from '../api/auth.js'
const alice = { userId: '9007199254740993', username: 'alice', nickname: '<img src=x>' }
const bob = { userId: '2', username: 'bob', nickname: 'Bob' }
const deferred = () => { let resolve; return { promise: new Promise(done => { resolve = done }), resolve: value => resolve(value) } }
afterEach(() => vi.restoreAllMocks())
it('restores the server identity and clears it on expiry with a request to log in again', async () => {
  vi.spyOn(auth, 'currentUser').mockResolvedValueOnce(alice).mockRejectedValueOnce(new auth.ApiError({ code: 'UNAUTHENTICATED', message: '请先登录' }, 'id', 401))
  const session = createSession()
  await session.restore(); expect(session.state.user).toEqual(alice)
  await session.restore(); expect(session.state.user).toBeNull(); expect(session.state.notice).toContain('请登录')
})
it('shows an identity lookup failure without claiming the account is authenticated', async () => {
  vi.spyOn(auth, 'currentUser').mockRejectedValue(new TypeError('offline'))
  const session = createSession(); await session.restore()
  expect(session.state.user).toBeNull(); expect(session.state.failure).toContain('无法确认当前身份')
})
it('an old identity response cannot overwrite a subsequent logout', async () => {
  const old = deferred()
  vi.spyOn(auth, 'currentUser').mockReturnValue(old.promise)
  vi.spyOn(auth, 'logoutAccount').mockResolvedValue({ authenticated: false })
  vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({})
  const session = createSession(); const restoring = session.restore(); await session.logout()
  old.resolve(alice); await restoring
  expect(session.state.user).toBeNull(); expect(session.state.notice).toContain('已退出')
})
it('a failed logout reconciliation cannot overwrite a newer login', async () => {
  const stale = deferred()
  vi.spyOn(auth, 'logoutAccount').mockRejectedValue(new TypeError('offline'))
  const lookup = vi.spyOn(auth, 'currentUser').mockReturnValue(stale.promise)
  vi.spyOn(auth, 'loginAccount').mockResolvedValue(bob)
  vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({})
  const session = createSession(); const loggingOut = session.logout()
  await vi.waitFor(() => expect(lookup).toHaveBeenCalledOnce())
  await session.login({ username: 'bob', password: 'original' })
  stale.resolve(alice); await loggingOut
  expect(session.state.user).toEqual(bob); expect(session.state.failure).toBe('')
})
it('a rejected stale reconciliation also cannot clear a newer login', async () => {
  let reject
  const stale = new Promise((resolve, fail) => { reject = fail })
  vi.spyOn(auth, 'logoutAccount').mockRejectedValue(new TypeError('offline'))
  const lookup = vi.spyOn(auth, 'currentUser').mockReturnValue(stale)
  vi.spyOn(auth, 'loginAccount').mockResolvedValue(bob); vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({})
  const session = createSession(); const loggingOut = session.logout()
  await vi.waitFor(() => expect(lookup).toHaveBeenCalledOnce())
  await session.login({ username: 'bob', password: 'original' })
  reject(new auth.ApiError({ code: 'UNAUTHENTICATED', message: 'expired' }, 'id', 401)); await loggingOut
  expect(session.state.user).toEqual(bob)
})
it('failed logout rechecks the server and reports the failure', async () => {
  vi.spyOn(auth, 'logoutAccount').mockRejectedValue(new auth.SessionError('logout', 'csrf', new Error('offline')))
  vi.spyOn(auth, 'currentUser').mockResolvedValue(alice)
  const session = createSession(); await session.logout()
  expect(session.state.user).toEqual(alice); expect(session.state.failure).toContain('尚未提交退出')
})
it('login and logout refresh csrf without losing a confirmed result if refresh fails', async () => {
  vi.spyOn(auth, 'loginAccount').mockResolvedValue(alice)
  vi.spyOn(auth, 'logoutAccount').mockResolvedValue({ authenticated: false })
  const refresh = vi.spyOn(auth, 'refreshCsrf').mockRejectedValue(new TypeError('offline'))
  const session = createSession(); await session.login({ username: 'alice', password: '  password  ' })
  expect(session.state.user).toEqual(alice); expect(session.state.failure).toContain('安全令牌')
  await session.logout(); expect(session.state.user).toBeNull(); expect(refresh).toHaveBeenCalledTimes(2)
})

it('prompts an anonymous first-page visitor without guessing a prior session', async () => {
  vi.spyOn(auth, 'currentUser').mockRejectedValue(new auth.ApiError({ code: 'UNAUTHENTICATED', message: '请先登录' }, 'id', 401))
  const session = createSession(); await session.restore()
  expect(session.state.status).toBe('anonymous'); expect(session.state.notice).toBe('请登录后继续。')
})
it('clears an obsolete success notice when identity lookup fails', async () => {
  vi.spyOn(auth, 'loginAccount').mockResolvedValue(alice); vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({})
  vi.spyOn(auth, 'currentUser').mockRejectedValue(new TypeError('offline'))
  const session = createSession(); await session.login({})
  expect(session.state.notice).toContain('登录成功')
  await session.restore()
  expect(session.state.notice).toBe(''); expect(session.state.status).toBe('unknown')
  expect(session.state.user).toBeNull()
})
it('marks an uncertain login as unknown until server identity confirmation succeeds', async () => {
  vi.spyOn(auth, 'loginAccount').mockRejectedValue(new auth.SessionError('login', 'login', new Error('timeout')))
  vi.spyOn(auth, 'currentUser').mockResolvedValue(alice)
  const session = createSession(); await expect(session.login({})).rejects.toBeInstanceOf(auth.SessionError)
  expect(session.state.status).toBe('unknown'); expect(session.state.failure).toContain('无法确认登录结果')
  await session.restore(); expect(session.state.user).toEqual(alice); expect(session.state.status).toBe('authenticated')
})
it('retains the confirmed identity while logout awaits a server result', async () => {
  const pending = deferred()
  vi.spyOn(auth, 'currentUser').mockResolvedValue(alice)
  vi.spyOn(auth, 'logoutAccount').mockReturnValue(pending.promise); vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({})
  const session = createSession(); await session.restore(); const loggingOut = session.logout()
  expect(session.state.user).toEqual(alice); expect(session.state.status).toBe('authenticated')
  expect(session.state.pendingAction).toBe('logout'); expect(session.state.notice).toBe('')
  pending.resolve({ authenticated: false }); await loggingOut
  expect(session.state.status).toBe('anonymous'); expect(session.state.user).toBeNull()
})
it('keeps an uncertain logout unknown when identity reconciliation also fails', async () => {
  vi.spyOn(auth, 'logoutAccount').mockRejectedValue(new auth.SessionError('logout', 'logout', new Error('timeout')))
  vi.spyOn(auth, 'currentUser').mockRejectedValue(new TypeError('offline'))
  const session = createSession(); await session.logout()
  expect(session.state.status).toBe('unknown'); expect(session.state.notice).toBe('')
  expect(session.state.pending).toBe(false); expect(session.state.failure).toContain('无法确认退出结果')
})

it.each(['login', 'logout'])('shows a confirmed %s result while csrf refresh is still pending', async action => {
  const token = deferred()
  vi.spyOn(auth, 'loginAccount').mockResolvedValue(alice)
  vi.spyOn(auth, 'logoutAccount').mockResolvedValue({ authenticated: false })
  const refresh = vi.spyOn(auth, 'refreshCsrf').mockReturnValue(token.promise)
  const session = createSession(); const operation = session[action]({})
  await vi.waitFor(() => expect(refresh).toHaveBeenCalledOnce())
  expect(session.state.pending).toBe(false)
  expect(session.state.status).toBe(action === 'login' ? 'authenticated' : 'anonymous')
  expect(session.state.notice).toContain(action === 'login' ? '登录成功' : '已退出')
  token.resolve({}); await operation
})
