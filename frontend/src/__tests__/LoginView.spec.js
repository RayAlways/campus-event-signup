import { it, expect, vi, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { ApiError, SessionError } from '../api/auth.js'
const { state, login } = vi.hoisted(() => ({ state: { user: null, status: 'anonymous', pending: false }, login: vi.fn() }))
vi.mock('../composables/useSession.js', () => ({ useSession: () => ({ state, login }) }))
import LoginView from '../views/LoginView.vue'
const options = { global: { stubs: { RouterLink: true } } }
afterEach(() => { login.mockReset(); state.user = null; state.status = 'anonymous' })
async function fill(wrapper) { await wrapper.get('#username').setValue(' Alice_1 '); await wrapper.get('#password').setValue('  password  ') }
it('submits the original password only once and clears it after successful login', async () => {
  let finish; login.mockReturnValue(new Promise(resolve => { finish = resolve }))
  const wrapper = mount(LoginView, options); await fill(wrapper)
  await wrapper.get('form').trigger('submit'); await wrapper.get('form').trigger('submit')
  expect(login).toHaveBeenCalledOnce(); expect(login).toHaveBeenCalledWith({ username: ' Alice_1 ', password: '  password  ' })
  expect(wrapper.get('button').element.disabled).toBe(true)
  finish(); await flushPromises(); expect(wrapper.get('#password').element.value).toBe('')
})
it('shows errors, keeps correctable values and focuses the first invalid field', async () => {
  login.mockRejectedValue(new ApiError({ code: 'VALIDATION_ERROR', message: '请检查输入内容', details: { fields: { username: '格式错误' } } }, 'example-request', 400))
  const wrapper = mount(LoginView, { ...options, attachTo: document.body }); await fill(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.get('[role=alert]').text()).toContain('example-request')
  expect(document.activeElement).toBe(wrapper.get('#username').element)
  expect(wrapper.get('#username').element.value).toBe(' Alice_1 ')
  expect(wrapper.get('button').element.disabled).toBe(false); wrapper.unmount()
})
it.each(['csrf', 'login'])('reports %s timeouts and allows a deliberate retry', async stage => {
  login.mockRejectedValue(new SessionError('login', stage, new Error('timeout')))
  const wrapper = mount(LoginView, options); await fill(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.get('[role=alert]').text()).toContain(stage === 'csrf' ? '尚未提交登录' : '无法确认登录结果')
  expect(wrapper.get('button').element.disabled).toBe(false)
  expect(login).toHaveBeenCalledOnce()
})
it('displays server-provided nicknames as text', () => {
  state.status = 'authenticated'
  state.user = { username: 'alice', nickname: '<img src=x onerror=alert(1)>' }
  const wrapper = mount(LoginView, options)
  expect(wrapper.find('img').exists()).toBe(false); expect(wrapper.text()).toContain(state.user.nickname)
})

it('preserves a validated activity return link after login and rejects external redirects',()=>{
 state.status='authenticated';state.user={username:'alice',nickname:'Alice'}
 const render=returnTo=>mount(LoginView,{props:{returnTo},global:{stubs:{RouterLink:{props:['to'],template:'<a :href="to"><slot /></a>'}}}})
 const valid=render('/activities/9007199254740993');expect(valid.find('a[href="/activities/9007199254740993"]').exists()).toBe(true);valid.unmount()
 const unsafe=render('https://untrusted.example');expect(unsafe.text()).not.toContain('返回活动继续报名');unsafe.unmount()
})

it('allows a management return link while rejecting other paths and encoded external jumps',()=>{
 state.status='authenticated';state.user={username:'alice',nickname:'Alice'}
 const render=returnTo=>mount(LoginView,{props:{returnTo},global:{stubs:{RouterLink:{props:['to'],template:'<a :href="to"><slot /></a>'}}}})
 const target='/activities/9007199254740993/participation-management',valid=render(target);expect(valid.text()).toContain('返回参加管理');expect(valid.get('a').attributes('href')).toBe(target);valid.unmount()
 for(const path of ['/activities/42/admin','//untrusted.example','/activities/42/participation-management/extra','/activities/42%2f%2funtrusted.example']){const wrapper=render(path);expect(wrapper.text()).not.toContain('返回参加管理');wrapper.unmount()}
})
