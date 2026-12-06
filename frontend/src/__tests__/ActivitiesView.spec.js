import { it, expect, vi, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ActivitiesView from '../views/ActivitiesView.vue'
import * as api from '../api/activities.js'
import { activityStage, participationHint } from '../activityDisplay.js'
afterEach(() => vi.restoreAllMocks())
const activity = (id, title) => ({ activityId: id, title, description: '<script>notExecutable()</script>', organizer: { displayName: '公开昵称' }, location: '教室一',
  capacity: 10, confirmedCount: 2, availableSeats: 8, enrollmentMode: 'FIRST_COME_FIRST_SERVED', exitPolicy: 'APPROVAL_REQUIRED',
  registrationPhase: 'OPEN', hasStarted: false, hasEnded: null, startsAt: '2026-12-08T00:00:00Z', detailUrl: '/activities/' + id })
const mountView = () => mount(ActivitiesView, { global: { stubs: { RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } } })
it('shows loading then preserves the exact server order, IDs, real seats and pure text', async () => {
  let finish;vi.spyOn(api, 'listPublicActivities').mockReturnValue(new Promise(resolve => { finish=resolve }))
  const wrapper=mountView();await wrapper.vm.$nextTick();expect(wrapper.get('[role=status]').text()).toContain('正在加载活动')
  finish({ items: [activity('2','新发布'),activity('10','较早发布'),activity('9007199254740993','大编号活动')] });await flushPromises()
  expect(wrapper.findAll('.activity-card h2').map(x=>x.text())).toEqual(['新发布','较早发布','大编号活动'])
  expect(wrapper.findAll('.activity-card')[2].attributes('href')).toBe('/activities/9007199254740993')
  expect(wrapper.text()).toContain('剩余 8 位');expect(wrapper.text()).toContain('2 / 10 人已确认');expect(wrapper.find('script').exists()).toBe(false)
  expect(wrapper.text()).toContain('<script>notExecutable()</script>');wrapper.unmount()
})
it('shows a real empty state without example events', async () => {
  vi.spyOn(api, 'listPublicActivities').mockResolvedValue({ items: [] });const wrapper=mountView();await flushPromises()
  expect(wrapper.text()).toContain('暂无已发布活动');expect(wrapper.find('.activity-card').exists()).toBe(false);expect(wrapper.text()).toContain('共 0 场')
  wrapper.unmount()
})
it('distinguishes a failed read from empty and allows an explicit retry', async () => {
  const read=vi.spyOn(api,'listPublicActivities').mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce({ items: [activity('3','重试结果')] })
  const wrapper=mountView();await flushPromises();expect(wrapper.get('[role=alert]').text()).toContain('暂时无法读取活动');expect(wrapper.text()).not.toContain('暂无已发布活动')
  await wrapper.findAll('button').find(x=>x.text()==='重新读取').trigger('click');await flushPromises()
  expect(read).toHaveBeenCalledTimes(2);expect(wrapper.get('.activity-card h2').text()).toBe('重试结果');wrapper.unmount()
})
it('clears stale availability while refreshing and renders the newly returned snapshot', async () => {
  let finish;const read=vi.spyOn(api,'listPublicActivities').mockResolvedValueOnce({ items: [activity('3','旧结果')] }).mockReturnValueOnce(new Promise(resolve=>{finish=resolve}))
  const wrapper=mountView();await flushPromises();await wrapper.findAll('button').find(x=>x.text()==='刷新活动').trigger('click')
  expect(wrapper.find('.activity-card').exists()).toBe(false);expect(wrapper.text()).not.toContain('旧结果')
  finish({ items: [{ ...activity('3','新结果'), confirmedCount: 10, availableSeats: 0 }] });await flushPromises()
  expect(read).toHaveBeenCalledTimes(2);expect(wrapper.text()).toContain('剩余 0 位');expect(wrapper.text()).toContain('名额已满');wrapper.unmount()
})
it('keeps closed and ended activities visible and uses server flags instead of local time', async () => {
  vi.spyOn(Date,'now').mockReturnValue(Date.parse('2099-01-01T00:00:00Z'))
  vi.spyOn(api,'listPublicActivities').mockResolvedValue({ items: [{ ...activity('3','截止活动'),registrationPhase:'CLOSED' },{ ...activity('4','结束活动'),hasStarted:true,hasEnded:true }] })
  const wrapper=mountView();await flushPromises();expect(wrapper.findAll('.activity-card')).toHaveLength(2)
  expect(wrapper.text()).toContain('报名已截止');expect(wrapper.text()).toContain('活动已结束');wrapper.unmount()
})
it('distinguishes full modes while always respecting time restrictions first', () => {
  const full={ ...activity('1','满额'),confirmedCount:10,availableSeats:0 }
  expect(participationHint(full)).toBe('名额已满。')
  const approval={...full,enrollmentMode:'APPROVAL_REQUIRED'}
  expect(participationHint(approval)).toContain('仍可提交待审核申请');expect(participationHint(approval)).toContain('不代表报名成功')
  expect(participationHint({...approval,registrationPhase:'CLOSED'})).not.toContain('仍可提交')
  expect(participationHint({...approval,registrationPhase:'NOT_OPEN'})).toContain('报名尚未开始')
  expect(activityStage({...approval,hasStarted:true,hasEnded:true})).toBe('活动已结束')
  expect(activityStage({...approval,hasStarted:true})).toBe('活动已开始')
})
