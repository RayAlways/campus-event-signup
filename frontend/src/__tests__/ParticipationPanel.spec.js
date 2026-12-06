import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { reactive, nextTick } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import ParticipationPanel from '../components/ParticipationPanel.vue'
import * as api from '../api/enrollments.js'
import * as sessions from '../composables/useSession.js'
import { ApiError } from '../api/auth.js'
const activity={activityId:'42',enrollmentMode:'FIRST_COME_FIRST_SERVED',registrationPhase:'OPEN',availableSeats:2,hasStarted:false,hasEnded:null}
const empty=()=>({activityId:'42',exitPolicy:'FREE',currentAttempt:null,latestAttempt:null,currentExitRequest:null,latestExitRequest:null,hasParticipation:false,processingClosed:false})
const confirmed=()=>({...empty(),hasParticipation:true,currentAttempt:{attemptId:'9007199254740993',state:'CONFIRMED'},latestAttempt:{attemptId:'9007199254740993',state:'CONFIRMED'}})
const mutation={activityId:'42',attempt:{attemptId:'9007199254740993',state:'CONFIRMED'},hasParticipation:true,exitRequest:null}
let session
const mountPanel=()=>mount(ParticipationPanel,{props:{activity},global:{stubs:{RouterLink:{name:'RouterLink',props:['to'],template:'<a><slot /></a>'}}}})
beforeEach(()=>{session={state:reactive({status:'authenticated',user:{userId:'7'}}),restore:vi.fn()};vi.spyOn(sessions,'useSession').mockReturnValue(session);vi.spyOn(api,'myParticipation').mockResolvedValue(empty())})
afterEach(()=>vi.restoreAllMocks())
it('queries current state after enrollment and prevents duplicate clicks',async()=>{
 let finish;const call=vi.spyOn(api,'enroll').mockReturnValue(new Promise(resolve=>{finish=resolve}));api.myParticipation.mockResolvedValueOnce(empty()).mockResolvedValueOnce(confirmed())
 const wrapper=mountPanel();await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await wrapper.get('.enrollment-button').trigger('click');expect(call).toHaveBeenCalledTimes(1)
 finish(mutation);await flushPromises();expect(api.myParticipation).toHaveBeenCalledTimes(2);expect(wrapper.text()).toContain('报名成功');expect(wrapper.emitted('refresh')).toHaveLength(1);wrapper.unmount()
})
it('does not present the command receipt as current qualification when the status read fails',async()=>{
 vi.spyOn(api,'enroll').mockResolvedValue(mutation);api.myParticipation.mockResolvedValueOnce(empty()).mockRejectedValueOnce(new Error('offline'))
 const wrapper=mountPanel();await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises()
 expect(wrapper.text()).not.toContain('报名成功');expect(wrapper.text()).toContain('暂时无法确认本人状态');expect(wrapper.get('.enrollment-button').element.disabled).toBe(true);wrapper.unmount()
})
it('keeps the original key through public-object refresh, a closed phase and a CSRF retry failure',async()=>{
 let committed=false
 api.myParticipation.mockImplementation(async()=>committed?confirmed():empty())
 const call=vi.spyOn(api,'enroll').mockRejectedValueOnce(new api.EnrollmentError(true,new Error('lost'))).mockRejectedValueOnce(new api.EnrollmentError(false,new Error('csrf'))).mockImplementationOnce(async()=>{committed=true;return mutation})
 const wrapper=mountPanel();await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises();const original={...call.mock.calls[0][0]}
 await wrapper.setProps({activity:{...activity,registrationPhase:'CLOSED',availableSeats:0},availabilityFresh:false});await flushPromises()
 expect(wrapper.get('.enrollment-button').text()).toBe('重试原报名');expect(wrapper.get('.enrollment-button').element.disabled).toBe(false)
 for(let i=0;i<2;i++){await wrapper.get('.enrollment-button').trigger('click');await flushPromises();expect(call.mock.calls[i+1][0]).toEqual(original)}
 expect(wrapper.text()).toContain('报名成功');expect(api.myParticipation.mock.calls.length).toBeGreaterThan(3);wrapper.unmount()
})
it('queries before retry and never resubmits while the personal status is unavailable',async()=>{
 const call=vi.spyOn(api,'enroll').mockRejectedValue(new api.EnrollmentError(true,new Error('lost')))
 const wrapper=mountPanel();await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises()
 api.myParticipation.mockRejectedValueOnce(new Error('query offline'));await wrapper.get('.enrollment-button').trigger('click');await flushPromises()
 expect(call).toHaveBeenCalledTimes(1);expect(wrapper.text()).toContain('暂时无法确认本人状态');expect(wrapper.get('.enrollment-button').text()).toBe('重试原报名');wrapper.unmount()
})
it('reconciles already-participating rejection with the actual current state',async()=>{
 vi.spyOn(api,'enroll').mockRejectedValue(new ApiError({code:'ALREADY_PARTICIPATING',message:'已有当前报名'},'',409));api.myParticipation.mockResolvedValueOnce(empty()).mockResolvedValueOnce(confirmed())
 const wrapper=mountPanel();await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises();expect(wrapper.text()).toContain('报名成功');expect(wrapper.text()).not.toContain('已有当前报名');wrapper.unmount()
})
it('ignores a late enrollment response after the account changes',async()=>{
 let finish;vi.spyOn(api,'enroll').mockReturnValue(new Promise(resolve=>{finish=resolve}));const wrapper=mountPanel();await flushPromises();await wrapper.get('.enrollment-button').trigger('click')
 session.state.user={userId:'8'};await nextTick();finish(mutation);await flushPromises();expect(wrapper.text()).not.toContain('报名成功');expect(wrapper.emitted('refresh')).toBeUndefined();wrapper.unmount()
})
it('offers a login return link without reading private state anonymously',async()=>{
 session.state.status='anonymous';session.state.user=null;const wrapper=mountPanel();await flushPromises();expect(api.myParticipation).not.toHaveBeenCalled()
 expect(wrapper.getComponent({name:'RouterLink'}).props('to')).toEqual({path:'/login',query:{returnTo:'/activities/42'}});wrapper.unmount()
})
it.each([{registrationPhase:'CLOSED'},{registrationPhase:'NOT_OPEN'},{hasStarted:true},{availableSeats:0}])('blocks a new command for an ineligible public snapshot %o',async change=>{
 const call=vi.spyOn(api,'enroll');const wrapper=mountPanel();await wrapper.setProps({activity:{...activity,...change}});await flushPromises();expect(wrapper.get('.enrollment-button').element.disabled).toBe(true);expect(call).not.toHaveBeenCalled();wrapper.unmount()
})

const pending=()=>({...empty(),currentAttempt:{attemptId:'9007199254740993',state:'PENDING',submittedAt:'2026-12-06T00:00:00Z',applicationSeq:'5'},latestAttempt:{attemptId:'9007199254740993',state:'PENDING'}})
it('accepts an approval application even when full and shows pending without qualification',async()=>{
 const call=vi.spyOn(api,'enroll').mockResolvedValue({...mutation,attempt:{...mutation.attempt,state:'PENDING'},hasParticipation:false})
 api.myParticipation.mockResolvedValueOnce(empty()).mockResolvedValueOnce(pending())
 const wrapper=mountPanel();await wrapper.setProps({activity:{...activity,enrollmentMode:'APPROVAL_REQUIRED',availableSeats:0}});await flushPromises()
 expect(wrapper.get('.enrollment-button').text()).toBe('提交参加申请');expect(wrapper.get('.enrollment-button').element.disabled).toBe(false)
 await wrapper.get('.enrollment-button').trigger('click');await flushPromises();expect(JSON.parse(call.mock.calls[0][0].body).expectedEnrollmentMode).toBe('APPROVAL_REQUIRED')
 expect(wrapper.get('.enrollment-pending').text()).toContain('待审核，尚未报名成功');expect(wrapper.get('.enrollment-pending').text()).toContain('受理序号 5');expect(wrapper.find('.enrollment-success').exists()).toBe(false);expect(wrapper.find('.enrollment-button').exists()).toBe(false);wrapper.unmount()
})
it('recovers a lost application response through the personal query and stops original retries',async()=>{
 const call=vi.spyOn(api,'enroll').mockRejectedValue(new api.EnrollmentError(true,new Error('lost')));api.myParticipation.mockResolvedValueOnce(empty()).mockResolvedValueOnce(pending())
 const wrapper=mountPanel();await wrapper.setProps({activity:{...activity,enrollmentMode:'APPROVAL_REQUIRED'}});await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises()
 expect(wrapper.find('.enrollment-pending').exists()).toBe(true);expect(wrapper.find('.enrollment-button').exists()).toBe(false);expect(wrapper.text()).not.toContain('结果尚未确认');expect(call).toHaveBeenCalledTimes(1);wrapper.unmount()
})
it('reads an existing pending application before a retry and does not send another POST',async()=>{
 const call=vi.spyOn(api,'enroll').mockRejectedValue(new api.EnrollmentError(true,new Error('lost')))
 const wrapper=mountPanel();await wrapper.setProps({activity:{...activity,enrollmentMode:'APPROVAL_REQUIRED'}});await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises()
 expect(wrapper.get('.enrollment-button').text()).toBe('重试原申请');api.myParticipation.mockResolvedValueOnce(pending());await wrapper.get('.enrollment-button').trigger('click');await flushPromises();expect(call).toHaveBeenCalledTimes(1);expect(wrapper.find('.enrollment-pending').exists()).toBe(true);wrapper.unmount()
})
it('derives pending processing expiry from the server while retaining its original record',async()=>{
 api.myParticipation.mockResolvedValue({...pending(),processingClosed:true})
 const wrapper=mountPanel();await wrapper.setProps({activity:{...activity,enrollmentMode:'APPROVAL_REQUIRED',hasStarted:true}});await flushPromises()
 expect(wrapper.get('.enrollment-pending').text()).toContain('待审核，处理已截止');expect(wrapper.text()).toContain('原申请记录保留');expect(wrapper.find('.enrollment-success').exists()).toBe(false);expect(wrapper.find('.enrollment-button').exists()).toBe(false);wrapper.unmount()
})
it('reads current confirmed facts after replaying an old pending receipt',async()=>{
 vi.spyOn(api,'enroll').mockResolvedValue({...mutation,attempt:{...mutation.attempt,state:'PENDING'},hasParticipation:false});api.myParticipation.mockResolvedValueOnce(empty()).mockResolvedValueOnce(confirmed())
 const wrapper=mountPanel();await wrapper.setProps({activity:{...activity,enrollmentMode:'APPROVAL_REQUIRED'}});await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises()
 expect(wrapper.find('.enrollment-success').exists()).toBe(true);expect(wrapper.find('.enrollment-pending').exists()).toBe(false);wrapper.unmount()
})
it.each([{registrationPhase:'CLOSED'},{registrationPhase:'NOT_OPEN'},{hasStarted:true}])('blocks new approval commands outside the eligible server phase %o',async change=>{
 const call=vi.spyOn(api,'enroll');const wrapper=mountPanel();await wrapper.setProps({activity:{...activity,enrollmentMode:'APPROVAL_REQUIRED',availableSeats:0,...change}});await flushPromises();expect(wrapper.get('.enrollment-button').element.disabled).toBe(true);expect(call).not.toHaveBeenCalled();wrapper.unmount()
})

it.each([true,false])('only offers the management link when the private capability is %s',async canManage=>{
 api.myParticipation.mockResolvedValue({...empty(),canManage});const wrapper=mountPanel();await flushPromises();expect(wrapper.find('.management-entry').exists()).toBe(canManage);if(canManage)expect(wrapper.findAllComponents({name:'RouterLink'}).find(l=>l.props('to')==='/activities/42/participation-management')).toBeTruthy();wrapper.unmount()
})

const rejected=()=>({...empty(),latestAttempt:{attemptId:'9007199254740993',state:'REJECTED',participationReviewedAt:'2026-12-06T01:00:00Z',participationReviewReason:'<img src=x> 条件不符'}})
it('shows the latest rejection with a private plain-text reason instead of pretending no application exists',async()=>{
 api.myParticipation.mockResolvedValue(rejected());const wrapper=mountPanel();await flushPromises();expect(wrapper.get('.enrollment-rejected').text()).toContain('参加申请未通过');expect(wrapper.text()).toContain('<img src=x> 条件不符');expect(wrapper.find('img').exists()).toBe(false);expect(wrapper.find('.enrollment-button').exists()).toBe(false);wrapper.unmount()
})
it('keeps a newer current pending application ahead of an old rejection',async()=>{
 api.myParticipation.mockResolvedValue({...rejected(),currentAttempt:pending().currentAttempt});const wrapper=mountPanel();await flushPromises();expect(wrapper.find('.enrollment-pending').exists()).toBe(true);expect(wrapper.find('.enrollment-rejected').exists()).toBe(false);wrapper.unmount()
})
it('resolves a lost enrollment response even when its new application has already been rejected',async()=>{
 const call=vi.spyOn(api,'enroll').mockRejectedValue(new api.EnrollmentError(true,new Error('lost')));api.myParticipation.mockResolvedValueOnce(empty()).mockResolvedValueOnce(rejected());const wrapper=mountPanel();await flushPromises();await wrapper.get('.enrollment-button').trigger('click');await flushPromises();expect(wrapper.find('.enrollment-rejected').exists()).toBe(true);expect(wrapper.find('.enrollment-button').exists()).toBe(false);expect(wrapper.text()).not.toContain('结果尚未确认');expect(call).toHaveBeenCalledTimes(1);wrapper.unmount()
})
