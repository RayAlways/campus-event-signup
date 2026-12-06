import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive, nextTick } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import ParticipationPanel from '../components/ParticipationPanel.vue'
import * as api from '../api/enrollments.js'
import * as exits from '../api/participationExits.js'
import * as sessions from '../composables/useSession.js'
import { ApiError } from '../api/auth.js'

const activity = { activityId: '42', enrollmentMode: 'FIRST_COME_FIRST_SERVED', registrationPhase: 'CLOSED', availableSeats: 0, hasStarted: false }
const attempt = { attemptId: '9007199254740993', version: '1', state: 'CONFIRMED' }
const confirmed = () => ({ hasParticipation: true, canExit: true, processingClosed: false, exitPolicy: 'FREE', currentAttempt: { ...attempt }, latestAttempt: { ...attempt } })
const exited = () => ({ ...confirmed(), hasParticipation: false, canExit: false, currentAttempt: null, latestAttempt: { ...attempt, state: 'EXITED', version: '2', exitedAt: '2026-12-06T04:00:00Z' } })
let session
const panel = () => mount(ParticipationPanel, { props: { activity }, global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } } })
const choose = async w => { await flushPromises(); await w.get('.exit-button').trigger('click') }
const submit = async w => { await w.get('.exit-submit').trigger('click'); await flushPromises() }
beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '7' } }), restore: vi.fn() }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  vi.spyOn(api, 'myParticipation').mockResolvedValue(confirmed())
})
afterEach(() => vi.restoreAllMocks())

it.each(['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED'])('exits %s after cutoff using the exact original record and fresh server reads', async mode => {
  let resolve
  const call = vi.spyOn(exits, 'exitParticipation').mockReturnValue(new Promise(r => { resolve = r }))
  api.myParticipation.mockResolvedValueOnce(confirmed()).mockResolvedValueOnce(confirmed()).mockResolvedValueOnce(exited())
  const w = panel(); await w.setProps({ activity: { ...activity, enrollmentMode: mode } }); await choose(w)
  await w.get('.exit-submit').trigger('click'); await flushPromises(); await w.get('.exit-submit').trigger('click')
  expect(call).toHaveBeenCalledTimes(1); expect(call.mock.calls[0][0].attemptId).toBe(attempt.attemptId)
  expect(call.mock.calls[0][0].body).toBe('{"expectedVersion":"1"}')
  resolve({ hasParticipation: false }); await flushPromises(); expect(w.text()).toContain('已退出活动'); expect(w.text()).toContain('退出于')
  expect(w.find('.enrollment-button').exists()).toBe(false); expect(w.emitted('refresh')).toHaveLength(1); w.unmount()
})
it.each([{ canExit: false, exitPolicy: 'APPROVAL_REQUIRED' }, { canExit: false, processingClosed: true }, { canExit: false, hasParticipation: false, currentAttempt: { ...attempt, state: 'PENDING' } }])('offers no direct exit for restricted server state %o', async change => {
  api.myParticipation.mockResolvedValue({ ...confirmed(), ...change }); const call = vi.spyOn(exits, 'exitParticipation')
  const w = panel(); await flushPromises(); expect(w.find('.exit-button').exists()).toBe(false); expect(call).not.toHaveBeenCalled(); w.unmount()
})
it('resolves a lost committed response by querying the server', async () => {
  vi.spyOn(exits, 'exitParticipation').mockRejectedValue(new exits.ExitError(true, new Error('lost')))
  api.myParticipation.mockResolvedValueOnce(confirmed()).mockResolvedValueOnce(confirmed()).mockResolvedValueOnce(exited())
  const w = panel(); await choose(w); await submit(w); expect(w.text()).toContain('已退出活动'); expect(w.text()).not.toContain('结果尚未确认'); expect(w.find('.exit-submit').exists()).toBe(false); w.unmount()
})
it('preserves a frozen command through unknown result, failed query and token failure, then retries the same key', async () => {
  const call = vi.spyOn(exits, 'exitParticipation').mockRejectedValueOnce(new exits.ExitError(true, new Error('lost'))).mockRejectedValueOnce(new exits.ExitError(false, new Error('csrf'))).mockResolvedValueOnce({})
  const w = panel(); await choose(w); await submit(w); const original = { ...call.mock.calls[0][0] }
  api.myParticipation.mockRejectedValueOnce(new Error('offline')); await submit(w)
  expect(call).toHaveBeenCalledTimes(1); expect(w.text()).toContain('暂时无法确认本人状态'); expect(w.text()).not.toContain('报名成功')
  await submit(w); expect(call.mock.calls[1][0]).toEqual(original)
  api.myParticipation.mockResolvedValueOnce(confirmed()).mockResolvedValueOnce(exited()); await submit(w)
  expect(call.mock.calls[2][0]).toEqual(original); expect(w.text()).toContain('已退出活动'); w.unmount()
})
it('never presents a receipt as current result when the subsequent read fails', async () => {
  vi.spyOn(exits, 'exitParticipation').mockResolvedValue({ attempt: { state: 'EXITED' } })
  api.myParticipation.mockResolvedValueOnce(confirmed()).mockResolvedValueOnce(confirmed()).mockRejectedValueOnce(new Error('offline'))
  const w = panel(); await choose(w); await submit(w); expect(w.text()).not.toContain('已退出活动'); expect(w.text()).not.toContain('报名成功'); expect(w.text()).toContain('暂时无法确认本人状态'); w.unmount()
})
it('reconciles a conflict and never retargets an old page onto a later round', async () => {
  const call = vi.spyOn(exits, 'exitParticipation').mockRejectedValue(new ApiError({ code: 'STATE_CONFLICT', message: '刷新' }, '', 409))
  const w = panel(); await choose(w)
  api.myParticipation.mockResolvedValue({ ...confirmed(), currentAttempt: { ...attempt, attemptId: '9007199254740994' } })
  await submit(w); expect(call).not.toHaveBeenCalled(); expect(w.find('.exit-submit').exists()).toBe(false); w.unmount()
})
it('ignores late responses after account changes and reloads server results on a new login', async () => {
  let finish; vi.spyOn(exits, 'exitParticipation').mockReturnValue(new Promise(r => { finish = r }))
  const w = panel(); await choose(w); await w.get('.exit-submit').trigger('click'); await flushPromises()
  session.state.user = { userId: '8' }; api.myParticipation.mockResolvedValue({ ...exited(), latestAttempt: null }); await nextTick(); finish({}); await flushPromises()
  expect(w.text()).not.toContain('已退出活动'); expect(w.emitted('refresh')).toBeUndefined()
  api.myParticipation.mockResolvedValue(exited()); session.state.user = { userId: '7' }; await flushPromises(); expect(w.text()).toContain('已退出活动'); w.unmount()
})
