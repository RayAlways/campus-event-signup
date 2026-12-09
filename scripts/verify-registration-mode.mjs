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
const run = path.join(project, '.local/run/story-3-5')
const inbox = '/api/my/notifications'
const review = 'APPROVAL_REQUIRED', direct = 'FIRST_COME_FIRST_SERVED'
const password = 'story-35-browser-test-password'
const waiting = '候补中，尚未报名成功'
const modeInput = '#activity-enrollmentMode-enrollmentMode'
const reasonInput = '#activity-enrollmentMode-reason'
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)

const launcher = await chromium.launchPersistentContext(path.join(project, '.local/tmp/story-35-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const contexts = [], errors = [], cases = []
let failure
const button = (page, name) => page.getByRole('button', { name, exact: true })
const seen = (page, message) => page.getByText(message, { exact: true }).first().waitFor()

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
async function openBrowser() {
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
async function account() {
  const actor = await openBrowser()
  actor.username = 'mode_' + crypto.randomUUID().replaceAll('-', '').slice(0, 16)
  await write(actor, '/api/auth/register', { username: actor.username, nickname: '报名模式验证账号', password })
  await login(actor)
  return actor
}
async function openEditor(page, mode, reason) {
  await button(page, '切换报名模式').click()
  await page.locator(modeInput).selectOption(mode)
  await page.locator(reasonInput).fill(reason)
}
async function save(page, mode, reason, message = '报名模式已切换') {
  await openEditor(page, mode, reason)
  await button(page, '保存报名模式').click()
  const feedback = page.getByRole('status').filter({ hasText: message })
  await feedback.waitFor()
  await page.getByRole('region', { name: '切换报名模式' }).waitFor({ state: 'detached' })
  assert.equal(await feedback.evaluate(element => document.activeElement === element), true)
}
async function toolbar(page) {
  const rectangles = await page.locator('.management-toolbar button').evaluateAll(items => items.map(item => {
    const { x, y, width, height } = item.getBoundingClientRect()
    return { x, y, width, height }
  }))
  assert.equal(rectangles.length, 5)
  const first = rectangles[0]
  const gaps = rectangles.slice(1).map((item, i) => item.x - rectangles[i].x - rectangles[i].width)
  assert.ok(rectangles.every(item => item.width === first.width && item.height === first.height && item.y === first.y))
  assert.ok(gaps[0] > 0 && gaps.every(gap => gap === gaps[0]))
}
function runScript(name, ...args) {
  const scriptRoot = process.env.CAMPUS_PROJECT_ROOT ?? project
  execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(scriptRoot, 'scripts', name), ...args],
    { cwd: scriptRoot, stdio: 'inherit', windowsHide: true, timeout: 90000 })
}

try {
  const owner = await account(), head = await account(), next = await account(), withdrawing = await account()
  const guest = await openBrowser()
  const now = Date.now()
  const draft = await write(owner, '/api/activities/drafts', {
    title: 'Story 3.5 浏览器验证活动', description: '候补测试', location: '校园',
    capacity: 1, enrollmentMode: review, exitPolicy: 'FREE',
    registrationOpensAt: new Date(now - 60000).toISOString(),
    registrationClosesAt: new Date(now + 3600000).toISOString(), startsAt: new Date(now + 7200000).toISOString(),
  })
  const id = draft.activityId, api = '/api/activities/' + id, detail = base + '/activities/' + id
  const managed = api + '/participation-management', management = detail + '/participation-management'
  const mine = api + '/my-participation'
  const candidateRows = '.application-table tbody tr'
  await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion })
  const occupied = (await write(owner, api + '/registrations', { expectedEnrollmentMode: review })).attempt
  await write(owner, api + '/registrations/' + occupied.attemptId + '/approve', { expectedVersion: occupied.version })
  for (const applicant of [head, next, withdrawing]) {
    await applicant.page.goto(detail)
    await button(applicant.page, '提交参加申请').click()
    await seen(applicant.page, '待审核，尚未报名成功')
  }
  const originals = await Promise.all([head, next, withdrawing].map(actor => get(actor, mine)))

  await owner.page.goto(management)
  await button(owner.page, '切换报名模式').waitFor()
  await toolbar(owner.page)
  await save(owner.page, direct, '<em>按原顺序候补</em>')
  await button(owner.page, '候补名单（3）').click()
  assert.deepEqual(await owner.page.locator(candidateRows + ' td:first-child').allTextContents(),
    [head.username, next.username, withdrawing.username])
  await owner.page.screenshot({ path: path.join(run, 'owner-queue.png') })
  await head.page.reload()
  await seen(head.page, waiting)
  await button(head.page, '撤回参加申请').waitFor()
  await head.page.screenshot({ path: path.join(run, 'my-waitlist.png') })
  assert.equal((await get(head, mine)).currentAttempt.applicationSeq, originals[0].currentAttempt.applicationSeq)
  assert.equal((await get(head, inbox)).unreadCount, 0)
  assert.equal((await guest.context.request.get(base + managed)).status(), 401)
  cases.push('等宽等高的管理入口，按原序的私人候补列表，本人可撤回，原成功者保留席位')

  const stale = await openPage(owner.context)
  await stale.goto(management)
  await openEditor(stale, review, '旧页说明保留')
  await save(owner.page, review, '恢复人工审核')
  const staleResponse = stale.waitForResponse(response => response.url().endsWith('/enrollment-mode'))
  await button(stale, '保存报名模式').click()
  assert.equal((await staleResponse).status(), 409)
  await stale.getByRole('alert').waitFor()
  assert.equal(await stale.locator(reasonInput).inputValue(), '旧页说明保留')
  assert.equal(await stale.locator(modeInput).inputValue(), review)
  await stale.close()
  await head.page.reload()
  await seen(head.page, '待审核，尚未报名成功')
  await save(owner.page, direct, '再次按原序迁移')
  await button(owner.page, '切换报名模式').click()
  await seen(owner.page, '<em>按原顺序候补</em>')
  assert.equal(await owner.page.locator(modeInput).inputValue(), direct)
  assert.equal(await owner.page.locator(reasonInput).inputValue(), '')
  await button(owner.page, '收起编辑').click()
  await save(owner.page, direct, '同一模式复核', '没有变更。')
  cases.push('模式可往返切换，保存收起并聚焦提示，重开带当前值，真实 409 保留输入')

  await withdrawing.page.reload()
  await seen(withdrawing.page, waiting)
  await button(withdrawing.page, '撤回参加申请').click()
  await seen(withdrawing.page, '参加申请已撤回')
  await owner.page.goto(detail)
  await button(owner.page, '退出活动').click()
  await button(owner.page, '确认退出活动').click()
  await seen(owner.page, '已退出活动')
  await head.page.reload()
  await seen(head.page, '报名成功')
  const afterHead = await get(head, mine), afterNext = await get(next, mine)
  assert.equal(afterHead.currentAttempt.state, 'CONFIRMED')
  assert.equal(afterHead.currentAttempt.attemptId, originals[0].currentAttempt.attemptId)
  assert.equal(afterNext.currentAttempt.state, 'WAITLISTED')
  assert.equal(afterNext.currentAttempt.attemptId, originals[1].currentAttempt.attemptId)
  assert.equal((await get(guest, api)).availableSeats, 0)
  assert.equal((await get(head, inbox)).unreadCount, 0)
  await owner.page.goto(base + '/my/notifications')
  await seen(owner.page, '3 条未读')
  await button(owner.page, '标记已读').first().click()
  await seen(owner.page, '2 条未读')
  const notifications = await get(owner, inbox), history = await get(owner, api + '/changes')
  assert.equal(history.items.length, 3)
  assert.ok(notifications.items[0].readAt)
  assert.equal(notifications.items[1].readAt, null)
  const beforeRestart = (await get(owner, managed)).applications
  cases.push('第三位撤回，成功者直退只补录队首，其余继续候补，通知归属及已读正确')

  runScript('app.ps1', '-Action', 'Stop', '-Port', port)
  runScript('mysql.ps1', '-Action', 'Stop')
  runScript('mysql.ps1', '-Action', 'Start')
  runScript('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await owner.context.request.get(base + inbox)).status(), 401)
  await login(owner)
  await login(head)
  await login(next)
  assert.equal((await get(guest, api)).enrollmentMode, direct)
  assert.deepEqual(await get(head, mine), afterHead)
  assert.deepEqual(await get(next, mine), afterNext)
  assert.deepEqual((await get(owner, managed)).applications, beforeRestart)
  assert.deepEqual(await get(owner, api + '/changes'), history)
  assert.deepEqual(await get(owner, inbox), notifications)
  assert.deepEqual(errors, [])
  cases.push('应用与 MySQL 正常重启后模式、报名状态、原队列顺序、变更及通知状态保持')
  console.log('PASS: Story 3.5 浏览器与正常重启')
} catch (error) {
  failure = String(error?.stack ?? error)
  console.error(failure)
  process.exitCode = 1
} finally {
  await writeFile(path.join(run, 'browser-results.json'), JSON.stringify({
    checkedAt: new Date().toISOString(), database: 'campus_event_test', browser: 'Microsoft Edge', cases, errors, failure,
  }, null, 2))
  for (const context of contexts) await context.close()
  await launcher.close()
}
