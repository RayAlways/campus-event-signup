import { afterEach, expect, it, vi } from 'vitest'
import { reactive } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import Notifications from '../views/NotificationsView.vue'
import { createNotifications, notificationsKey } from '../composables/useNotifications.js'
import * as api from '../api/activityInformation.js'
import * as auth from '../api/auth.js'

const item = { notificationId: '9223372036854775806', activityId: '23', changeId: '5', type: 'INFO_UPDATED',
  reason: '<b>通知内容</b>', createdAt: '2026-12-08T02:00:00Z', readAt: null, activityPath: '/activities/23' }
const createSession = () => ({ state: reactive({ status: 'authenticated', user: { userId: '2' }, pending: false }), restore: vi.fn() })
afterEach(() => vi.restoreAllMocks())

it('opens inbox without writes and updates the unread count only after explicitly marking read', async () => {
  const session = createSession(), store = createNotifications(session)
  vi.spyOn(api, 'readNotifications').mockResolvedValueOnce({ items: [item], unreadCount: 1 })
    .mockResolvedValueOnce({ items: [{ ...item, readAt: '2026-12-08T03:00:00Z' }], unreadCount: 0 })
  vi.spyOn(api, 'markNotificationRead').mockResolvedValue({})
  vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({ headerName: 'X-CSRF-TOKEN', token: 'test' })
  const wrapper = mount(Notifications, { global: { provide: { [notificationsKey]: store }, stubs: { RouterLink: true } } })
  await store.refresh()
  await flushPromises()
  expect(wrapper.text()).toContain('1 条未读')
  expect(wrapper.text()).toContain('<b>通知内容</b>')
  expect(wrapper.find('b').exists()).toBe(false)
  expect(api.markNotificationRead).not.toHaveBeenCalled()
  await wrapper.findAll('button').find(button => button.text() === '标记已读').trigger('click')
  await flushPromises()
  expect(api.markNotificationRead).toHaveBeenCalledWith(item.notificationId, { headerName: 'X-CSRF-TOKEN', token: 'test' })
  expect(wrapper.text()).toContain('0 条未读')
  expect(wrapper.text()).not.toContain('标记已读')
  wrapper.unmount()
})

it('ignores a previous recipient’s delayed inbox after an account change', async () => {
  const session = createSession(), store = createNotifications(session)
  let resolvePrevious
  vi.spyOn(api, 'readNotifications').mockReturnValueOnce(new Promise(resolve => { resolvePrevious = resolve }))
    .mockResolvedValueOnce({ items: [], unreadCount: 0 })
  const previous = store.refresh()
  session.state.user = { userId: '3' }
  store.reset()
  await store.refresh()
  resolvePrevious({ items: [item], unreadCount: 1 })
  await previous
  expect(store.inbox.value).toEqual({ items: [], unreadCount: 0 })
})

it('distinguishes publication and update of announcements in the existing inbox', async () => {
  const store = createNotifications(createSession())
  vi.spyOn(api, 'readNotifications').mockResolvedValue({
    items: [{ ...item, type: 'ANNOUNCEMENT_PUBLISHED' },
      { ...item, notificationId: '20', type: 'ANNOUNCEMENT_UPDATED', reason: '新地点' }],
    unreadCount: 2,
  })
  const wrapper = mount(Notifications, { global: { provide: { [notificationsKey]: store }, stubs: { RouterLink: true } } })
  await store.refresh()
  await flushPromises()
  expect(wrapper.findAll('h2').map(h => h.text())).toEqual(['活动公告已发布', '活动公告已更新'])
  expect(wrapper.text()).toContain('2 条未读')
  wrapper.unmount()
})
