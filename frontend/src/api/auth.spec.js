import { it, expect, vi, afterEach } from 'vitest'
import { registerAccount, ApiError, SubmissionError, REQUEST_TIMEOUT_MS } from './auth.js'

const token = () => ({ ok: true, json: async () => ({ data: { token: 'test-token', headerName: 'X-CSRF-TOKEN' } }) })
afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers() })
it('obtains a current same-origin csrf token before sending only the three fields', async () => {
  const fetch = vi.fn().mockResolvedValueOnce(token())
    .mockResolvedValueOnce({ ok: true, json: async () => ({ data: { userId: '42', username: 'alice', nickname: 'Alice' } }) })
  vi.stubGlobal('fetch', fetch)
  const fields = { username: 'alice', nickname: 'Alice', password: 'password_123' }
  expect((await registerAccount(fields)).userId).toBe('42')
  expect(fetch.mock.calls[0][0]).toBe('/api/auth/csrf')
  expect(fetch.mock.calls[0][1]).toMatchObject({ credentials: 'same-origin', cache: 'no-store', signal: expect.any(AbortSignal) })
  expect(fetch.mock.calls[1][1]).toMatchObject({ method: 'POST', credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': 'test-token' }, body: JSON.stringify(fields) })
})
it('reports a token-service error as not submitted', async () => {
  const fetch = vi.fn().mockResolvedValue({ ok: false, json: async () => ({ error: { code: 'RETRYABLE_FAILURE', message: '稍后重试' }, requestId: 'example' }) })
  vi.stubGlobal('fetch', fetch)
  await expect(registerAccount({})).rejects.toMatchObject({ stage: 'csrf', requestId: 'example', message: expect.stringContaining('尚未提交') })
  expect(fetch).toHaveBeenCalledTimes(1)
})
it.each(['csrf', 'register'])('bounds a stalled %s fetch and aborts it', async stage => {
  vi.useFakeTimers()
  const fetch = vi.fn()
  if (stage === 'register') fetch.mockResolvedValueOnce(token())
  fetch.mockImplementation(() => new Promise(() => {}))
  vi.stubGlobal('fetch', fetch)
  const outcome = registerAccount({}).catch(error => error)
  await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS)
  const error = await outcome
  expect(error).toBeInstanceOf(SubmissionError)
  expect(error.stage).toBe(stage)
  expect(error.message).toContain(stage === 'csrf' ? '尚未提交' : '无法确认注册结果')
  expect(fetch.mock.calls.at(-1)[1].signal.aborted).toBe(true)
  expect(fetch).toHaveBeenCalledTimes(stage === 'csrf' ? 1 : 2)
  expect(vi.getTimerCount()).toBe(0)
})
it('bounds a response body that never finishes', async () => {
  vi.useFakeTimers()
  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(token()).mockResolvedValueOnce({ ok: true, json: () => new Promise(() => {}) }))
  const outcome = registerAccount({}).catch(error => error)
  await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS)
  expect(await outcome).toMatchObject({ stage: 'register' })
  expect(vi.getTimerCount()).toBe(0)
})
it('preserves definite registration field errors', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(token()).mockResolvedValueOnce({ ok: false,
    json: async () => ({ error: { code: 'USERNAME_TAKEN', message: '已使用', details: { fields: { username: '已使用' } } }, requestId: 'conflict' }) }))
  await expect(registerAccount({})).rejects.toBeInstanceOf(ApiError)
})
it('encodes login credentials in the form body and obtains a fresh token for logout', async () => {
  const { loginAccount, logoutAccount } = await import('./auth.js')
  const fetch = vi.fn().mockResolvedValueOnce(token()).mockResolvedValueOnce({ ok: true, json: async () => ({ data: { userId: '42' } }) })
    .mockResolvedValueOnce(token()).mockResolvedValueOnce({ ok: true, json: async () => ({ data: { authenticated: false } }) })
  vi.stubGlobal('fetch', fetch)
  await loginAccount({ username: ' Alice ', password: '  pass+&word  ' }); await logoutAccount()
  expect(fetch.mock.calls[1][0]).toBe('/api/auth/login')
  expect(new URLSearchParams(fetch.mock.calls[1][1].body).get('password')).toBe('  pass+&word  ')
  expect(fetch.mock.calls[1][1].headers['Content-Type']).toBe('application/x-www-form-urlencoded')
  expect(fetch.mock.calls[2][0]).toBe('/api/auth/csrf')
  expect(fetch.mock.calls[3][1]).toMatchObject({ method: 'POST', credentials: 'same-origin', cache: 'no-store' })
})
it.each(['login', 'logout'])('bounds an uncertain %s request with feedback specific to that operation', async action => {
  vi.useFakeTimers()
  const auth = await import('./auth.js')
  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(token()).mockImplementation(() => new Promise(() => {})))
  const outcome = (action === 'login' ? auth.loginAccount({ username: 'alice', password: 'original' }) : auth.logoutAccount()).catch(error => error)
  await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS)
  expect(await outcome).toMatchObject({ stage: action, message: expect.stringContaining(action === 'login' ? '无法确认登录结果' : '无法确认退出结果') })
  expect(vi.getTimerCount()).toBe(0)
})
it('passes through an authenticated endpoint 401 with its HTTP status', async () => {
  const { currentUser } = await import('./auth.js')
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 401, json: async () => ({ error: { code: 'UNAUTHENTICATED', message: '请先登录' }, requestId: 'example' }) }))
  await expect(currentUser()).rejects.toMatchObject({ status: 401, code: 'UNAUTHENTICATED' })
})
