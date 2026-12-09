import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import ParticipationPanel from '../components/ParticipationPanel.vue'
import * as enrollment from '../api/enrollments.js'
import * as api from '../api/participationWithdrawals.js'
import * as sessions from '../composables/useSession.js'
import { ApiError } from '../api/auth.js'

const activity = { activityId: '42', status: 'PUBLISHED', enrollmentMode: 'APPROVAL_REQUIRED', registrationPhase: 'CLOSED', availableSeats: 0, hasStarted: false }
const attempt = { attemptId: '9007199254740993', version: '1', state: 'PENDING', submittedAt: '2026-12-06T00:00:00Z', applicationSeq: '5', isCurrent: true }
const pending = () => ({ currentAttempt: { ...attempt }, latestAttempt: { ...attempt }, hasParticipation: false, processingClosed: false, exitPolicy: 'APPROVAL_REQUIRED' })
const withdrawn = () => ({ ...pending(), currentAttempt: null, latestAttempt: { ...attempt, state: 'WITHDRAWN', version: '2', isCurrent: false, withdrawnAt: '2026-12-06T01:00:00Z' } })
const confirmed = () => ({ ...pending(), hasParticipation: true, currentAttempt: { ...attempt, state: 'CONFIRMED', version: '2' } })
let session, post
const panel = () => mount(ParticipationPanel, { props: { activity }, global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } } })
beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '7' } }), restore: vi.fn() }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  vi.spyOn(enrollment, 'myParticipation').mockResolvedValue(pending())
  post = vi.spyOn(api, 'withdrawParticipation')
})
afterEach(() => vi.restoreAllMocks())

it('shows the current waitlist entry and allows withdrawal after registration closes', async () => {
  const candidate = { ...attempt, state: 'WAITLISTED', version: '2' }
  enrollment.myParticipation.mockResolvedValueOnce({ ...pending(), currentAttempt: candidate, latestAttempt: candidate })
    .mockResolvedValueOnce(withdrawn())
  post.mockResolvedValue({})
  const wrapper = panel()
  await flushPromises()
  expect(wrapper.text()).toContain('候补中，尚未报名成功')
  expect(wrapper.find('.exit-button').exists()).toBe(false)
  await wrapper.get('.withdrawal-button').trigger('click')
  await flushPromises()
  expect(JSON.parse(post.mock.calls[0][0].body)).toEqual({ expectedVersion: '2' })
  expect(post.mock.calls[0][0].attemptId).toBe(candidate.attemptId)
  expect(wrapper.get('.enrollment-withdrawn').text()).toContain('参加申请已撤回')
  wrapper.unmount()
})

it.each(['FREE', 'APPROVAL_REQUIRED'])('withdraws after registration closes with exit policy %s and prevents double submission', async policy => {
  enrollment.myParticipation.mockResolvedValueOnce({ ...pending(), exitPolicy: policy }).mockResolvedValueOnce(withdrawn())
  let finish; post.mockReturnValue(new Promise(resolve => { finish = resolve }))
  const wrapper = panel(); await flushPromises()
  await wrapper.get('.withdrawal-button').trigger('click'); await wrapper.get('.withdrawal-button').trigger('click')
  expect(post).toHaveBeenCalledTimes(1); expect(JSON.parse(post.mock.calls[0][0].body)).toEqual({ expectedVersion: '1' })
  expect(post.mock.calls[0][0].attemptId).toBe(attempt.attemptId)
  finish({ attempt: withdrawn().latestAttempt }); await flushPromises()
  expect(wrapper.get('.enrollment-withdrawn').text()).toContain('参加申请已撤回')
  expect(wrapper.find('.withdrawal-button').exists()).toBe(false); expect(wrapper.find('.enrollment-button').exists()).toBe(false)
  expect(wrapper.emitted('refresh')).toHaveLength(1); wrapper.unmount()
})
it('shows query failure after a successful command without inventing a local withdrawn result', async () => {
  post.mockResolvedValue({ attempt: withdrawn().latestAttempt })
  enrollment.myParticipation.mockResolvedValueOnce(pending()).mockRejectedValueOnce(new Error('offline'))
  const wrapper = panel(); await flushPromises(); await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  expect(wrapper.find('.enrollment-withdrawn').exists()).toBe(false); expect(wrapper.text()).toContain('暂时无法确认本人状态'); wrapper.unmount()
})
it('reconciles a lost committed response through the server query without another POST', async () => {
  post.mockRejectedValue(new api.WithdrawalError(true, new Error('lost')))
  enrollment.myParticipation.mockResolvedValueOnce(pending()).mockResolvedValueOnce(withdrawn())
  const wrapper = panel(); await flushPromises(); await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  expect(wrapper.find('.enrollment-withdrawn').exists()).toBe(true); expect(wrapper.text()).not.toContain('撤回结果尚未确认')
  expect(wrapper.text()).not.toContain('撤回结果暂未确认')
  expect(wrapper.find('.withdrawal-button').exists()).toBe(false); expect(post).toHaveBeenCalledTimes(1); wrapper.unmount()
})
it('keeps the original key and version across public refresh, start and a later CSRF failure', async () => {
  post.mockRejectedValueOnce(new api.WithdrawalError(true, new Error('lost'))).mockRejectedValueOnce(new api.WithdrawalError(false, new Error('csrf'))).mockResolvedValueOnce({})
  const wrapper = panel(); await flushPromises(); await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  const original = { ...post.mock.calls[0][0] }
  await wrapper.setProps({ activity: { ...activity, hasStarted: true }, availabilityFresh: false })
  await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  expect(post.mock.calls[1][0]).toEqual(original); expect(wrapper.text()).toContain('重试原撤回')
  enrollment.myParticipation.mockResolvedValueOnce(pending()).mockResolvedValueOnce(withdrawn())
  await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  expect(post.mock.calls[2][0]).toEqual(original); expect(wrapper.find('.enrollment-withdrawn').exists()).toBe(true); wrapper.unmount()
})
it('does not retry POST while the required personal query is unavailable', async () => {
  post.mockRejectedValue(new api.WithdrawalError(true, new Error('lost')))
  const wrapper = panel(); await flushPromises(); await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  enrollment.myParticipation.mockRejectedValue(new Error('offline'))
  await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  expect(post).toHaveBeenCalledTimes(1); expect(wrapper.text()).toContain('暂时无法确认本人状态'); wrapper.unmount()
})
it.each(['CONFIRMED', 'REJECTED', 'NEW_POINTER'])('reconciles conflict to actual %s without converting it into withdrawal', async state => {
  const actual = state === 'CONFIRMED' ? confirmed() : state === 'REJECTED' ? { ...pending(), currentAttempt: null, latestAttempt: { ...attempt, state: 'REJECTED' } } : { ...pending(), currentAttempt: { ...attempt, attemptId: '9007199254740995' } }
  post.mockRejectedValue(new ApiError({ code: 'STATE_CONFLICT', message: '申请状态已变化' }, 'test-request', 409))
  enrollment.myParticipation.mockResolvedValueOnce(pending()).mockResolvedValueOnce(actual)
  const wrapper = panel(); await flushPromises(); await wrapper.get('.withdrawal-button').trigger('click'); await flushPromises()
  expect(wrapper.find('.enrollment-withdrawn').exists()).toBe(false)
  if (state !== 'NEW_POINTER') expect(wrapper.find('.withdrawal-button').exists()).toBe(false)
  expect(wrapper.find('.enrollment-success').exists()).toBe(state === 'CONFIRMED'); expect(post).toHaveBeenCalledTimes(1); wrapper.unmount()
})
it.each([confirmed(), withdrawn(), { ...pending(), processingClosed: true }])('does not offer fresh withdrawal for an ineligible server result', async result => {
  enrollment.myParticipation.mockResolvedValue(result)
  const wrapper = panel(); await flushPromises(); expect(wrapper.find('.withdrawal-button').exists()).toBe(false); wrapper.unmount()
})
it.each(['identity', 'activity'])('discards an old withdrawal response after %s changes', async change => {
  let finish; post.mockReturnValue(new Promise(resolve => { finish = resolve }))
  const wrapper = panel(); await flushPromises(); await wrapper.get('.withdrawal-button').trigger('click')
  enrollment.myParticipation.mockResolvedValue(confirmed())
  if (change === 'identity') session.state.user = { userId: '8' }
  else await wrapper.setProps({ activity: { ...activity, activityId: '43' } })
  await flushPromises(); finish({ attempt: withdrawn().latestAttempt }); await flushPromises()
  expect(wrapper.find('.enrollment-success').exists()).toBe(true); expect(wrapper.find('.enrollment-withdrawn').exists()).toBe(false)
  expect(wrapper.emitted('refresh')).toBeUndefined(); wrapper.unmount()
})

it('switches from pending withdrawal to confirmed free exit after a real-result refresh', async () => {
  const wrapper = panel(); await flushPromises()
  expect(wrapper.find('.withdrawal-button').exists()).toBe(true)
  expect(wrapper.find('.exit-button').exists()).toBe(false)
  enrollment.myParticipation.mockResolvedValue({
    ...confirmed(), canExit: true, exitPolicy: 'FREE',
    latestAttempt: { ...attempt, state: 'CONFIRMED', version: '2' },
  })
  await wrapper.get('.own-state-refresh').trigger('click'); await flushPromises()
  expect(wrapper.find('.withdrawal-button').exists()).toBe(false)
  await wrapper.get('.exit-button').trigger('click')
  expect(wrapper.find('.exit-submit').exists()).toBe(true)
  expect(post).not.toHaveBeenCalled(); wrapper.unmount()
})
