import { it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import App from '../App.vue'
import { createSession } from '../composables/useSession.js'
import * as sessions from '../composables/useSession.js'
import * as auth from '../api/auth.js'
import * as notificationApi from '../api/activityInformation.js'
const alice = { userId: '1', username: 'alice', nickname: 'Alice' }
const options = { global: { stubs: { RouterLink: true, RouterView: true } } }
beforeEach(() => vi.spyOn(notificationApi, 'readNotifications').mockResolvedValue({ items: [], unreadCount: 0 }))
afterEach(() => vi.restoreAllMocks())
it('offers an enabled server confirmation action after an uncertain login', async () => {
  vi.spyOn(auth, 'currentUser').mockRejectedValueOnce(new auth.ApiError({ code: 'UNAUTHENTICATED', message: '请先登录' }, 'id', 401)).mockResolvedValueOnce(alice)
  vi.spyOn(auth, 'loginAccount').mockRejectedValue(new auth.SessionError('login', 'login', new Error('timeout')))
  const session = createSession(); vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  const wrapper = mount(App, options); await flushPromises()
  await session.login({}).catch(() => {}); await flushPromises()
  expect(wrapper.text()).toContain('当前登录状态尚未确认')
  expect(wrapper.text()).not.toContain('当前尚未登录')
  const confirm = wrapper.findAll('button').find(button => button.text() === '确认当前身份')
  expect(confirm.element.disabled).toBe(false); await confirm.trigger('click'); await flushPromises()
  expect(wrapper.get('[data-session-user]').text()).toContain('alice')
})
it('renders a pending logout until the server confirms it', async () => {
  let finish
  vi.spyOn(auth, 'currentUser').mockResolvedValue(alice)
  vi.spyOn(auth, 'logoutAccount').mockReturnValue(new Promise(resolve => { finish = resolve }))
  vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({})
  const session = createSession(); vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  const wrapper = mount(App, options); await flushPromises()
  await wrapper.findAll('button').find(button => button.text() === '退出登录').trigger('click')
  expect(wrapper.text()).toContain('正在退出，请等待服务器确认')
  expect(wrapper.text()).not.toContain('当前尚未登录'); expect(wrapper.text()).not.toContain('已退出登录。')
  finish({ authenticated: false }); await flushPromises()
  expect(wrapper.text()).toContain('已退出登录。'); expect(wrapper.text()).toContain('当前尚未登录')
})
