import { describe, it, expect, vi, afterEach, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import RegisterView from '../views/RegisterView.vue'
import { ApiError, SubmissionError } from '../api/auth.js'
import * as auth from '../api/auth.js'
import * as sessions from '../composables/useSession.js'
beforeEach(() => vi.spyOn(sessions, 'useSession').mockReturnValue({ state: { user: null, status: 'anonymous' } }))

async function fill(wrapper) {
  await wrapper.get('#username').setValue(' Alice_1 ')
  await wrapper.get('#nickname').setValue('同学🌱')
  await wrapper.get('#password').setValue('  password  ')
}
afterEach(() => vi.restoreAllMocks())
describe('registration form', () => {
  it('submits original fields once and shows saved account without login', async () => {
    let finish
    const pending = new Promise(resolve => { finish = resolve })
    const call = vi.spyOn(auth, 'registerAccount').mockReturnValue(pending)
    const wrapper = mount(RegisterView)
    await fill(wrapper)
    await wrapper.get('form').trigger('submit')
    await wrapper.get('form').trigger('submit')
    expect(call).toHaveBeenCalledTimes(1)
    expect(call).toHaveBeenCalledWith({ username: ' Alice_1 ', nickname: '同学🌱', password: '  password  ' })
    expect(wrapper.get('button').element.disabled).toBe(true)
    finish({ userId: '9007199254740993', username: 'alice_1', nickname: '同学🌱' })
    await flushPromises()
    expect(wrapper.get('[role=status]').text()).toContain('注册成功')
    expect(wrapper.text()).toContain('当前尚未登录')
    expect(wrapper.find('form').exists()).toBe(false)
    wrapper.unmount()
    const fresh = mount(RegisterView)
    expect(fresh.find('[role=status]').exists()).toBe(false)
    expect(fresh.get('#username').element.value).toBe('')
    expect(call).toHaveBeenCalledTimes(1)
  })
  it('keeps correctable fields and focuses the first invalid field after re-enabling inputs', async () => {
    vi.spyOn(auth, 'registerAccount').mockRejectedValue(new ApiError({ code: 'VALIDATION_ERROR', message: '请检查输入',
      details: { fields: { username: '用户名非法', password: '密码太短' } } }, 'request-example'))
    const wrapper = mount(RegisterView, { attachTo: document.body })
    await fill(wrapper)
    for (const id of ['username', 'nickname', 'password']) expect(wrapper.get('#' + id).attributes('required')).toBeDefined()
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(document.activeElement).toBe(wrapper.get('#username').element)
    expect(wrapper.get('#username').element.disabled).toBe(false)
    expect(wrapper.get('#username').element.value).toBe(' Alice_1 ')
    expect(wrapper.get('#nickname').element.value).toBe('同学🌱')
    expect(wrapper.get('#username-error').text()).toBe('用户名非法')
    expect(wrapper.get('[role=alert]').text()).toContain('request-example')
    expect(wrapper.find('[role=status]').exists()).toBe(false)
    expect(wrapper.get('button').element.disabled).toBe(false)
    wrapper.unmount()
  })
  it('allows an intentional retry after conflict or network failure without auto resubmission', async () => {
    const call = vi.spyOn(auth, 'registerAccount').mockRejectedValueOnce(new ApiError({ code: 'USERNAME_TAKEN',
      message: '该用户名已被使用', details: { fields: { username: '该用户名已被使用' } } }, 'conflict-request'))
      .mockRejectedValueOnce(new TypeError('network'))
    const wrapper = mount(RegisterView)
    await fill(wrapper)
    await wrapper.get('form').trigger('submit'); await flushPromises()
    expect(call).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('该用户名已被使用')
    await wrapper.get('#username').setValue('new_name')
    await wrapper.get('form').trigger('submit'); await flushPromises()
    expect(call).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('无法确认注册结果')
  })
  it('shows a nickname containing markup as plain text', async () => {
    vi.spyOn(auth, 'registerAccount').mockResolvedValue({ userId: '1', username: 'alice', nickname: '<img src=x onerror=alert(1)>' })
    const wrapper = mount(RegisterView)
    await fill(wrapper)
    await wrapper.get('form').trigger('submit'); await flushPromises()
    expect(wrapper.find('img').exists()).toBe(false)
    expect(wrapper.text()).toContain('<img src=x onerror=alert(1)>')
  })
})
it('re-enables submission and distinguishes token failure from an uncertain result', async () => {
  vi.spyOn(auth, 'registerAccount').mockRejectedValueOnce(new SubmissionError('csrf', new Error('timeout')))
    .mockRejectedValueOnce(new SubmissionError('register', new Error('timeout')))
  const wrapper = mount(RegisterView)
  await fill(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.get('[role=alert]').text()).toContain('尚未提交注册')
  expect(wrapper.get('button').element.disabled).toBe(false)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.get('[role=alert]').text()).toContain('无法确认注册结果')
  expect(wrapper.get('button').element.disabled).toBe(false)
})
it('keeps the existing authenticated account when registering another account', async () => {
  const existing = { userId: '7', username: 'existing_user', nickname: '原用户' }
  const session = { state: { user: existing, status: 'authenticated' } }
  sessions.useSession.mockReturnValue(session)
  vi.spyOn(auth, 'registerAccount').mockResolvedValue({ userId: '8', username: 'new_user', nickname: '新用户' })
  const login = vi.spyOn(auth, 'loginAccount')
  const wrapper = mount(RegisterView); await fill(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  const result = wrapper.get('[data-registration-success]').text()
  expect(result).toContain('new_user'); expect(result).toContain('未自动登录')
  expect(result).toContain('当前仍登录为：原用户（existing_user）')
  expect(result).not.toContain('当前尚未登录'); expect(session.state.user).toBe(existing)
  expect(login).not.toHaveBeenCalled()
})
