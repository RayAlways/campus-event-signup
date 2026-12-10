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
const run = path.join(project, '.local/run/story-3-6')
const inbox = '/api/my/notifications'
const review = 'APPROVAL_REQUIRED', direct = 'FIRST_COME_FIRST_SERVED'
const password = crypto.randomUUID()
const waiting = '候补中，尚未报名成功'
const capacityInput = '#activity-capacity-capacity'
const reasonInput = '#activity-capacity-reason'
const cases = [], errors = [], contexts = []
let failure, activityId
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)

const launcher = await chromium.launchPersistentContext(path.join(project, '.local/tmp/story-36-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const button = (page, name) => page.getByRole('button', { name, exact: true })
const seen = (page, message) => page.getByText(message, { exact: true }).first().waitFor()
const summary = (page, field) => page.locator('[data-summary="' + field + '"]')

async function success(response) {
  assert.ok(response.ok(), 'HTTP ' + response.status() + ' ' + new URL(response.url()).pathname)
  return (await response.json()).data
}
const get = (actor, url) => actor.context.request.get(base + url).then(success)
async function write(actor, url, data) {
  const csrf = await get(actor, '/api/auth/csrf')
  return actor.context.request.post(base + url, {
    headers: { [csrf.headerName]: csrf.token, 'Idempotency-Key': crypto.randomUUID() }, data,
  }).then(success)
}
async function openPage(context) {
  const page = await context.newPage()
  page.on('pageerror', error => errors.push(error.message))
  return page
}
async function login(actor) {
  await actor.page.goto(base + '/login')
  await actor.page.locator('#username').fill(actor.username)
  await actor.page.locator('#password').fill(password)
  await button(actor.page, '登录').click()
  await actor.page.locator('[data-session-user]').waitFor()
}
async function account() {
  const context = await launcher.browser().newContext({ viewport: { width: 1440, height: 1000 } })
  contexts.push(context)
  const actor = { context, page: await openPage(context), username: 'capacity_' + crypto.randomUUID().replaceAll('-', '').slice(0, 16) }
  await write(actor, '/api/auth/register', { username: actor.username, nickname: '容量验证账号', password })
  await login(actor)
  return actor
}
async function edit(page, value, reason) {
  await button(page, '调整活动容量').click()
  await page.locator(capacityInput).fill(value)
  await page.locator(reasonInput).fill(reason)
}
async function save(page, message = '活动容量已调整') {
  await button(page, '保存活动容量').click()
  const feedback = page.getByRole('status').filter({ hasText: message })
  await feedback.waitFor()
  await page.getByRole('region', { name: '调整活动容量' }).waitFor({ state: 'detached' })
  assert.equal(await feedback.evaluate(element => document.activeElement === element), true)
}
function runScript(name, ...args) {
  const root = process.env.CAMPUS_PROJECT_ROOT ?? project
  execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(root, 'scripts', name), ...args],
    { cwd: root, stdio: 'inherit', windowsHide: true, timeout: 90000 })
}

try {
  const owner = await account(), member = await account()
  const first = await account(), next = await account(), last = await account()
  const now = Date.now()
  const draft = await write(owner, '/api/activities/drafts', {
    title: 'Story 3.6 浏览器验证活动', description: '容量与候补测试', location: '校园',
    capacity: 2, enrollmentMode: review, exitPolicy: review,
    registrationOpensAt: new Date(now - 60000).toISOString(),
    registrationClosesAt: new Date(now + 3600000).toISOString(), startsAt: new Date(now + 7200000).toISOString(),
  })
  activityId = draft.activityId
  const api = '/api/activities/' + activityId, detail = base + '/activities/' + activityId
  const managed = api + '/participation-management', management = detail + '/participation-management'
  const mine = api + '/my-participation'
  await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion })
  for (const actor of [owner, member, first, next, last]) {
    const { attempt } = await write(actor, api + '/registrations', { expectedEnrollmentMode: review })
    if (actor === owner || actor === member) {
      await write(owner, api + '/registrations/' + attempt.attemptId + '/approve', { expectedVersion: attempt.version })
    }
  }
  const memberAttempt = (await get(member, mine)).currentAttempt
  await write(member, api + '/registrations/' + memberAttempt.attemptId + '/exit-requests',
    { expectedVersion: memberAttempt.version, reason: '浏览器验证退出待审' })
  await write(owner, api + '/enrollment-mode', { expectedConfigVersion: '2', enrollmentMode: direct, reason: '准备原候补队列' })
  const firstBefore = (await get(first, mine)).currentAttempt
  await owner.page.goto(management)
  await button(owner.page, '调整活动容量').waitFor()
  const buttons = await owner.page.locator('.management-toolbar button').evaluateAll(elements =>
    elements.map(element => element.getBoundingClientRect().toJSON()))
  assert.equal(buttons.length, 6)
  assert.ok(buttons.every(element => element.width === buttons[0].width && element.height === buttons[0].height && element.y === buttons[0].y))
  const gaps = buttons.slice(1).map((element, index) => element.x - buttons[index].right)
  assert.ok(gaps[0] > 0 && gaps.every(gap => gap === gaps[0]))

  const stale = await openPage(owner.context)
  await stale.goto(management)
  await edit(stale, '2', '旧页的容量和说明')
  await edit(owner.page, '3', '<em>扩容补录队首</em>')
  await save(owner.page)
  await seen(owner.page, '候补名单（2）')
  assert.equal(await summary(owner.page, 'capacity').textContent(), '3')
  assert.equal(await summary(owner.page, 'confirmed').textContent(), '3')
  assert.equal(await summary(owner.page, 'available').textContent(), '0')
  const response = stale.waitForResponse(result => result.url().endsWith('/capacity'))
  await button(stale, '保存活动容量').click()
  assert.equal((await response).status(), 409)
  await stale.getByRole('alert').waitFor()
  assert.equal(await stale.locator(capacityInput).inputValue(), '2')
  assert.equal(await stale.locator(reasonInput).inputValue(), '旧页的容量和说明')
  await button(stale, '保存活动容量').click()
  await seen(stale, '活动容量不能小于当前成功人数')
  assert.equal(await stale.locator(capacityInput).inputValue(), '2')
  await stale.close()
  cases.push('管理入口等宽等高且同排。保存收起并聚焦提示，旧版本冲突和低于已占时保留输入。')

  await first.page.goto(detail)
  await seen(first.page, '报名成功')
  const promoted = (await get(first, mine)).currentAttempt
  assert.equal(promoted.attemptId, firstBefore.attemptId)
  assert.equal(promoted.applicationSeq, firstBefore.applicationSeq)
  assert.equal(promoted.submittedAt, firstBefore.submittedAt)
  await next.page.goto(detail)
  await seen(next.page, waiting)
  await member.page.goto(detail)
  await seen(member.page, '报名成功，退出待审核')
  await button(owner.page, '调整活动容量').click()
  await seen(owner.page, '原内容：2')
  await seen(owner.page, '更新后：3')
  await seen(owner.page, '<em>扩容补录队首</em>')
  assert.equal(await owner.page.locator(reasonInput).inputValue(), '')
  await owner.page.screenshot({ path: path.join(run, 'capacity-editor.png') })
  await owner.page.locator(reasonInput).fill('同值复核')
  await save(owner.page, '没有变更')
  await button(owner.page, '候补名单（2）').click()
  assert.deepEqual(await owner.page.locator('.application-table tbody tr td:first-child').allTextContents(), [next.username, last.username])
  await owner.page.screenshot({ path: path.join(run, 'capacity-queue.png') })
  assert.equal((await get(first, inbox)).unreadCount, 0)
  assert.equal((await get(member, inbox)).items[0].type, 'CAPACITY_UPDATED')

  await owner.page.goto(base + '/my/notifications')
  await seen(owner.page, '2 条未读')
  await button(owner.page, '标记已读').first().click()
  await seen(owner.page, '1 条未读')
  const notices = await get(owner, inbox)
  assert.ok(notices.items[0].readAt)
  assert.equal(notices.items[1].readAt, null)
  const history = await get(owner, api + '/changes')
  const records = await get(owner, managed)
  const waitingBeforeRestart = await get(next, mine)
  cases.push('新录入者沿用原申请，原成功者含退出待审者收到通知，旧队列及变更记录可查，同值保存无变更。')

  runScript('app.ps1', '-Action', 'Stop', '-Port', port)
  runScript('mysql.ps1', '-Action', 'Stop')
  runScript('mysql.ps1', '-Action', 'Start')
  runScript('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await owner.context.request.get(base + inbox)).status(), 401)
  for (const actor of [owner, member, first, next]) await login(actor)
  const after = await get(owner, managed)
  for (const field of ['summary', 'applications', 'roster']) assert.deepEqual(after[field], records[field])
  assert.deepEqual(await get(owner, inbox), notices)
  assert.deepEqual(await get(owner, api + '/changes'), history)
  assert.deepEqual(await get(next, mine), waitingBeforeRestart)
  assert.deepEqual((await get(first, mine)).currentAttempt, promoted)
  assert.equal((await get(member, mine)).currentExitRequest.state, 'PENDING')
  assert.equal((await get(owner, api)).availableSeats, 0)
  cases.push('正常重启应用和 MySQL，重新登录后容量、名额、成功名单、原队列、退出申请、变更及已读状态一致。')
  assert.deepEqual(errors, [])
} catch (error) {
  failure = error.stack
  throw error
} finally {
  await writeFile(path.join(run, 'browser-results.json'), JSON.stringify({
    checkedAt: new Date().toISOString(), database: 'campus_event_test', browser: 'Microsoft Edge', activityId, cases, errors, failure,
  }, null, 2))
  for (const context of contexts) await context.close()
  await launcher.close()
}
console.log('PASS: Story 3.6 浏览器与正常重启')
