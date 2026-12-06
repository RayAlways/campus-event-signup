import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import { ApiError } from '../api/auth.js'
import Panel from '../components/ParticipationPanel.vue'
import * as api from '../api/enrollments.js'
import * as sessions from '../composables/useSession.js'
const old = '9007199254740993', next = '9007199254740995'
const ended = (state = 'EXITED', id = old) => ({ currentAttempt: null, latestAttempt: { attemptId: id, state, version: '2' }, currentExitRequest: null, latestExitRequest: null, exitPolicy: 'FREE', processingClosed: false, hasParticipation: false })
const current = () => ({ ...ended(), currentAttempt: { attemptId: next, state: 'CONFIRMED', version: '1' }, latestAttempt: { attemptId: next, state: 'CONFIRMED', version: '1' }, hasParticipation: true })
const activity = { activityId: '42', enrollmentMode: 'FIRST_COME_FIRST_SERVED', registrationPhase: 'OPEN', availableSeats: 1, hasStarted: false }
let wrapper, session, server, post, read
beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '7' } }), restore: vi.fn() }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  server = ended(); read = vi.spyOn(api, 'myParticipation').mockImplementation(async () => server); post = vi.spyOn(api, 'enroll')
})
afterEach(() => { wrapper?.unmount(); vi.restoreAllMocks() })
async function panel(change = {}) { wrapper = mount(Panel, { props: { activity: { ...activity, ...change } }, global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } } }); await flushPromises() }
async function click() { await wrapper.get('.enrollment-button').trigger('click'); await flushPromises() }
it.each(['REJECTED', 'WITHDRAWN', 'EXITED'])('reapplies after %s with a frozen exact previous id and fresh current query', async state => {
  server = ended(state); await panel(); expect(wrapper.get('.enrollment-button').text()).toBe('重新报名')
  post.mockImplementation(async () => { server = current(); return {} }); await click()
  const cmd = post.mock.calls[0][0]; expect(Object.isFrozen(cmd)).toBe(true)
  expect(JSON.parse(cmd.body)).toEqual({ expectedEnrollmentMode: 'FIRST_COME_FIRST_SERVED', expectedPreviousAttemptId: old })
  expect(read).toHaveBeenCalledTimes(3); expect(wrapper.text()).toContain('报名成功')
})
it('allows an approval reapplication at full capacity while marking it pending', async () => {
  await panel({ enrollmentMode: 'APPROVAL_REQUIRED', availableSeats: 0 })
  post.mockImplementation(async () => { server = { ...current(), currentAttempt: { attemptId: next, state: 'PENDING' }, hasParticipation: false }; return {} })
  await click(); expect(JSON.parse(post.mock.calls[0][0].body).expectedEnrollmentMode).toBe('APPROVAL_REQUIRED')
  expect(wrapper.text()).toContain('待审核，尚未报名成功')
})
it('keeps original key/body despite old terminal history, failed pre-query and token retry failure', async () => {
  await panel(); post.mockRejectedValueOnce(new api.EnrollmentError(true, new Error('lost'))).mockRejectedValueOnce(new api.EnrollmentError(false, new Error('csrf'))).mockImplementationOnce(async () => { server = current(); return {} })
  await click(); const original = post.mock.calls[0][0]; expect(wrapper.get('.enrollment-button').text()).toBe('重试原报名')
  read.mockRejectedValueOnce(new Error('query failed')); await click(); expect(post).toHaveBeenCalledTimes(1)
  await click(); expect(post.mock.calls[1][0]).toEqual(original); await click(); expect(post.mock.calls[2][0]).toEqual(original)
})
it('does not retarget the first click onto a newer terminal round discovered by pre-query', async () => {
  await panel(); server = ended('WITHDRAWN', next); await click(); expect(post).not.toHaveBeenCalled()
  post.mockImplementation(async () => { server = current(); return {} }); await click(); expect(JSON.parse(post.mock.calls[0][0].body).expectedPreviousAttemptId).toBe(next)
})
it('reconciles a committed reapplication rather than replaying onto a later current attempt', async () => {
  await panel(); post.mockImplementation(async () => { server = current(); throw new api.EnrollmentError(true, new Error('lost')) })
  await click(); expect(post).toHaveBeenCalledTimes(1); expect(wrapper.find('.enrollment-button').exists()).toBe(false); expect(wrapper.text()).not.toContain('结果尚未确认')
})
it('does not offer reapplication to a confirmed participant whose exit request was rejected', async () => {
  server = { ...current(), latestExitRequest: { exitRequestId: '88', state: 'REJECTED', reason: 'x' }, exitPolicy: 'APPROVAL_REQUIRED' }
  await panel(); expect(wrapper.find('.enrollment-button').exists()).toBe(false); expect(post).not.toHaveBeenCalled()
})

it('retains an already unknown original key after a CSRF-invalid response', async () => {
  await panel()
  post.mockRejectedValueOnce(new api.EnrollmentError(true, new Error('lost')))
    .mockRejectedValueOnce(new ApiError({ code: 'CSRF_INVALID', message: '令牌失效' }, '', 403))
    .mockImplementationOnce(async () => { server = current(); return {} })
  await click(); const original = post.mock.calls[0][0]
  await click(); expect(post.mock.calls[1][0]).toEqual(original)
  expect(wrapper.get('.enrollment-button').text()).toBe('重试原报名'); expect(wrapper.text()).toContain('结果尚未确认')
  await click(); expect(post.mock.calls[2][0]).toEqual(original); expect(wrapper.text()).toContain('报名成功')
})
