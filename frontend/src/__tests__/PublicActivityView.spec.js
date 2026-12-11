import { it, expect, vi, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import PublicActivityView from '../views/PublicActivityView.vue'
import * as api from '../api/activities.js'
import { ApiError } from '../api/auth.js'
afterEach(() => vi.restoreAllMocks())
const activity = title => ({ activityId: '9', title, description: '<script>window.bad=1</script>\n活动说明', location: '教室一', capacity: 20,
  confirmedCount: 2, availableSeats: 18, serverTime: '2026-12-05T00:00:00Z', hasStarted: false, hasEnded: null,
  organizer: { displayName: '<img src=x onerror=bad()>' }, enrollmentMode: 'FIRST_COME_FIRST_SERVED', exitPolicy: 'APPROVAL_REQUIRED',
  registrationPhase: 'OPEN', registrationOpensAt: '2026-12-05T00:00:00Z', registrationClosesAt: '2026-12-06T00:00:00Z',
  startsAt: '2026-12-06T00:00:00Z', endsAt: null, publishedAt: '2026-12-05T00:00:00Z' })
const mountView = () => mount(PublicActivityView, { props: { id: '9' }, global: { stubs: { ParticipationPanel: true, RouterLink: { template: '<a><slot /></a>' } } } })
it('renders public fields as text, Beijing time and independent participation conditions', async () => {
  vi.spyOn(api, 'readPublicActivity').mockResolvedValue(activity('公开活动'))
  const wrapper=mountView();await flushPromises()
  expect(wrapper.get('h1').text()).toBe('公开活动');expect(wrapper.text()).toContain('先到先得');expect(wrapper.text()).toContain('退出须发起者审核')
  expect(wrapper.text()).toContain('08:00');expect(wrapper.text()).toContain('未设置')
  expect(wrapper.find('script').exists()).toBe(false);expect(wrapper.find('img').exists()).toBe(false)
  expect(wrapper.text()).toContain('<script>window.bad=1</script>');expect(wrapper.find('button').exists()).toBe(false)
  expect(wrapper.text()).toContain('剩余名额');expect(wrapper.get('.capacity-value').text()).toContain('18');wrapper.unmount()
})
it('shows private or missing activity as unavailable without a fake detail', async () => {
  vi.spyOn(api, 'readPublicActivity').mockRejectedValue(new ApiError({ code: 'NOT_FOUND', message: '未找到' }, '', 404))
  const wrapper=mountView();await flushPromises();expect(wrapper.get('[role=alert]').text()).toContain('不存在或尚未发布')
  expect(wrapper.find('article').exists()).toBe(false);wrapper.unmount()
})
it('does not let an older detail response replace the newly selected activity', async () => {
  let finish
  vi.spyOn(api, 'readPublicActivity').mockReturnValueOnce(new Promise(resolve => { finish=resolve })).mockResolvedValueOnce(activity('新活动'))
  const wrapper=mountView();await wrapper.setProps({ id: '10' });await flushPromises();finish(activity('旧活动'));await flushPromises()
  expect(wrapper.get('h1').text()).toBe('新活动');wrapper.unmount()
})

it('prioritizes server started flags over full-approval hints regardless of the computer clock', async () => {
  vi.spyOn(Date, 'now').mockReturnValue(0)
  vi.spyOn(api, 'readPublicActivity').mockResolvedValue({ ...activity('已开始活动'), enrollmentMode: 'APPROVAL_REQUIRED', availableSeats: 0, confirmedCount: 20, hasStarted: true })
  const wrapper=mountView();await flushPromises();expect(wrapper.text()).toContain('活动已开始');expect(wrapper.text()).not.toContain('仍可提交待审核')
  wrapper.unmount()
})

it('shows the current announcement and its version time to anonymous visitors as plain text', async () => {
  vi.spyOn(api, 'readPublicActivity').mockResolvedValue({ ...activity('有公告的活动'), announcement: {
    body: '<em>地点变更</em>\n第二行', announcementVersion: '2', publishedAt: '2026-12-08T02:30:00Z',
  } })
  const wrapper = mountView()
  await flushPromises()
  const section = wrapper.get('[aria-labelledby="current-announcement"]')
  expect(section.text()).toContain('版本 2')
  expect(section.text()).toContain('10:30')
  expect(section.text()).toContain('<em>地点变更</em>\n第二行')
  expect(section.find('em').exists()).toBe(false)
  expect(wrapper.find('button').exists()).toBe(false)
  wrapper.unmount()
})

it('collapses the announcement editor and keeps a visible success message after saving', async () => {
  const initial = { ...activity('公告测试'), status: 'PUBLISHED', announcement: null }
  vi.spyOn(api, 'readPublicActivity').mockResolvedValueOnce(initial).mockResolvedValue({
    ...initial, announcement: { body: '更新后的公告', announcementVersion: '1', publishedAt: '2026-12-08T02:30:00Z' },
  })
  const wrapper = mount(PublicActivityView, { props: { id: '9' }, attachTo: document.body, global: { stubs: {
    RouterLink: true,
    ParticipationPanel: { template: '<section><slot name="management" /></section>' },
    ActivityInformationEditor: { template: '<button @click="$emit(\'announcement-saved\', true)">完成保存</button>' },
  } } })
  await flushPromises()
  await wrapper.get('button.management-entry').trigger('click')
  await wrapper.findAll('button').find(button => button.text() === '完成保存').trigger('click')
  await flushPromises()
  const notice = wrapper.get('.review-notice')
  expect(notice.text()).toContain('公告已保存')
  expect(document.activeElement).toBe(notice.element)
  expect(wrapper.get('button.management-entry').text()).toBe('更新公告')
  expect(wrapper.findAll('button').some(button => button.text() === '完成保存')).toBe(false)
  await wrapper.get('button.management-entry').trigger('click')
  expect(wrapper.find('.review-notice').exists()).toBe(false)
  wrapper.unmount()
})
