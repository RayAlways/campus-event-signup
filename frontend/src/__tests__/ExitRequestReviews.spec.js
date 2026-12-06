import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import ExitRequestManagement from '../components/ExitRequestManagement.vue'
import ExitRequestPanel from '../components/ExitRequestPanel.vue'
import * as api from '../api/exitRequests.js'
import * as sessions from '../composables/useSession.js'
import { ApiError } from '../api/auth.js'
const item = () => ({ exitRequestId: '9007199254740995', attemptId: '9007199254740993', version: '1', attemptVersion: '2', state: 'PENDING', reason: '<script>private</script>', nickname: '同学', username: 'student', submittedAt: '2026-12-06T00:00:00Z', reviewedAt: null, isCurrent: true, hasParticipation: true })
const pending = () => ({ activityId: '42', processingClosed: false, items: [item()] })
const terminal = action => ({ ...pending(), items: [{ ...item(), state: action === 'approve' ? 'APPROVED' : 'REJECTED', version: '2', attemptVersion: '3', isCurrent: false, hasParticipation: action !== 'approve', reviewedAt: '2026-12-06T01:00:00Z' }] })
let wrapper, session, read, post, server
beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '7' } }), restore: vi.fn() }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  server = pending(); read = vi.spyOn(api, 'readExitRequests').mockImplementation(async () => server); post = vi.spyOn(api, 'reviewExitRequest')
})
afterEach(() => { wrapper?.unmount(); wrapper = null; vi.restoreAllMocks() })
async function manager() { wrapper = mount(ExitRequestManagement, { props: { activityId: '42' } }); await flushPromises() }
async function choose(action = 'approve') { await wrapper.get('.exit-review-' + action).trigger('click'); await flushPromises() }
async function submit() { await wrapper.get('.exit-review-submit').trigger('click'); await flushPromises() }
it.each(['approve', 'reject'])('confirms %s with the request version only and refreshes actual terminal status', async action => {
  await manager(); await choose(action)
  expect(wrapper.find('textarea').exists()).toBe(false)
  expect(post).not.toHaveBeenCalled()
  post.mockImplementation(async () => { server = terminal(action); return {} })
  await submit()
  const cmd = post.mock.calls[0][0]
  expect(Object.isFrozen(cmd)).toBe(true); expect(cmd.exitRequestId).toBe(item().exitRequestId)
  expect(cmd.action).toBe(action); expect(JSON.parse(cmd.body)).toEqual({ expectedVersion: '1' })
  expect(read).toHaveBeenCalledTimes(3); expect(wrapper.emitted('changed')).toHaveLength(1)
  expect(wrapper.text()).toContain(action === 'approve' ? '退出已通过，已退出活动' : '退出申请已拒绝，继续参加活动')
  expect(wrapper.text()).toContain('审核于'); expect(wrapper.find('script').exists()).toBe(false)
})
it('keeps original key and body across unknown outcome, failed pre-query and later CSRF failure', async () => {
  await manager(); await choose()
  post.mockRejectedValueOnce(new api.ExitRequestError(true, new Error('lost'))).mockRejectedValueOnce(new api.ExitRequestError(false, new Error('csrf'))).mockImplementationOnce(async () => { server = terminal('approve'); return {} })
  await submit(); const original = post.mock.calls[0][0]
  expect(wrapper.text()).toContain('结果尚未确认')
  read.mockRejectedValueOnce(new Error('read failed')); await submit(); expect(post).toHaveBeenCalledTimes(1)
  await submit(); expect(post.mock.calls[1][0]).toEqual(original); expect(wrapper.text()).toContain('结果尚未确认')
  await submit(); expect(post.mock.calls[2][0]).toEqual(original)
})
it('queries a committed lost response and clears obsolete retry intent', async () => {
  await manager(); await choose('reject')
  post.mockImplementation(async () => { server = terminal('reject'); throw new api.ExitRequestError(true, new Error('lost')) })
  await submit(); expect(wrapper.text()).toContain('退出申请已拒绝，继续参加活动')
  expect(wrapper.find('.exit-review-submit').exists()).toBe(false); expect(wrapper.text()).not.toContain('结果尚未确认')
})
it.each(['newRequest', 'version', 'withdrawn'])('does not retarget an obsolete selection after fresh %s', async kind => {
  await manager(); await choose()
  server = { ...pending(), items: [{ ...item(), ...(kind === 'newRequest' ? { exitRequestId: '9007199254740997' } : kind === 'version' ? { version: '2' } : { state: 'WITHDRAWN', isCurrent: false }) }] }
  await submit(); expect(post).not.toHaveBeenCalled(); expect(wrapper.find('.exit-review-submit').exists()).toBe(false)
})
it('blocks new execution if the authoritative read says started while retaining history', async () => {
  await manager(); await choose(); server = { ...pending(), processingClosed: true }; await submit()
  expect(post).not.toHaveBeenCalled(); expect(wrapper.text()).toContain('活动已开始'); expect(wrapper.text()).toContain('<script>private</script>')
  expect(wrapper.find('.exit-review-approve').exists()).toBe(false)
})
it('preserves an unknown original command for replay even when time advances', async () => {
  await manager(); await choose(); post.mockRejectedValueOnce(new api.ExitRequestError(true, new Error('lost')))
  await submit(); const original = post.mock.calls[0][0]; server = { ...pending(), processingClosed: true }
  post.mockRejectedValueOnce(new ApiError({ code: 'EXIT_REVIEW_CLOSED', message: '已截止' }, '', 409))
  await submit(); expect(post.mock.calls[1][0]).toEqual(original); expect(wrapper.find('.exit-review-submit').exists()).toBe(false)
})
it('does not fabricate success after a failed result query', async () => {
  await manager(); await choose(); read.mockResolvedValueOnce(pending()).mockRejectedValueOnce(new Error('unavailable'))
  post.mockResolvedValue({ exitRequest: { ...item(), state: 'APPROVED' } })
  await submit(); expect(wrapper.find('.exit-requests-table').exists()).toBe(false); expect(wrapper.text()).not.toContain('退出已通过')
})
it('clears private selection and ignores late mutation after switching account', async () => {
  await manager(); await choose(); let finish; post.mockReturnValue(new Promise(r => { finish = r }))
  await wrapper.get('.exit-review-submit').trigger('click'); await flushPromises()
  read.mockRejectedValue(new ApiError({ message: 'forbidden' }, '', 403)); session.state.user = { userId: '8' }; await flushPromises()
  finish({}); await flushPromises()
  expect(wrapper.find('.exit-review-submit').exists()).toBe(false); expect(wrapper.text()).not.toContain('private')
  expect(wrapper.emitted('changed')).toBeUndefined()
})
it.each(['APPROVED', 'REJECTED'])('participant displays %s without confusing rejection of participation', async state => {
  const rejected = state === 'REJECTED', request = { ...item(), state, reviewedAt: '2026-12-06T01:00:00Z' }
  wrapper = mount(ExitRequestPanel, { props: { activityId: '42', ready: true, reload: vi.fn(), participation: {
    hasParticipation: rejected, currentAttempt: rejected ? { attemptId: item().attemptId, state: 'CONFIRMED', version: '3' } : null,
    currentExitRequest: null, latestExitRequest: request, processingClosed: false, exitPolicy: 'APPROVAL_REQUIRED',
  } } }); await flushPromises()
  expect(wrapper.text()).toContain(rejected ? '退出申请已拒绝，报名仍然有效' : '退出申请已通过，已退出活动')
  expect(wrapper.text()).not.toContain('参加申请未通过'); expect(wrapper.find('.exit-request-submit').exists()).toBe(rejected)
})

it('keeps the exit review command mounted across unknown outcome and failed queries', async () => {
  const management = await import('../api/participationManagement.js')
  const View = (await import('../views/ParticipationManagementView.vue')).default
  vi.spyOn(management, 'readParticipationManagement').mockResolvedValue({
    activity: { activityId: '42', title: '活动', enrollmentMode: 'FIRST_COME_FIRST_SERVED', hasStarted: false },
    summary: { capacity: 1, confirmedCount: 1, availableSeats: 0, pendingCount: 0 }, applications: [], roster: [],
  })
  wrapper = mount(View, { props: { id: '42' }, global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } } })
  await flushPromises(); await wrapper.findAll('.management-tabs button')[2].trigger('click'); await flushPromises(); await choose()
  post.mockRejectedValueOnce(new api.ExitRequestError(true, new Error('lost')))
  await submit(); const original = post.mock.calls[0][0]
  read.mockRejectedValueOnce(new Error('query failed')); await submit()
  expect(post).toHaveBeenCalledTimes(1)
  expect(wrapper.get('.management-refresh').element.disabled).toBe(true)
  for (const tab of wrapper.findAll('.management-tabs button')) { expect(tab.element.disabled).toBe(true); await tab.trigger('click') }
  await wrapper.get('.management-refresh').trigger('click')
  expect(wrapper.find('.exit-review-submit').exists()).toBe(true)
  post.mockImplementation(async () => { server = terminal('approve'); return {} })
  await submit(); expect(post.mock.calls[1][0]).toEqual(original)
  expect(wrapper.get('.management-refresh').element.disabled).toBe(false)
})
