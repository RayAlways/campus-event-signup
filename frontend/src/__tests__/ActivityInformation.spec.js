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
  vi.spyOn(info, 'updateAnnouncement').mockResolvedValue({ changed: true })
  vi.spyOn(info, 'updateSchedule').mockResolvedValue({ changed: true })
  vi.spyOn(info, 'updateExitPolicy').mockResolvedValue({ changed: true })
  vi.spyOn(info, 'updateEnrollmentMode').mockResolvedValue({ changed: true })
  vi.spyOn(info, 'updateCapacity').mockResolvedValue({ changed: true })
  vi.spyOn(auth, 'refreshCsrf').mockResolvedValue({ headerName: 'X-CSRF-TOKEN', token: 'test' })
})

afterEach(() => { sessionStorage.clear(); vi.restoreAllMocks() })

it('validates capacity, preserves a rejected value and submits the same intent with the refreshed version', async () => {
  activities.readPublicActivity.mockResolvedValue({ ...activity, capacity: 3, confirmedCount: 2 })
  const wrapper = mount(Editor, { props: { activityId: '75', kind: 'capacity' } })
  await flushPromises()
  const capacity = wrapper.get('#activity-capacity-capacity')
  const reason = wrapper.get('#activity-capacity-reason')
  await reason.setValue('核对活动容量')
  for (const value of ['0', '2147483648', '2.5', '2e1']) {
    await capacity.setValue(value)
    await submit(wrapper)
    expect(wrapper.text()).toContain('容量须为 1 至 2147483647 的整数')
  }
  expect(info.updateCapacity).not.toHaveBeenCalled()
  await capacity.setValue('3')
  info.updateCapacity.mockRejectedValueOnce(new auth.ApiError({ code: 'STATE_CONFLICT', message: '版本已变化' }, 'sample', 409))
  activities.readPublicActivity.mockResolvedValue({ ...activity, capacity: 4, confirmedCount: 2, configVersion: '3' })
  await submit(wrapper)
  await flushPromises()
  expect(capacity.element.value).toBe('3')
  expect(reason.element.value).toBe('核对活动容量')
  await submit(wrapper)
  await flushPromises()
  const [first, second] = info.updateCapacity.mock.calls.map(call => call[1])
  expect(first.key).not.toBe(second.key)
  expect(JSON.parse(second.body)).toEqual({ capacity: 3, reason: '核对活动容量', expectedConfigVersion: '3' })
  expect(wrapper.emitted('capacity-saved')).toEqual([[true]])
  wrapper.unmount()
})

it('restores a pending capacity edit and replays its original body after a successful reread', async () => {
  const props = { activityId: '75', kind: 'capacity' }
  activities.readPublicActivity.mockResolvedValue({ ...activity, capacity: 3, confirmedCount: 2 })
  let wrapper = mount(Editor, { props })
  await flushPromises()
  await wrapper.get('#activity-capacity-capacity').setValue('2147483647')
  await wrapper.get('#activity-capacity-reason').setValue('扩容')
  info.updateCapacity.mockRejectedValueOnce(new Error('lost response'))
  await submit(wrapper)
  await flushPromises()
  const original = info.updateCapacity.mock.calls[0][1]
  wrapper.unmount()
  activities.readPublicActivity.mockResolvedValue({ ...activity, capacity: 2147483647, hasStarted: true, configVersion: '3' })
  wrapper = mount(Editor, { props })
  await flushPromises()
  expect(wrapper.get('#activity-capacity-capacity').element.value).toBe('2147483647')
  expect(wrapper.get('#activity-capacity-reason').element.value).toBe('扩容')
  info.readActivityChanges.mockRejectedValueOnce(new Error('GET failed'))
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateCapacity).toHaveBeenCalledTimes(1)
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateCapacity.mock.calls[1][1]).toEqual(original)
  expect(wrapper.emitted('capacity-saved')).toEqual([[true]])
  wrapper.unmount()
})

it('preserves the selected mode and reason when a rejected write refreshes the version', async () => {
  const modeActivity = { ...activity, enrollmentMode: 'APPROVAL_REQUIRED', registrationPhase: 'CLOSED' }
  activities.readPublicActivity.mockResolvedValue(modeActivity)
  const wrapper = mount(Editor, { props: { activityId: '75', kind: 'enrollmentMode' } })
  await flushPromises()
  const mode = wrapper.get('#activity-enrollmentMode-enrollmentMode')
  const reason = wrapper.get('#activity-enrollmentMode-reason')
  await mode.setValue('FIRST_COME_FIRST_SERVED')
  await reason.setValue('保留原申请顺序')
  info.updateEnrollmentMode.mockRejectedValueOnce(new auth.ApiError({ code: 'STATE_CONFLICT', message: '版本已变化' }, 'sample', 409))
  activities.readPublicActivity.mockResolvedValue({ ...modeActivity, configVersion: '3' })
  await submit(wrapper)
  await flushPromises()
  expect(mode.element.value).toBe('FIRST_COME_FIRST_SERVED')
  expect(reason.element.value).toBe('保留原申请顺序')
  expect(wrapper.text()).toContain('版本已变化')
  await submit(wrapper)
  await flushPromises()
  const [first, second] = info.updateEnrollmentMode.mock.calls.map(call => call[1])
  expect(first.key).not.toBe(second.key)
  expect(JSON.parse(second.body)).toEqual({
    enrollmentMode: 'FIRST_COME_FIRST_SERVED', reason: '保留原申请顺序', expectedConfigVersion: '3',
  })
  expect(wrapper.emitted('enrollment-mode-saved')).toEqual([[true]])
  wrapper.unmount()
})

it('sends the selected policy even for a no-change request and keeps the current version', async () => {
  activities.readPublicActivity.mockResolvedValue({ ...activity, exitPolicy: 'FREE', registrationPhase: 'CLOSED' })
  const wrapper = mount(Editor, { props: { activityId: '75', kind: 'exitPolicy' } })
  await flushPromises()
  await submit(wrapper)
  expect(info.updateExitPolicy).not.toHaveBeenCalled()
  expect(wrapper.text()).toContain('请填写变更说明')
  await wrapper.get('#activity-exitPolicy-reason').setValue('核对当前策略')
  info.updateExitPolicy.mockResolvedValueOnce({ changed: false })
  await submit(wrapper)
  await flushPromises()
  expect(JSON.parse(info.updateExitPolicy.mock.calls[0][1].body)).toEqual({
    exitPolicy: 'FREE', reason: '核对当前策略', expectedConfigVersion: '2',
  })
  expect(wrapper.emitted('exit-policy-saved')).toEqual([[false]])
  wrapper.unmount()
})

it('restores an unknown policy command and sends the original key and body after a successful reread', async () => {
  const props = { activityId: '75', kind: 'exitPolicy' }
  activities.readPublicActivity.mockResolvedValue({ ...activity, exitPolicy: 'FREE' })
  let wrapper = mount(Editor, { props })
  await flushPromises()
  await wrapper.get('#activity-exitPolicy-exitPolicy').setValue('APPROVAL_REQUIRED')
  await wrapper.get('#activity-exitPolicy-reason').setValue('需要先审核')
  info.updateExitPolicy.mockRejectedValueOnce(new Error('lost response'))
  await submit(wrapper)
  await flushPromises()
  const original = info.updateExitPolicy.mock.calls[0][1]
  wrapper.unmount()
  activities.readPublicActivity.mockResolvedValue({ ...activity, configVersion: '3', exitPolicy: 'APPROVAL_REQUIRED', hasStarted: true })
  wrapper = mount(Editor, { props })
  await flushPromises()
  expect(wrapper.get('#activity-exitPolicy-exitPolicy').element.value).toBe('APPROVAL_REQUIRED')
  expect(wrapper.get('#activity-exitPolicy-reason').element.value).toBe('需要先审核')
  info.readActivityChanges.mockRejectedValueOnce(new Error('GET failed'))
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateExitPolicy).toHaveBeenCalledTimes(1)
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateExitPolicy.mock.calls[1][1]).toEqual(original)
  expect(wrapper.emitted('exit-policy-saved')).toEqual([[true]])
  wrapper.unmount()
})

it('uses the latest policy baseline after a version conflict without preserving a stale default', async () => {
  activities.readPublicActivity.mockResolvedValue({ ...activity, exitPolicy: 'FREE' })
  const wrapper = mount(Editor, { props: { activityId: '75', kind: 'exitPolicy' } })
  await flushPromises()
  await wrapper.get('#activity-exitPolicy-reason').setValue('原说明保留')
  info.updateExitPolicy.mockRejectedValueOnce(new auth.ApiError({ code: 'STATE_CONFLICT', message: '版本已变化' }, 'sample', 409))
  activities.readPublicActivity.mockResolvedValue({ ...activity, configVersion: '3', exitPolicy: 'APPROVAL_REQUIRED' })
  await submit(wrapper)
  await flushPromises()
  expect(wrapper.get('#activity-exitPolicy-exitPolicy').element.value).toBe('APPROVAL_REQUIRED')
  expect(wrapper.get('#activity-exitPolicy-reason').element.value).toBe('原说明保留')
  expect(wrapper.text()).toContain('版本已变化')
  wrapper.unmount()
})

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

it('publishes with an explicit null announcement version and updates using the two current versions', async () => {
  const versionOne = { body: '<em>第一版</em>', announcementVersion: '1', publishedAt: '2026-12-08T02:00:00Z' }
  const props = { activityId: '75', kind: 'announcement' }
  let wrapper = mount(Editor, { props })
  await flushPromises()
  expect(wrapper.get('#activity-announcement-body').element.value).toBe('')
  await wrapper.get('#activity-announcement-body').setValue(versionOne.body)
  await wrapper.get('#activity-announcement-reason').setValue('首次发布')
  activities.readPublicActivity.mockResolvedValue({ ...activity, configVersion: '3', announcement: versionOne })
  info.readActivityChanges.mockResolvedValue({ items: [
    { changeId: '5', type: 'ANNOUNCEMENT_PUBLISHED', before: { announcement: null },
      after: { announcement: versionOne }, reason: '首次发布' },
    { changeId: '4', type: 'INFO_UPDATED', reason: '普通信息修改' },
  ] })
  await submit(wrapper)
  await flushPromises()
  expect(JSON.parse(info.updateAnnouncement.mock.calls[0][1].body)).toEqual({
    body: versionOne.body, expectedAnnouncementVersion: null, reason: '首次发布', expectedConfigVersion: '2',
  })
  expect(wrapper.emitted('announcement-saved')).toEqual([[true]])
  wrapper.unmount()
  wrapper = mount(Editor, { props })
  await flushPromises()
  expect(wrapper.get('#activity-announcement-body').element.value).toBe(versionOne.body)
  expect(wrapper.get('#activity-announcement-reason').element.value).toBe('')
  expect(wrapper.text()).toContain('活动公告已发布 · 版本 1')
  expect(wrapper.text()).toContain(versionOne.body)
  expect(wrapper.find('em').exists()).toBe(false)
  expect(wrapper.text()).not.toContain('普通信息修改')
  await wrapper.get('#activity-announcement-body').setValue('第二版')
  await wrapper.get('#activity-announcement-reason').setValue('调整地点')
  await submit(wrapper)
  await flushPromises()
  expect(JSON.parse(info.updateAnnouncement.mock.calls[1][1].body)).toEqual({
    body: '第二版', expectedAnnouncementVersion: '1', reason: '调整地点', expectedConfigVersion: '3',
  })
  expect(info.updateActivityInformation).not.toHaveBeenCalled()
  wrapper.unmount()
})

it('preserves the announcement inputs through a rejected save and a failed conflict refresh', async () => {
  const wrapper = mount(Editor, { props: { activityId: '75', kind: 'announcement' } })
  await flushPromises()
  const body = wrapper.get('#activity-announcement-body'), reason = wrapper.get('#activity-announcement-reason')
  await body.setValue('尚未保存的正文')
  await reason.setValue('尚未保存的说明')
  info.updateAnnouncement.mockRejectedValueOnce(new auth.ApiError({ code: 'STATE_CONFLICT', message: '活动版本已变化' }, 'id', 409))
  info.readActivityChanges.mockRejectedValueOnce(new Error('GET failed'))
  await submit(wrapper)
  await flushPromises()
  expect(wrapper.emitted('announcement-saved')).toBeUndefined()
  expect(body.element.value).toBe('尚未保存的正文')
  expect(reason.element.value).toBe('尚未保存的说明')
  expect(wrapper.get('[type="submit"]').element.disabled).toBe(true)
  activities.readPublicActivity.mockResolvedValue({ ...activity, configVersion: '3', announcement: {
    body: '其他页已保存', announcementVersion: '1', publishedAt: '2026-12-08T02:00:00Z',
  } })
  await wrapper.findAll('button').find(button => button.text() === '重新读取').trigger('click')
  await flushPromises()
  expect(body.element.value).toBe('尚未保存的正文')
  expect(reason.element.value).toBe('尚未保存的说明')
  expect(wrapper.get('[type="submit"]').element.disabled).toBe(false)
  wrapper.unmount()
})

it('retains both submitted versions and the original key during announcement recovery', async () => {
  const props = { activityId: '75', kind: 'announcement' }
  let wrapper = mount(Editor, { props })
  await flushPromises()
  await wrapper.get('#activity-announcement-body').setValue('新公告')
  await wrapper.get('#activity-announcement-reason').setValue('新安排')
  info.updateAnnouncement.mockRejectedValueOnce(new Error('response lost'))
    .mockRejectedValueOnce(new auth.ApiError({ code: 'CSRF_INVALID' }, 'sample', 403))
  await submit(wrapper)
  await flushPromises()
  const original = info.updateAnnouncement.mock.calls[0][1]
  wrapper.unmount()
  activities.readPublicActivity.mockResolvedValue({ ...activity, configVersion: '3', announcement: {
    body: '新公告', announcementVersion: '1', publishedAt: '2026-12-08T02:00:00Z',
  } })
  wrapper = mount(Editor, { props })
  await flushPromises()
  expect(wrapper.get('#activity-announcement-body').element.value).toBe('新公告')
  expect(wrapper.get('#activity-announcement-reason').element.value).toBe('新安排')
  info.readActivityChanges.mockRejectedValueOnce(new Error('GET failed'))
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateAnnouncement).toHaveBeenCalledTimes(1)
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateAnnouncement).toHaveBeenCalledTimes(2)
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateAnnouncement.mock.calls.map(call => call[1])).toEqual([original, original, original])
  expect(sessionStorage.length).toBe(0)
  wrapper.unmount()
})
it('locks elapsed time controls, omits unchanged microseconds, and clears only an explicitly emptied end', async () => {
  activities.readPublicActivity.mockResolvedValue({ ...activity, registrationPhase: 'CLOSED', hasStarted: false,
    registrationOpensAt: '2026-12-09T00:00:00.123456Z', registrationClosesAt: '2026-12-09T02:00:00.345678Z',
    startsAt: '2026-12-09T03:00:00.456789Z', endsAt: '2026-12-09T05:00:00.678901Z' })
  const wrapper = mount(Editor, { props: { activityId: '75', kind: 'schedule' } })
  await flushPromises()
  expect(wrapper.get('#activity-schedule-registrationOpensAt').element.disabled).toBe(true)
  expect(wrapper.get('#activity-schedule-registrationClosesAt').element.disabled).toBe(true)
  expect(wrapper.get('#activity-schedule-startsAt').element.value).toBe('2026-12-09T11:00:00.456')
  expect(wrapper.get('label[for="activity-schedule-endsAt"]').text()).toBe('活动结束')
  await wrapper.get('#activity-schedule-endsAt').setValue('')
  await wrapper.get('#activity-schedule-reason').setValue('移除活动结束')
  await submit(wrapper)
  await flushPromises()
  expect(JSON.parse(info.updateSchedule.mock.calls[0][1].body)).toEqual({
    endsAt: null, reason: '移除活动结束', expectedConfigVersion: '2',
  })
  expect(wrapper.emitted('schedule-saved')).toEqual([[true]])
  wrapper.unmount()
})

const scheduleActivity = { ...activity, registrationPhase: 'CLOSED', hasStarted: false,
  registrationOpensAt: '2026-12-09T00:00:00Z', registrationClosesAt: '2026-12-09T02:00:00Z',
  startsAt: '2026-12-09T03:00:00Z', endsAt: '2026-12-09T05:00:00Z' }
const scheduleEditor = () => mount(Editor, { props: { activityId: '75', kind: 'schedule' } })

it('preserves changed times and reason after an unsuccessful save, refreshing only untouched times', async () => {
  activities.readPublicActivity.mockResolvedValue(scheduleActivity)
  const wrapper = scheduleEditor()
  await flushPromises()
  const start = wrapper.get('#activity-schedule-startsAt'), reason = wrapper.get('#activity-schedule-reason')
  await start.setValue('2026-12-09T11:30')
  await reason.setValue('原改期说明')
  info.updateSchedule.mockRejectedValueOnce(new auth.ApiError({ code: 'STATE_CONFLICT', message: '活动版本已变化' }, 'id', 409))
  activities.readPublicActivity.mockResolvedValue({ ...scheduleActivity, configVersion: '3', endsAt: null })
  await submit(wrapper)
  await flushPromises()
  expect(wrapper.emitted('schedule-saved')).toBeUndefined()
  expect(start.element.value).toBe('2026-12-09T11:30')
  expect(reason.element.value).toBe('原改期说明')
  expect(wrapper.get('#activity-schedule-endsAt').element.value).toBe('')
  await submit(wrapper)
  await flushPromises()
  expect(JSON.parse(info.updateSchedule.mock.calls[1][1].body)).toEqual({
    startsAt: '2026-12-09T03:30:00.000Z', expectedConfigVersion: '3', reason: '原改期说明',
  })
  wrapper.unmount()
})

it('keeps pending schedule input and the original command visible through unknown results and failed prereads', async () => {
  activities.readPublicActivity.mockResolvedValue(scheduleActivity)
  let wrapper = scheduleEditor()
  await flushPromises()
  await wrapper.get('#activity-schedule-endsAt').setValue('')
  await wrapper.get('#activity-schedule-reason').setValue('保留清空说明')
  info.updateSchedule.mockRejectedValueOnce(new Error('connection lost'))
  await submit(wrapper)
  await flushPromises()
  const original = info.updateSchedule.mock.calls[0][1]
  expect(wrapper.emitted('schedule-saved')).toBeUndefined()
  expect(wrapper.get('#activity-schedule-reason').element.value).toBe('保留清空说明')
  wrapper.unmount()
  wrapper = scheduleEditor()
  await flushPromises()
  expect(wrapper.get('#activity-schedule-endsAt').element.value).toBe('')
  expect(wrapper.get('#activity-schedule-reason').element.value).toBe('保留清空说明')
  info.readActivityChanges.mockRejectedValueOnce(new Error('GET failed'))
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateSchedule).toHaveBeenCalledTimes(1)
  expect(wrapper.get('#activity-schedule-reason').element.value).toBe('保留清空说明')
  await retry(wrapper).trigger('click')
  await flushPromises()
  expect(info.updateSchedule.mock.calls[1][1]).toEqual(original)
  expect(wrapper.emitted('schedule-saved')).toEqual([[true]])
  expect(sessionStorage.length).toBe(0)
  wrapper.unmount()
})
