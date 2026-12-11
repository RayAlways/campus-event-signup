import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081'
const base = 'http://127.0.0.1:' + port
const run = path.join(project, '.local/run/story-3-7')
const inbox = '/api/my/notifications'
const review = 'APPROVAL_REQUIRED', direct = 'FIRST_COME_FIRST_SERVED'
const password = crypto.randomUUID()
const reasonInput = '#activity-cancel-reason'
const prepareOnly = process.argv.includes('--prepare')
const cases = [], errors = [], contexts = []
let failure, activityId
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)

const launcher = await chromium.launchPersistentContext(path.join(project, '.local/tmp/story-37-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const button = (page, name) => page.getByRole('button', { name, exact: true })
const seen = (page, message) => page.getByText(message, { exact: true }).first().waitFor()

async function data(response) {
  assert.ok(response.ok(), 'HTTP ' + response.status() + ' ' + new URL(response.url()).pathname)
  return (await response.json()).data
}
const get = (actor, url) => actor.context.request.get(base + url).then(data)
async function write(actor, url, body, method = 'POST') {
  const csrf = await get(actor, '/api/auth/csrf')
  return actor.context.request.fetch(base + url, {
    method, data: body, headers: { [csrf.headerName]: csrf.token, 'Idempotency-Key': crypto.randomUUID() },
  }).then(data)
}
async function openPage(context) {
  const page = await context.newPage()
  page.on('pageerror', error => errors.push(error.message))
  return page
}
async function openActor() {
  const context = await launcher.browser().newContext({ viewport: { width: 1440, height: 1000 } })
  contexts.push(context)
  return { context, page: await openPage(context) }
}
async function login(actor) {
  await actor.page.goto(base + '/login')
  await actor.page.locator('#username').fill(actor.username)
  await actor.page.locator('#password').fill(password)
  await button(actor.page, '登录').click()
  await actor.page.locator('[data-session-user]').waitFor()
}
async function account(nickname) {
  const actor = await openActor()
  actor.username = 'cancel_' + crypto.randomUUID().replaceAll('-', '').slice(0, 13)
  actor.nickname = nickname
  await write(actor, '/api/auth/register', { username: actor.username, nickname, password })
  await login(actor)
  return actor
}
async function setupActivity(owner, title, capacity) {
  const now = Date.now(), day = 86400000
  const draft = await write(owner, '/api/activities/drafts', {
    title, description: '取消和历史验证', location: '图书馆报告厅', capacity,
    enrollmentMode: review, exitPolicy: review, registrationOpensAt: new Date(now - 60000).toISOString(),
    registrationClosesAt: new Date(now + day * 6).toISOString(), startsAt: new Date(now + day * 7).toISOString(),
  })
  const id = draft.activityId, api = '/api/activities/' + id
  await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion })
  return { id, api, detail: base + '/activities/' + id, management: base + '/activities/' + id + '/participation-management' }
}
async function registrations(owner, activity, confirmed, candidate) {
  const { api } = activity
  for (const actor of [...confirmed, candidate]) {
    const { attempt } = await write(actor, api + '/registrations', { expectedEnrollmentMode: review })
    if (!confirmed.includes(actor)) continue
    const approved = (await write(owner, api + '/registrations/' + attempt.attemptId + '/approve',
      { expectedVersion: attempt.version })).attempt
    if (actor !== owner) {
      await write(actor, api + '/registrations/' + attempt.attemptId + '/exit-requests',
        { expectedVersion: approved.version, reason: '验证用退出理由，仅本人和发起者可见' })
    }
  }
}
function runScript(name, ...args) {
  const root = process.env.CAMPUS_PROJECT_ROOT ?? project
  execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(root, 'scripts', name), ...args],
    { cwd: root, stdio: 'inherit', windowsHide: true, timeout: 90000 })
}

async function prepare() {
  const owner = await account('取消验收发起者'), member = await account('原成功退出待审者')
  const waiting = await account('候补验收者'), pending = await account('待审核验收者')
  const approval = await setupActivity(owner, 'Story 3.7 人工验收 · 待审参加关闭', 2)
  await registrations(owner, approval, [owner], pending)
  const waitlist = await setupActivity(owner, 'Story 3.7 人工验收 · 候补和退出申请关闭', 2)
  await registrations(owner, waitlist, [owner, member], waiting)
  await write(owner, waitlist.api + '/enrollment-mode', {
    expectedConfigVersion: '2', enrollmentMode: direct, reason: '准备旧候补',
  })
  const wait = (await get(owner, waitlist.api + '/participation-management')).summary
  const approve = (await get(owner, approval.api + '/participation-management')).summary
  assert.deepEqual(wait, { capacity: 2, confirmedCount: 2, pendingCount: 0, waitlistedCount: 1, availableSeats: 0 })
  assert.deepEqual(approve, { capacity: 2, confirmedCount: 1, pendingCount: 1, waitlistedCount: 0, availableSeats: 1 })
  assert.equal((await get(member, waitlist.api + '/my-participation')).currentExitRequest.state, 'PENDING')
  const accounts = [owner, member, waiting, pending].map(actor => '- ' + actor.nickname + '：`' + actor.username + '`')
  await writeFile(path.join(run, 'manual-accounts.md'), [
    '# Story 3.7 本机测试账号', '',
    '四个合成账号只用于独立测试库。登录地址为 ' + base + '/login。',
    '', '临时密码为 `' + password + '`。', '', ...accounts, '',
    '- 候补和退出申请样例：' + waitlist.management,
    '- 待审参加样例：' + approval.management, '',
  ].join('\n'))
  console.log(JSON.stringify({ waitlistId: waitlist.id, approvalId: approval.id, waitlist: wait, approval: approve }))
}

async function verify() {
  const owner = await account('取消浏览器发起者'), member = await account('原成功者')
  const candidate = await account('旧候补者'), guest = await openActor()
  const open = await setupActivity(owner, 'Story 3.7 浏览器验证 · 未取消', 1)
  const subject = await setupActivity(owner, 'Story 3.7 浏览器验证 · 取消', 2)
  const { id, api, detail, management } = subject
  activityId = id
  await registrations(owner, subject, [owner, member], candidate)
  await write(owner, api + '/enrollment-mode', { expectedConfigVersion: '2', enrollmentMode: direct, reason: '准备候补' })

  await owner.page.goto(management)
  await button(owner.page, '退出申请').click()
  await seen(owner.page, '退出待审核，仍报名成功')
  await button(owner.page, '取消活动').click()
  await button(owner.page, '确认取消活动').click()
  await seen(owner.page, '请填写取消原因。')
  await owner.page.locator(reasonInput).fill('<em>场地临时停用</em>')
  await write(owner, api + '/info', { expectedConfigVersion: '3', location: '原场地', reason: '并发更新' }, 'PATCH')
  const rejected = owner.page.waitForResponse(response => response.url().endsWith('/cancel'))
  await button(owner.page, '确认取消活动').click()
  assert.equal((await rejected).status(), 409)
  await owner.page.getByRole('alert').waitFor()
  assert.equal(await owner.page.locator(reasonInput).inputValue(), '<em>场地临时停用</em>')
  await owner.page.screenshot({ path: path.join(run, 'cancel-confirmation.png') })
  await button(owner.page, '确认取消活动').click()
  const feedback = owner.page.getByRole('status').filter({ hasText: '活动已取消，通知已发给变更前的成功名单' })
  await feedback.waitFor()
  assert.equal(await feedback.evaluate(element => element === document.activeElement), true)
  await owner.page.getByRole('region', { name: '取消活动' }).waitFor({ state: 'detached' })
  await seen(owner.page, '因活动取消关闭')
  assert.equal(await button(owner.page, '通过退出').count(), 0)
  await button(owner.page, '历史成功名单（2）').click()
  await seen(owner.page, '历史报名成功')
  assert.equal(await owner.page.locator('[data-summary="available"]').count(), 0)
  await button(owner.page, '查看取消记录').click()
  await seen(owner.page, '<em>场地临时停用</em>')
  assert.equal(await button(owner.page, '确认取消活动').count(), 0)
  cases.push('取消需确认和原因，真实 409 保留输入，成功收起并聚焦提示，退出申请页刷新为只读历史。')

  await guest.page.goto(base + '/activities')
  await guest.page.locator('.activity-card[href="/activities/' + id + '"]').waitFor()
  const links = await guest.page.locator('.activity-card').evaluateAll(cards =>
    cards.map(card => [card.getAttribute('href'), card.querySelector('.status-badge').textContent.trim()]))
  const cancelledIndex = links.findIndex(([, stage]) => stage === '活动已取消')
  assert.ok(cancelledIndex >= 0 && links.slice(cancelledIndex).every(([, stage]) => stage === '活动已取消'))
  assert.ok(links.findIndex(([href]) => href === '/activities/' + open.id) < cancelledIndex)
  await guest.page.locator('.activity-card[href="/activities/' + id + '"]').click()
  await seen(guest.page, '<em>场地临时停用</em>')
  assert.ok(guest.page.url().endsWith('/activities/' + id))
  assert.equal(await guest.page.locator('.activity-main em').count(), 0)
  assert.equal(await guest.page.getByText('剩余名额', { exact: true }).count(), 0)
  assert.equal(await guest.page.getByText('验证用退出理由', { exact: false }).count(), 0)
  assert.equal(await guest.page.getByRole('link', { name: '登录后报名' }).count(), 0)
  await guest.page.screenshot({ path: path.join(run, 'cancelled-public.png') })

  await candidate.page.goto(detail)
  await seen(candidate.page, '因活动取消关闭')
  assert.equal(await button(candidate.page, '撤回参加申请').count(), 0)
  await candidate.page.goto(base + '/my/participations')
  await button(candidate.page, '查看报名历史').click()
  await seen(candidate.page, '因活动取消关闭')
  assert.equal((await get(candidate, inbox)).unreadCount, 0)
  await member.page.goto(base + '/my/notifications')
  await seen(member.page, '活动已取消')
  await button(member.page, '标记已读').first().click()
  await seen(member.page, '2 条未读')
  await member.page.getByRole('link', { name: '查看活动 #' + id }).first().click()
  await seen(member.page, '历史报名成功，活动已取消。')
  assert.equal(await button(member.page, '提交退出申请').count(), 0)
  const original = (await get(owner, api + '/participation-management'))
  const memberHistory = await get(member, api + '/my-participation/history')
  const memberInbox = await get(member, inbox)
  const history = await get(owner, api + '/changes')
  cases.push('活动广场全局沉底，公开原链接只显示取消事实，原成功仍有历史，候补无资格且无取消通知。')

  runScript('app.ps1', '-Action', 'Stop', '-Port', port)
  runScript('mysql.ps1', '-Action', 'Stop')
  runScript('mysql.ps1', '-Action', 'Start')
  runScript('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await owner.context.request.get(base + inbox)).status(), 401)
  await login(owner)
  await login(member)
  const after = await get(owner, api + '/participation-management')
  for (const field of ['summary', 'applications', 'roster']) assert.deepEqual(after[field], original[field])
  assert.deepEqual(await get(member, api + '/my-participation/history'), memberHistory)
  assert.deepEqual(await get(member, inbox), memberInbox)
  assert.deepEqual(await get(owner, api + '/changes'), history)
  const sorted = (await get(guest, '/api/activities')).items
  assert.ok(sorted.findIndex(item => item.activityId === open.id) < sorted.findIndex(item => item.activityId === id))
  assert.deepEqual(errors, [])
  cases.push('应用和 MySQL 正常重启后，取消原因、历史、排序和通知已读状态保持。')
}

try {
  if (prepareOnly) await prepare()
  else await verify()
} catch (error) {
  failure = error.stack
  throw error
} finally {
  if (!prepareOnly) await writeFile(path.join(run, 'browser-results.json'), JSON.stringify({
    checkedAt: new Date().toISOString(), database: 'campus_event_test', browser: 'Microsoft Edge', activityId, cases, errors, failure,
  }, null, 2))
  for (const context of contexts) await context.close()
  await launcher.close()
}
if (!prepareOnly) console.log('PASS: Story 3.7 浏览器与正常重启')
