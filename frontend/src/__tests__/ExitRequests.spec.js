import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import ExitRequestPanel from '../components/ExitRequestPanel.vue'
import ExitRequestManagement from '../components/ExitRequestManagement.vue'
import * as api from '../api/exitRequests.js'
import * as sessions from '../composables/useSession.js'
import { ApiError } from '../api/auth.js'

const attempt = { attemptId: '9007199254740993', version: '1', state: 'CONFIRMED' }
const before = () => ({ hasParticipation: true, currentAttempt: { ...attempt }, currentExitRequest: null, latestExitRequest: null, exitPolicy: 'APPROVAL_REQUIRED', processingClosed: false })
const request = () => ({ exitRequestId: '9007199254740995', attemptId: attempt.attemptId, version: '1', state: 'PENDING', reason: '<script>private reason</script>', submittedAt: '2026-12-06T00:00:00Z', resolvedAt: null })
const pending = () => ({ ...before(), currentAttempt: { ...attempt, version: '2', pendingExitRequestId: request().exitRequestId }, currentExitRequest: request(), latestExitRequest: request() })
const withdrawn = () => ({ ...before(), currentAttempt: { ...attempt, version: '3' }, latestExitRequest: { ...request(), state: 'WITHDRAWN', version: '2', resolvedAt: '2026-12-06T01:00:00Z' } })
let session, server, reload, wrapper, post
async function snapshot(value) {
  await wrapper.setProps({ ready: false, participation: null })
  if (value) await wrapper.setProps({ ready: true, participation: value })
  return value
}
function panel(value = before()) {
  server = value
  reload = vi.fn(() => snapshot(server))
  wrapper = mount(ExitRequestPanel, { props: { activityId: '42', participation: value, ready: true, reload } })
  return wrapper
}
const submit = async () => { await wrapper.get('form').trigger('submit'); await flushPromises() }
beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '7' } }), restore: vi.fn() }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  post = vi.spyOn(api, 'changeExitRequest')
})
afterEach(() => { wrapper?.unmount(); wrapper = null; vi.restoreAllMocks() })

it('submits a frozen participant version and displays pending while participation stays confirmed', async () => {
  panel(); post.mockImplementation(async () => { server = pending(); return { exitRequest: request() } })
  await wrapper.get('textarea').setValue('说明原因'); await submit()
  expect(post).toHaveBeenCalledTimes(1)
  expect(JSON.parse(post.mock.calls[0][0].body)).toEqual({ expectedVersion: '1', reason: '说明原因' })
  expect(post.mock.calls[0][0].attemptId).toBe(attempt.attemptId)
  expect(wrapper.text()).toContain('报名成功，退出待审核'); expect(wrapper.text()).toContain('仍在活动名单中并占用名额')
  expect(wrapper.find('script').exists()).toBe(false); expect(wrapper.text()).toContain('<script>private reason</script>')
  expect(wrapper.find('.exit-request-submit').exists()).toBe(false)
})
it('accepts 500 Unicode code points in the reason without a UTF-16 maxlength restriction', async () => {
  panel(); post.mockImplementation(async () => { server = pending(); return {} })
  await wrapper.get('textarea').setValue('😀'.repeat(500)); expect(wrapper.get('textarea').attributes('maxlength')).toBeUndefined()
  await submit(); expect([...JSON.parse(post.mock.calls[0][0].body).reason]).toHaveLength(500)
})
it('withdraws the exit request version and shows continued participation plus a separate history', async () => {
  panel(pending()); post.mockImplementation(async () => { server = withdrawn(); return {} })
  await wrapper.get('.exit-request-withdraw').trigger('click'); await flushPromises()
  expect(JSON.parse(post.mock.calls[0][0].body)).toEqual({ expectedVersion: '1' })
  expect(post.mock.calls[0][0].exitRequestId).toBe(request().exitRequestId)
  expect(wrapper.text()).toContain('退出申请已撤回，报名仍然有效')
  expect(wrapper.find('.exit-request-withdraw').exists()).toBe(false); expect(wrapper.find('.exit-request-submit').exists()).toBe(true)
})
it.each([{ ...before(), exitPolicy: 'FREE' }, { ...before(), hasParticipation: false, currentAttempt: { ...attempt, state: 'PENDING' } }, { ...before(), processingClosed: true }])('offers no fresh request for ineligible state %o', async value => {
  panel(value); expect(wrapper.find('.exit-request-submit').exists()).toBe(false); expect(post).not.toHaveBeenCalled()
})
it('reconciles an actually committed lost response instead of keeping an obsolete unknown notice', async () => {
  panel(); post.mockImplementation(async () => { server = pending(); throw new api.ExitRequestError(true, new Error('lost')) })
  await wrapper.get('textarea').setValue('原原因'); await submit()
  expect(wrapper.text()).toContain('退出待审核'); expect(wrapper.text()).not.toContain('结果尚未确认'); expect(post).toHaveBeenCalledTimes(1)
})
it('retains the original key/body through unknown result, failed query and later token failure', async () => {
  panel(); post.mockRejectedValueOnce(new api.ExitRequestError(true, new Error('lost'))).mockRejectedValueOnce(new api.ExitRequestError(false, new Error('csrf'))).mockImplementationOnce(async () => { server = pending(); return {} })
  await wrapper.get('textarea').setValue('原原因'); await submit(); const original = post.mock.calls[0][0]
  expect(wrapper.get('textarea').element.disabled).toBe(true)
  reload.mockImplementationOnce(() => snapshot(null)); await submit(); expect(post).toHaveBeenCalledTimes(1)
  await submit(); expect(post.mock.calls[1][0]).toEqual(original)
  await submit(); expect(post.mock.calls[2][0]).toEqual(original); expect(wrapper.text()).toContain('退出待审核')
})
it('does not retarget an old request onto a newer pending request after the pre-write query', async () => {
  panel(pending()); server = { ...pending(), currentAttempt: { ...attempt, version: '4' }, currentExitRequest: { ...request(), exitRequestId: '9007199254740996', reason: '新的请求' } }
  await wrapper.get('.exit-request-withdraw').trigger('click'); await flushPromises()
  expect(post).not.toHaveBeenCalled(); expect(wrapper.text()).toContain('新的请求')
})
it('does not invent a pending result when the successful response is followed by a failed query', async () => {
  panel(); post.mockResolvedValue({ exitRequest: request() }); reload.mockImplementationOnce(() => snapshot(before())).mockImplementationOnce(() => snapshot(null))
  await wrapper.get('textarea').setValue('原因'); await submit()
  expect(wrapper.find('.exit-request-current').exists()).toBe(false)
})
it('clears private form state and ignores a late result after account changes', async () => {
  panel(); let resolve; post.mockReturnValue(new Promise(r => { resolve = r }))
  await wrapper.get('textarea').setValue('私人原因'); await wrapper.get('form').trigger('submit'); await flushPromises()
  session.state.user = { userId: '8' }; await snapshot({ ...before(), hasParticipation: false, currentAttempt: null }); await flushPromises()
  resolve({}); await flushPromises(); expect(wrapper.text()).not.toContain('私人原因'); expect(wrapper.emitted('changed')).toBeUndefined()
})
it('renders only the dedicated owner reason view with no approval placeholder actions', async () => {
  vi.spyOn(api, 'readExitRequests').mockResolvedValue({ processingClosed: false, items: [{ ...request(), nickname: '申请人', username: 'user', attemptVersion: '2' }] })
  wrapper = mount(ExitRequestManagement, { props: { activityId: '42' } }); await flushPromises()
  expect(wrapper.find('script').exists()).toBe(false); expect(wrapper.text()).toContain('<script>private reason</script>')
  expect(wrapper.findAll('button').map(b => b.text())).toEqual(['刷新退出申请'])
  expect(wrapper.text()).toContain('版本 1')
})
it('hides owner data on failure and ignores old owner responses after switching users', async () => {
  let finish; const read = vi.spyOn(api, 'readExitRequests').mockReturnValueOnce(new Promise(r => { finish = r })).mockRejectedValue(new ApiError({ message: 'forbidden' }, '', 403))
  wrapper = mount(ExitRequestManagement, { props: { activityId: '42' } }); session.state.user = { userId: '8' }; await flushPromises()
  finish({ items: [request()], processingClosed: false }); await flushPromises()
  expect(read).toHaveBeenCalledTimes(2); expect(wrapper.text()).not.toContain('private reason'); expect(wrapper.text()).toContain('没有权限')
})
