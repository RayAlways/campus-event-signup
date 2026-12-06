import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive, nextTick } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import ParticipationManagementView from '../views/ParticipationManagementView.vue'
import * as api from '../api/participationManagement.js'
import * as sessions from '../composables/useSession.js'
const payload=()=>({activity:{activityId:'42',title:'校园读书交流',enrollmentMode:'APPROVAL_REQUIRED',registrationPhase:'OPEN',hasStarted:false,serverTime:'2026-12-06T00:00:00Z'},summary:{capacity:3,confirmedCount:1,pendingCount:1,availableSeats:2},applications:[{attemptId:'9007199254740993',username:'earlier',nickname:'<img src=x>',state:'REJECTED',submittedAt:'2026-12-04T00:00:00Z',applicationSeq:'10',isCurrent:false},{attemptId:'9007199254740994',username:'pending_user',nickname:'待审核同学',state:'PENDING',submittedAt:'2026-12-05T00:00:00Z',applicationSeq:'2',isCurrent:true}],roster:[{attemptId:'9007199254740995',username:'confirmed_user',nickname:'成功同学',state:'CONFIRMED',version:'1',exitRequest:{reason:'私人测试字段，不应显示'}}]})
let session,read
const options={props:{id:'42'},global:{stubs:{RouterLink:{name:'RouterLink',props:['to'],template:'<a><slot /></a>'}}}}
beforeEach(()=>{session={state:reactive({status:'authenticated',user:{userId:'7'}}),restore:vi.fn()};vi.spyOn(sessions,'useSession').mockReturnValue(session);read=vi.spyOn(api,'readParticipationManagement').mockResolvedValue(payload())})
afterEach(()=>vi.restoreAllMocks())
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
