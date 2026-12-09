import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive, nextTick } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import ParticipationManagementView from '../views/ParticipationManagementView.vue'
import * as api from '../api/participationManagement.js'
import * as sessions from '../composables/useSession.js'
import * as reviews from '../api/participationReviews.js'
const payload=()=>({activity:{activityId:'42',title:'校园读书交流',enrollmentMode:'APPROVAL_REQUIRED',registrationPhase:'OPEN',hasStarted:false,serverTime:'2026-12-06T00:00:00Z'},summary:{capacity:3,confirmedCount:1,pendingCount:1,availableSeats:2},applications:[{attemptId:'9007199254740993',username:'earlier',nickname:'<img src=x>',state:'REJECTED',submittedAt:'2026-12-04T00:00:00Z',applicationSeq:'10',isCurrent:false},{attemptId:'9007199254740994',username:'pending_user',nickname:'待审核同学',version:'1',state:'PENDING',submittedAt:'2026-12-05T00:00:00Z',applicationSeq:'2',isCurrent:true}],roster:[{attemptId:'9007199254740995',username:'confirmed_user',nickname:'成功同学',state:'CONFIRMED',version:'1',exitRequest:{reason:'私人测试字段，不应显示'}}]})
let session,read
const options={props:{id:'42'},global:{stubs:{RouterLink:{name:'RouterLink',props:['to'],template:'<a><slot /></a>'}}}}
beforeEach(()=>{session={state:reactive({status:'authenticated',user:{userId:'7'}}),restore:vi.fn()};vi.spyOn(sessions,'useSession').mockReturnValue(session);read=vi.spyOn(api,'readParticipationManagement').mockResolvedValue(payload())})
afterEach(()=>vi.restoreAllMocks())
it('renders only current candidates in server order in the owner waitlist tab', async () => {
  const snapshot = payload()
  snapshot.summary.waitlistedCount = 2
  snapshot.applications.push(
    { ...snapshot.applications[1], attemptId: '9', state: 'WAITLISTED', username: 'wait_2', isCurrent: true },
    { ...snapshot.applications[1], attemptId: '10', state: 'WAITLISTED', username: 'old', isCurrent: false },
    { ...snapshot.applications[1], attemptId: '11', state: 'WAITLISTED', username: 'wait_10', isCurrent: true },
  )
  read.mockResolvedValue(snapshot)
  const wrapper = mount(ParticipationManagementView, options)
  await flushPromises()
  await wrapper.findAll('.management-tabs button').find(button => button.text() === '候补名单（2）').trigger('click')
  expect(wrapper.findAll('tbody tr').map(row => row.get('td').text())).toEqual(['wait_2', 'wait_10'])
  expect(wrapper.text()).toContain('候补中，尚未报名成功')
  expect(wrapper.find('.review-approve').exists()).toBe(false)
  expect(read).toHaveBeenCalledOnce()
  wrapper.unmount()
})
it('collapses a saved schedule and keeps its feedback visible even while the aggregate reloads', async () => {
  let finish
  read.mockResolvedValueOnce(payload()).mockImplementationOnce(() => new Promise(resolve => { finish = resolve }))
  const wrapper = mount(ParticipationManagementView, { ...options, attachTo: document.body, global: { stubs: {
    ...options.global.stubs,
    ActivityInformationEditor: { template: '<button @click="$emit(\'schedule-saved\', true)">完成改期</button>' },
  } } })
  await flushPromises()
  await wrapper.findAll('button').find(button => button.text() === '调整活动时间').trigger('click')
  await wrapper.findAll('button').find(button => button.text() === '完成改期').trigger('click')
  await flushPromises()
  const message = wrapper.get('.review-notice')
  expect(message.text()).toContain('活动时间已调整')
  expect(document.activeElement).toBe(message.element)
  expect(wrapper.findAll('button').some(button => button.text() === '完成改期')).toBe(false)
  finish(payload())
  await flushPromises()
  expect(wrapper.get('.review-notice').text()).toContain('活动时间已调整')
  await wrapper.findAll('button').find(button => button.text() === '调整活动时间').trigger('click')
  expect(wrapper.find('.review-notice').exists()).toBe(false)
  wrapper.unmount()
})
it('keeps server order and switches views without another request, limiting roster to three visible fields',async()=>{
 const wrapper=mount(ParticipationManagementView,options);await flushPromises();const rows=wrapper.findAll('.application-table tbody tr');expect(rows[0].text()).toContain('earlier');expect(rows[1].text()).toContain('pending_user');expect(rows[0].text()).toContain('历史记录');expect(wrapper.text()).toContain('待审核，尚未报名成功');expect(wrapper.find('img').exists()).toBe(false)
 await wrapper.findAll('.management-tabs button')[1].trigger('click');expect(read).toHaveBeenCalledTimes(1);expect(wrapper.findAll('.roster-table th').map(x=>x.text())).toEqual(['用户名','昵称','报名状态']);expect(wrapper.text()).toContain('confirmed_user');expect(wrapper.text()).not.toContain('私人测试字段');expect(wrapper.text()).not.toContain('9007199254740995');wrapper.unmount()
})
it('shows separate genuine empty states for applications and roster',async()=>{
 read.mockResolvedValue({...payload(),applications:[],roster:[],summary:{capacity:3,confirmedCount:0,pendingCount:0,availableSeats:3}});const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(wrapper.text()).toContain('暂时没有参加申请');await wrapper.findAll('.management-tabs button')[1].trigger('click');expect(wrapper.text()).toContain('当前没有报名成功的参加者');wrapper.unmount()
})
it('shows read failure rather than empty membership and retries only the aggregate GET',async()=>{
 read.mockRejectedValueOnce(new Error('offline'));const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(wrapper.get('[role=alert]').text()).toContain('暂时无法读取');expect(wrapper.text()).not.toContain('暂时没有参加申请');await wrapper.get('button').trigger('click');await flushPromises();expect(read).toHaveBeenCalledTimes(2);expect(wrapper.text()).toContain('校园读书交流');wrapper.unmount()
})
it('clears data on activity change and ignores the old activity response',async()=>{
 let finish;read.mockImplementationOnce(()=>new Promise(resolve=>{finish=resolve})).mockResolvedValueOnce({...payload(),activity:{...payload().activity,activityId:'43',title:'第二场活动'}});const wrapper=mount(ParticipationManagementView,options);await flushPromises();await wrapper.setProps({id:'43'});await flushPromises();finish(payload());await flushPromises();expect(wrapper.text()).toContain('第二场活动');expect(wrapper.text()).not.toContain('校园读书交流');wrapper.unmount()
})
it('clears private data immediately on logout and rejects a late refresh response',async()=>{
 const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(wrapper.text()).toContain('pending_user');let finish;read.mockImplementationOnce(()=>new Promise(resolve=>{finish=resolve}));await wrapper.get('.management-refresh').trigger('click');session.state.status='anonymous';session.state.user=null;await nextTick();finish(payload());await flushPromises();expect(wrapper.text()).toContain('请先登录');expect(wrapper.text()).not.toContain('pending_user');expect(wrapper.find('table').exists()).toBe(false);wrapper.unmount()
})
it('discards the old owner view when switching to an account that cannot manage the activity',async()=>{
 const wrapper=mount(ParticipationManagementView,options);await flushPromises();read.mockRejectedValueOnce({status:403});session.state.user={userId:'8'};await flushPromises();expect(wrapper.text()).toContain('没有权限');expect(wrapper.text()).not.toContain('pending_user');wrapper.unmount()
})
it('shows server-derived processing closure without changing pending rows or exposing future action buttons',async()=>{
 read.mockResolvedValue({...payload(),activity:{...payload().activity,hasStarted:true,registrationPhase:'CLOSED'}});const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(wrapper.text()).toContain('处理已截止');expect(wrapper.text()).toContain('待审核，尚未报名成功');expect(wrapper.findAll('button').some(b=>/通过|拒绝|导出/.test(b.text()))).toBe(false);wrapper.unmount()
})
it('does not read private data anonymously and preserves a management login target',async()=>{
 session.state.status='anonymous';session.state.user=null;const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(read).not.toHaveBeenCalled();const link=wrapper.findAllComponents({name:'RouterLink'}).find(l=>typeof l.props('to')==='object');expect(link.props('to')).toEqual({path:'/login',query:{returnTo:'/activities/42/participation-management'}});wrapper.unmount()
})
it.each([{status:401,message:'登录已失效'},{status:404,message:'活动不存在或不可见'},{status:409,code:'ACTIVITY_NOT_PUBLISHED',message:'活动尚未发布'}])('distinguishes authentication, visibility and draft errors %o',async error=>{
 read.mockRejectedValueOnce(error);const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(wrapper.text()).toContain(error.message);expect(wrapper.find('table').exists()).toBe(false);if(error.status===401)expect(session.restore).toHaveBeenCalledOnce();wrapper.unmount()
})

const reviewed=state=>{const d=payload();d.applications[1]={...d.applications[1],state,version:'2',isCurrent:state==='CONFIRMED',participationReviewedAt:'2026-12-06T01:00:00Z',participationReviewReason:state==='REJECTED'?'条件不符':null};return d}
it('confirms an explicit attempt and version once, then reads the aggregate rather than trusting the receipt',async()=>{
 let finish;const call=vi.spyOn(reviews,'reviewParticipation').mockReturnValue(new Promise(resolve=>{finish=resolve}));read.mockResolvedValueOnce(payload()).mockResolvedValueOnce(reviewed('CONFIRMED'))
 const wrapper=mount(ParticipationManagementView,options);await flushPromises();await wrapper.get('.review-approve').trigger('click');expect(wrapper.get('.review-editor').text()).toContain('pending_user');await wrapper.get('.review-submit').trigger('click');await wrapper.get('.review-submit').trigger('click');expect(call).toHaveBeenCalledTimes(1);expect(JSON.parse(call.mock.calls[0][0].body)).toEqual({expectedVersion:'1'});expect(call.mock.calls[0][0].attemptId).toBe('9007199254740994');finish({attempt:{state:'CONFIRMED'}});await flushPromises();expect(read).toHaveBeenCalledTimes(2);expect(wrapper.find('.review-editor').exists()).toBe(false);expect(wrapper.findAll('.application-table tbody tr')[1].text()).toContain('报名成功');wrapper.unmount()
})
it('allows rejection at full capacity and counts 500 emoji as 500 characters',async()=>{
 const call=vi.spyOn(reviews,'reviewParticipation').mockResolvedValue({});read.mockResolvedValueOnce({...payload(),summary:{...payload().summary,availableSeats:0}}).mockResolvedValueOnce(reviewed('REJECTED'))
 const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(wrapper.get('.review-approve').element.disabled).toBe(true);expect(wrapper.get('.review-reject').element.disabled).toBe(false);await wrapper.get('.review-reject').trigger('click');await wrapper.get('#review-reason').setValue('🙂'.repeat(501));expect(wrapper.get('.review-submit').element.disabled).toBe(true);await wrapper.get('#review-reason').setValue('🙂'.repeat(500));expect(wrapper.get('.review-submit').element.disabled).toBe(false);await wrapper.get('.review-submit').trigger('click');await flushPromises();expect([...JSON.parse(call.mock.calls[0][0].body).reason].length).toBe(500);expect(wrapper.text()).toContain('条件不符');wrapper.unmount()
})
it('recovers a committed response loss through the current aggregate without another POST',async()=>{
 const call=vi.spyOn(reviews,'reviewParticipation').mockRejectedValue(new reviews.ReviewError(true,new Error('lost')));read.mockResolvedValueOnce(payload()).mockResolvedValueOnce(reviewed('CONFIRMED'))
 const wrapper=mount(ParticipationManagementView,options);await flushPromises();await wrapper.get('.review-approve').trigger('click');await wrapper.get('.review-submit').trigger('click');await flushPromises();expect(call).toHaveBeenCalledTimes(1);expect(wrapper.find('.review-editor').exists()).toBe(false);expect(wrapper.text()).not.toContain('结果尚未确认');wrapper.unmount()
})
it('preserves the original command across uncertainty and CSRF failure, querying before every retry',async()=>{
 let committed=false;read.mockImplementation(async()=>committed?reviewed('CONFIRMED'):payload());const call=vi.spyOn(reviews,'reviewParticipation').mockRejectedValueOnce(new reviews.ReviewError(true,new Error('lost'))).mockRejectedValueOnce(new reviews.ReviewError(false,new Error('csrf'))).mockImplementationOnce(async()=>{committed=true;return {}})
 const wrapper=mount(ParticipationManagementView,options);await flushPromises();await wrapper.get('.review-approve').trigger('click');await wrapper.get('.review-submit').trigger('click');await flushPromises();const original={...call.mock.calls[0][0]};for(let i=0;i<2;i++){await wrapper.get('.review-submit').trigger('click');await flushPromises();expect(call.mock.calls[i+1][0]).toEqual(original)}expect(wrapper.find('.review-editor').exists()).toBe(false);expect(read.mock.calls.length).toBeGreaterThan(3);wrapper.unmount()
})
it('does not POST a retry while the aggregate query is unavailable',async()=>{
 const call=vi.spyOn(reviews,'reviewParticipation').mockRejectedValue(new reviews.ReviewError(true,new Error('lost')));const wrapper=mount(ParticipationManagementView,options);await flushPromises();await wrapper.get('.review-approve').trigger('click');await wrapper.get('.review-submit').trigger('click');await flushPromises();read.mockRejectedValueOnce(new Error('offline'));await wrapper.get('.review-submit').trigger('click');await flushPromises();expect(call).toHaveBeenCalledTimes(1);expect(wrapper.text()).toContain('暂时无法读取');wrapper.unmount()
})
it('does not show success when a successful receipt is followed by a failed aggregate read',async()=>{
 vi.spyOn(reviews,'reviewParticipation').mockResolvedValue({attempt:{state:'CONFIRMED'}});read.mockResolvedValueOnce(payload()).mockRejectedValueOnce(new Error('offline'));const wrapper=mount(ParticipationManagementView,options);await flushPromises();await wrapper.get('.review-approve').trigger('click');await wrapper.get('.review-submit').trigger('click');await flushPromises();expect(wrapper.text()).toContain('暂时无法读取');expect(wrapper.text()).not.toContain('已重新读取最新结果');expect(wrapper.find('table').exists()).toBe(false);wrapper.unmount()
})
it('ignores a late review response after an account switch and clears private input',async()=>{
 let finish;vi.spyOn(reviews,'reviewParticipation').mockReturnValue(new Promise(resolve=>{finish=resolve}));const wrapper=mount(ParticipationManagementView,options);await flushPromises();await wrapper.get('.review-reject').trigger('click');await wrapper.get('#review-reason').setValue('私人测试理由');await wrapper.get('.review-submit').trigger('click');read.mockRejectedValueOnce({status:403});session.state.user={userId:'8'};await nextTick();finish({});await flushPromises();expect(wrapper.text()).not.toContain('私人测试理由');expect(wrapper.find('.review-editor').exists()).toBe(false);expect(wrapper.text()).toContain('没有权限');wrapper.unmount()
})
it.each([{enrollmentMode:'FIRST_COME_FIRST_SERVED'},{hasStarted:true}])('does not offer fresh reviews when current settings prohibit them %o',async change=>{
 read.mockResolvedValue({...payload(),activity:{...payload().activity,...change}});const wrapper=mount(ParticipationManagementView,options);await flushPromises();expect(wrapper.find('.review-approve').exists()).toBe(false);expect(wrapper.find('.review-reject').exists()).toBe(false);wrapper.unmount()
})
