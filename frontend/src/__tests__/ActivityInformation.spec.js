import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { reactive } from 'vue'
import Editor from '../components/ActivityInformationEditor.vue'
import * as info from '../api/activityInformation.js'
import * as activities from '../api/activities.js'
import * as auth from '../api/auth.js'
import * as sessions from '../composables/useSession.js'

const activity = { activityId: '75', configVersion: '2', title: '原标题', description: '原介绍', location: '原地点' }
let session
const mountEditor = () => mount(Editor, { props: { activityId: '75' } })
const retry = wrapper => wrapper.findAll('button').find(button => button.text() === '重试原编辑')
const submit = wrapper => wrapper.get('form').trigger('submit')

beforeEach(() => {
  session = { state: reactive({ status: 'authenticated', user: { userId: '10' }, pending: false }), restore: vi.fn() }
  vi.spyOn(sessions, 'useSession').mockReturnValue(session)
  vi.spyOn(activities, 'readPublicActivity').mockResolvedValue(activity)
  vi.spyOn(info, 'readActivityChanges').mockResolvedValue({ items: [] })
  vi.spyOn(info, 'updateActivityInformation').mockResolvedValue({ changed: true })
  vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({ headerName: 'X-CSRF-TOKEN', token: 'test' })
})

afterEach(() => { sessionStorage.clear(); vi.restoreAllMocks() })

it('sends only edited fields, requires reason, and renders immutable history as text', async () => {
  const wrapper = mountEditor()
  await flushPromises()
  await submit(wrapper)
  expect(info.updateActivityInformation).not.toHaveBeenCalled()
  expect(wrapper.text()).toContain('请填写变更说明')
  await wrapper.get('#activity-info-title').setValue('替换标题')
  await wrapper.get('#activity-info-reason').setValue('更正')
  info.readActivityChanges.mockResolvedValue({ items: [{
    changeId: '1', type: 'INFO_UPDATED', configVersion: '3', occurredAt: '2026-12-08T02:00:00Z',
    before: { title: '原标题' }, after: { title: '替换标题' }, reason: '<em>纯文本</em>',
  }] })
  await submit(wrapper)
  await flushPromises()
  const [id, command, csrf] = info.updateActivityInformation.mock.calls[0]
  expect(id).toBe('75')
  expect(JSON.parse(command.body)).toEqual({ title: '替换标题', reason: '更正', expectedConfigVersion: '2' })
  expect(csrf.token).toBe('test')
  expect(wrapper.text()).toContain('<em>纯文本</em>')
  expect(wrapper.find('em').exists()).toBe(false)
  wrapper.unmount()
})

it('keeps key and body after reload and CSRF rejection, and blocks writes if recovery GET fails', async () => {
  let wrapper = mountEditor()
  await flushPromises()
  await wrapper.get('#activity-info-location').setValue('新地点')
  await wrapper.get('#activity-info-reason').setValue('地点更正')
  info.updateActivityInformation.mockRejectedValueOnce(new Error('lost response'))
    .mockRejectedValueOnce(new auth.ApiError({ code: 'CSRF_INVALID' }, 'sample', 403))
  await submit(wrapper)
  await flushPromises()
  const original = info.updateActivityInformation.mock.calls[0][1]
  expect(retry(wrapper)).toBeTruthy()
  wrapper.unmount()
  wrapper = mountEditor()
  await flushPromises()
  info.readActivityChanges.mockRejectedValueOnce(new Error('GET failed'))
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateActivityInformation).toHaveBeenCalledTimes(1)
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateActivityInformation).toHaveBeenCalledTimes(2)
  expect(retry(wrapper)).toBeTruthy()
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateActivityInformation.mock.calls.map(call => call[1])).toEqual([original, original, original])
  expect(wrapper.text()).toContain('活动信息已更新')
  expect(sessionStorage.length).toBe(0)
  wrapper.unmount()
})

it('reports no change and reloads after version conflict without using the old version', async () => {
  const wrapper = mountEditor()
  await flushPromises()
  await wrapper.get('#activity-info-reason').setValue('核对')
  info.updateActivityInformation.mockResolvedValueOnce({ changed: false })
  await submit(wrapper)
  await flushPromises()
  expect(wrapper.text()).toContain('没有变更')
  expect(wrapper.emitted('updated')).toBeUndefined()
  await wrapper.get('#activity-info-title').setValue('旧页标题')
  await wrapper.get('#activity-info-reason').setValue('旧页')
  info.updateActivityInformation.mockRejectedValueOnce(new auth.ApiError({ code: 'STATE_CONFLICT', message: '版本已变化' }, 'sample', 409))
  activities.readPublicActivity.mockResolvedValue({ ...activity, title: '他处已更新', configVersion: '3' })
  await submit(wrapper)
  await flushPromises()
  expect(wrapper.get('#activity-info-title').element.value).toBe('他处已更新')
  expect(wrapper.text()).toContain('版本已变化')
  expect(retry(wrapper)).toBeUndefined()
  wrapper.unmount()
})
