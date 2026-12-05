import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive, nextTick } from 'vue'
import DraftsView from '../views/DraftsView.vue'
import * as api from '../api/drafts.js'
import * as sessions from '../composables/useSession.js'
import { ApiError } from '../api/auth.js'
let session
const draft = (title = null, version = '1') => ({ ...api.emptyFields(), activityId: '9007199254740993', title, status: 'DRAFT', configVersion: version })
const mountView = () => mount(DraftsView, { global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } } })
beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '7' } }) }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  vi.spyOn(api, 'listDrafts').mockResolvedValue({ items: [] })
})
afterEach(() => vi.restoreAllMocks())
it('saves an empty draft without defaulting independent choices and prevents duplicate submission', async () => {
  let finish
  const save = vi.spyOn(api, 'saveDraft').mockReturnValue(new Promise(resolve => { finish = resolve }))
  const wrapper = mountView(); await flushPromises()
  expect(wrapper.get('#enrollmentMode option:checked').text()).toBe('未设置')
  expect(wrapper.get('#exitPolicy option:checked').text()).toBe('未设置')
  await wrapper.get('form').trigger('submit'); await wrapper.get('form').trigger('submit')
  expect(save).toHaveBeenCalledTimes(1)
  expect(JSON.parse(save.mock.calls[0][0].body)).toEqual(api.emptyFields())
  finish(draft()); await flushPromises()
  expect(wrapper.get('[role=status]').text()).toContain('草稿已保存，尚未发布')
  expect(wrapper.text()).toContain('9007199254740993')
  wrapper.unmount()
})
it('keeps invalid inputs and shows field errors without claiming success', async () => {
  vi.spyOn(api, 'saveDraft').mockRejectedValue(new ApiError({ code: 'VALIDATION_ERROR', message: '请检查草稿内容', details: { fields: { title: '标题过长' } } }, 'request-1', 400))
  const wrapper = mountView(); await flushPromises(); await wrapper.get('#title').setValue('未保存内容')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.get('#title').element.value).toBe('未保存内容'); expect(wrapper.text()).toContain('标题过长')
  expect(wrapper.find('.success').exists()).toBe(false); expect(wrapper.get('fieldset').element.disabled).toBe(false)
  wrapper.unmount()
})
it('locks an uncertain save to its exact original body and key until retried successfully', async () => {
  const save = vi.spyOn(api, 'saveDraft').mockRejectedValueOnce(new api.DraftSaveError(true, new Error('network'))).mockRejectedValueOnce(new api.DraftSaveError(false, new Error('csrf-network'))).mockResolvedValueOnce(draft('原内容'))
  const wrapper = mountView(); await flushPromises(); await wrapper.get('#title').setValue('原内容')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  const original = { ...save.mock.calls[0][0] }
  expect(wrapper.get('fieldset').element.disabled).toBe(true); expect(wrapper.text()).toContain('重试原保存')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(save.mock.calls[1][0]).toEqual(original); expect(wrapper.get('fieldset').element.disabled).toBe(true)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(save.mock.calls[2][0]).toEqual(original); expect(wrapper.get('fieldset').element.disabled).toBe(false)
  expect(wrapper.text()).toContain('草稿已保存'); wrapper.unmount()
})
it('keeps a stale edit on conflict and explicitly reloads the server version', async () => {
  api.listDrafts.mockResolvedValue({ items: [{ activityId: '9007199254740993', title: '旧草稿' }] })
  vi.spyOn(api, 'readDraft').mockResolvedValueOnce(draft('旧草稿')).mockResolvedValueOnce(draft('另一页面保存', '2'))
  const save = vi.spyOn(api, 'saveDraft').mockRejectedValue(new ApiError({ code: 'STATE_CONFLICT', message: 'conflict' }, '', 409))
  const wrapper = mountView(); await flushPromises(); await wrapper.findAll('aside button')[1].trigger('click'); await flushPromises()
  await wrapper.get('#title').setValue('本次输入'); await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.get('#title').element.value).toBe('本次输入'); expect(wrapper.text()).toContain('重新读取')
  expect(JSON.parse(save.mock.calls[0][0].body).expectedConfigVersion).toBe('1')
  await wrapper.findAll('form button')[1].trigger('click'); await flushPromises()
  expect(wrapper.get('#title').element.value).toBe('另一页面保存'); expect(wrapper.text()).toContain('配置版本 2')
  wrapper.unmount()
})
it('does not reveal a late private save to a different logged-in account', async () => {
  let finish
  vi.spyOn(api, 'saveDraft').mockReturnValue(new Promise(resolve => { finish = resolve }))
  const wrapper = mountView(); await flushPromises(); await wrapper.get('#title').setValue('A的私密草稿')
  await wrapper.get('form').trigger('submit'); session.state.user = { userId: '8' }; await nextTick()
  finish(draft('A的私密草稿')); await flushPromises()
  expect(wrapper.get('#title').element.value).toBe(''); expect(wrapper.text()).not.toContain('A的私密草稿')
  session.state.status = 'anonymous'; session.state.user = null; await nextTick()
  expect(wrapper.find('form').exists()).toBe(false); expect(wrapper.text()).toContain('请先登录');wrapper.unmount()
})
it('shows a failed list read as an error rather than an empty successful list', async () => {
  api.listDrafts.mockRejectedValue(new Error('网络不可用'))
  const wrapper = mountView(); await flushPromises()
  expect(wrapper.get('[role=alert]').text()).toContain('网络不可用'); expect(wrapper.text()).not.toContain('暂无已保存草稿')
  wrapper.unmount()
})
it('uses Beijing wall-clock input independent of the system timezone', () => {
  expect(api.beijingInput('2020-01-01T00:00:00.123456Z')).toBe('2020-01-01T08:00:00.123')
  expect(api.utcInput('2020-01-01T08:00:00.123')).toBe('2020-01-01T00:00:00.123Z')
  expect(api.utcInput('')).toBe(null)
})
