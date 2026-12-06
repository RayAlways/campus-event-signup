import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import View from '../views/MyParticipationsView.vue'
import * as api from '../api/participationHistory.js'
import * as sessions from '../composables/useSession.js'
const activity = id => ({ activityId: id, title: '活动 ' + id, location: '校园', enrollmentMode: 'FIRST_COME_FIRST_SERVED', registrationPhase: 'OPEN', availableSeats: 1, startsAt: '2026-12-07T00:00:00Z' })
const attempt = (id, state) => ({ attemptId: id, state, submittedAt: '2026-12-06T00:00:00Z', applicationSeq: '10' })
const item = id => ({ activity: activity(id), myParticipation: { currentAttempt: null, latestAttempt: attempt('80', 'WITHDRAWN') }, latestSubmittedAt: '2026-12-06T00:00:00Z' })
const entry = (id, state, requests = []) => ({ attempt: attempt(id, state), isCurrent: false, participationReviewedAt: null, participationReviewReason: null, endedAt: null, exitRequests: requests })
let wrapper, session, read, history
beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '7' } }), restore: vi.fn() }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  read = vi.spyOn(api, 'readMyParticipations').mockResolvedValue({ items: [item('42')] })
  history = vi.spyOn(api, 'readParticipationHistory')
})
afterEach(() => { wrapper?.unmount(); vi.restoreAllMocks() })
async function mountView() { wrapper = mount(View, { global: { stubs: { RouterLink: { name: 'RouterLink', props: ['to'], template: '<a><slot /></a>' } } } }); await flushPromises() }
it('preserves server activity order and links to the actual activity for explicit reapplication', async () => {
  read.mockResolvedValue({ items: [item('9007199254740995'), item('2')] }); await mountView()
  expect(wrapper.findAll('[data-activity-id]').map(w => w.attributes('data-activity-id'))).toEqual(['9007199254740995', '2'])
  expect(wrapper.text()).toContain('当前无有效申请'); expect(wrapper.text()).toContain('查看活动并重新申请')
  expect(history).not.toHaveBeenCalled()
})
it('distinguishes a successful empty query from loading, failure and anonymous access', async () => {
  read.mockRejectedValueOnce(new Error('offline')); await mountView()
  expect(wrapper.text()).toContain('暂时无法读取'); expect(wrapper.find('.my-participations-empty').exists()).toBe(false)
  read.mockResolvedValueOnce({ items: [] }); await wrapper.get('.my-participations-refresh').trigger('click'); await flushPromises()
  expect(wrapper.text()).toContain('还没有报名记录')
})
it('does not read private endpoints while anonymous and supplies a login return route', async () => {
  session.state.user = null; session.state.status = 'anonymous'; await mountView()
  expect(read).not.toHaveBeenCalled(); expect(wrapper.text()).toContain('请先登录')
  expect(wrapper.findAllComponents({ name: 'RouterLink' }).some(w => w.props('to')?.query?.returnTo === '/my/participations')).toBe(true)
})
it('uses the explicit current pointer even when the first historical row is terminal', async () => {
  history.mockResolvedValue({ currentAttemptId: '99', items: [entry('100', 'WITHDRAWN'), entry('99', 'CONFIRMED')] })
  await mountView(); await wrapper.get('.history-toggle').trigger('click'); await flushPromises()
  expect(wrapper.get('.history-current-status').text()).toBe('报名成功')
  const rows = wrapper.findAll('.attempt-history-entry')
  expect(rows[0].text()).toContain('历史记录'); expect(rows[0].text()).not.toContain('当前有效记录'); expect(rows[1].text()).toContain('当前有效记录')
})
it('keeps exit reasons on their own attempt, distinguishes rejection kinds and renders pure text', async () => {
  history.mockResolvedValue({ currentAttemptId: '102', items: [
    entry('102', 'PENDING'),
    entry('101', 'EXITED', [{ exitRequestId: '88', state: 'APPROVED', reason: '<img src=x> PRIVATE', submittedAt: '2026-12-06T00:00:00Z', reviewedAt: '2026-12-06T01:00:00Z', resolvedAt: '2026-12-06T01:00:00Z' }]),
    { ...entry('100', 'REJECTED'), participationReviewReason: '参加拒绝原理由' },
  ] })
  await mountView(); await wrapper.get('.history-toggle').trigger('click'); await flushPromises()
  const rows = wrapper.findAll('.attempt-history-entry')
  expect(rows[0].text()).not.toContain('PRIVATE'); expect(rows[1].text()).toContain('退出获批，已退出活动'); expect(rows[1].text()).toContain('<img src=x> PRIVATE')
  expect(rows[2].text()).toContain('参加申请已拒绝'); expect(wrapper.find('img').exists()).toBe(false)
})
it('keeps a failed history query separate and permits a fresh retry', async () => {
  history.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ currentAttemptId: null, items: [] })
  await mountView(); await wrapper.get('.history-toggle').trigger('click'); await flushPromises()
  expect(wrapper.text()).toContain('历史记录读取失败'); expect(wrapper.text()).not.toContain('本活动暂无本人报名历史')
  await wrapper.get('.history-retry').trigger('click'); await flushPromises(); expect(wrapper.text()).toContain('本活动暂无本人报名历史')
})
it('clears private history on account switch and ignores a late response', async () => {
  let finish; history.mockReturnValue(new Promise(r => { finish = r }))
  await mountView(); await wrapper.get('.history-toggle').trigger('click'); await flushPromises()
  read.mockResolvedValue({ items: [] }); session.state.user = { userId: '8' }; await flushPromises()
  finish({ currentAttemptId: null, items: [entry('100', 'EXITED', [{ state: 'REJECTED', reason: 'OLD-PRIVATE' }])] }); await flushPromises()
  expect(wrapper.text()).not.toContain('OLD-PRIVATE'); expect(wrapper.text()).toContain('还没有报名记录')
})
