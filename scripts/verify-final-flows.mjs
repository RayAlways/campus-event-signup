// Derived from docs/verification/final-evidence-2026-12-11/verify-cumulative.source.mjs; only environment/output/port setup differs.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { openSync, closeSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import path from 'node:path'
const project = process.env.CAMPUS_PROJECT_ROOT
assert.ok(project, '请先执行 scripts/dev-env.ps1')
const run = path.join(project, '.local/run/final-flows-' + new Date().toISOString().replace(/[:.]/g, '-') + '-' + crypto.randomUUID().slice(0, 8))
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081'
assert.ok(/^\d+$/.test(port) && Number(port) >= 1024 && Number(port) <= 65535, '非法测试端口')
await mkdir(run, { recursive: true })
console.log('EVIDENCE_RUN_DIR=' + run)
const require = createRequire(path.join(project, 'frontend/package.json'))
const { chromium } = require('playwright-core')
const base = 'http://127.0.0.1:' + port, review = 'APPROVAL_REQUIRED', direct = 'FIRST_COME_FIRST_SERVED'
const inbox = '/api/my/notifications', password = crypto.randomUUID()
const cases = [], errors = [], actors = []
let browser, failure, subject
const button = (p, name) => p.getByRole('button', { name, exact: true })
const seen = (p, value) => p.getByText(value, { exact: true }).first().waitFor()
const iso = offset => new Date(Date.now() + offset).toISOString()
const beijing = utc => new Date(Date.parse(utc) + 28800000).toISOString().slice(0, 23)
async function data(response) {
  const payload = await response.json()
  assert.ok(response.ok(), `HTTP ${response.status()} ${new URL(response.url()).pathname}: ${JSON.stringify(payload.error)}`)
  return payload.data
}
const get = (a, url) => a.context.request.get(base + url).then(data)
async function raw(a, url, body, method = 'POST', key = crypto.randomUUID()) {
  const csrf = await get(a, '/api/auth/csrf')
  return a.context.request.fetch(base + url, { method, data: body,
    headers: { [csrf.headerName]: csrf.token, 'Idempotency-Key': key } })
}
const write = (a, url, body, method = 'POST') => raw(a, url, body, method).then(data)
async function login(a) {
  await a.page.goto(base + '/login')
  await a.page.locator('#username').fill(a.username)
  await a.page.locator('#password').fill(password)
  await button(a.page, '登录').click()
  await a.page.locator('[data-session-user]').waitFor()
}
async function account(nickname) {
  const context = await browser.newContext({ viewport: { width: 1440, height: 1000 } })
  const a = { context, page: await context.newPage(), username: 'check_' + crypto.randomUUID().replaceAll('-', '').slice(0, 14) }
  actors.push(a)
  a.page.on('pageerror', e => errors.push(e.message))
  await write(a, '/api/auth/register', { username: a.username, nickname, password })
  await login(a)
  return a
}
async function publish(owner, title, mode = review, capacity = 2) {
  const draft = await write(owner, '/api/activities/drafts', {
    title, description: '独立测试库合成功能检查', location: '图书馆报告厅', capacity,
    enrollmentMode: mode, exitPolicy: review, registrationOpensAt: iso(-60000),
    registrationClosesAt: iso(86400000), startsAt: iso(172800000), endsAt: iso(180000000),
  })
  const api = '/api/activities/' + draft.activityId
  await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion })
  return { id: draft.activityId, api, detail: base + '/activities/' + draft.activityId,
    management: base + '/activities/' + draft.activityId + '/participation-management' }
}
async function current(a, activity = subject) { return get(a, activity.api + '/my-participation') }
async function edit(a, kind, opener, fields, saver, endpoint, method = 'POST') {
  const page = a.page
  await button(page, opener).click()
  for (const [name, value] of Object.entries(fields)) {
    const control = page.locator('#activity-' + kind + '-' + name)
    if (['exitPolicy', 'enrollmentMode'].includes(name)) await control.selectOption(value)
    else await control.fill(value)
  }
  const response = page.waitForResponse(r => r.request().method() === method && new URL(r.url()).pathname === subject.api + endpoint)
  await button(page, saver).click()
  const result = await data(await response)
  assert.equal(result.changed, true)
  if (kind === 'info') {
    await seen(page, '活动信息已更新，通知已发给变更前的成功名单。')
    await button(page, '收起编辑').click()
  } else await page.getByRole('region', { name: kind === 'announcement' ? '编辑活动公告' : opener }).waitFor({ state: 'detached' })
  return result
}
function restart(name, args) {
  const fd = openSync(path.join(run, 'restart-' + name + '-' + Date.now() + '.txt'), 'w')
  try { execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(project, 'scripts', name + '.ps1'), ...args],
    { cwd: project, stdio: ['ignore', fd, fd], windowsHide: true, timeout: 90000 }) }
  finally { closeSync(fd) }
}
function pass(message) { cases.push(message); console.log('PASS: ' + message) }
try {
  assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)
  browser = await chromium.launch({ executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', headless: true })
  const owner = await account('检查发起者'), member = await account('已成功且退出待审'), first = await account('队首'), next = await account('第二位'), last = await account('第三位')
  const guest = { context: await browser.newContext(), page: null }
  subject = await publish(owner, 'Epic 3 本机联动检查 2026-12-11')
  const api = subject.api
  for (const a of [owner, member, first, next, last]) {
    const { attempt } = await write(a, api + '/registrations', { expectedEnrollmentMode: review })
    if (a === owner || a === member) await write(owner, api + '/registrations/' + attempt.attemptId + '/approve', { expectedVersion: attempt.version })
  }
  let m = await current(member)
  await write(member, api + '/registrations/' + m.currentAttempt.attemptId + '/exit-requests', { expectedVersion: m.currentAttempt.version, reason: '合成退出理由' })
  const oldPending = (await current(first)).currentAttempt
  await owner.page.goto(subject.management)
  const firstEdit = await edit(owner, 'info', '编辑活动信息', { title: '已更新 · Epic 3 联动检查', location: '第二教学楼', reason: '<em>场地更正</em>' }, '保存活动信息', '/info', 'PATCH')
  assert.equal((await get(owner, api + '/changes')).items.length, 1)
  assert.equal((await get(member, inbox)).unreadCount, 1)
  assert.equal((await get(first, inbox)).unreadCount, 0)
  await owner.page.screenshot({ path: path.join(run, 'management.png'), fullPage: true })
  pass('3.1 普通信息修改，原成功名单通知，待审不收通知，纯文本说明')

  await owner.page.goto(subject.detail)
  await edit(owner, 'announcement', '发布公告', { body: '<strong>第一版公告</strong>', reason: '发布集合安排' }, '保存公告', '/announcement', 'PUT')
  await edit(owner, 'announcement', '更新公告', { body: '<strong>第二版公告</strong>', reason: '更新集合安排' }, '保存公告', '/announcement', 'PUT')
  const announced = await get(guest, api)
  assert.equal(announced.announcement.announcementVersion, '2')
  assert.equal((await get(owner, api + '/changes')).items.filter(c => c.type.startsWith('ANNOUNCEMENT_')).length, 2)
  await seen(owner.page, '<strong>第二版公告</strong>')
  assert.equal(await owner.page.locator('.activity-main strong').count(), 0)
  pass('3.2 公告首发、更新、双版本及不可变历史')

  await owner.page.goto(subject.management)
  const newStart = iso(176400000)
  await edit(owner, 'schedule', '调整活动时间', { startsAt: beijing(newStart), endsAt: '', reason: '调整开始并移除结束安排' }, '保存活动时间', '/schedule', 'PATCH')
  const moved = await get(guest, api)
  assert.equal(Date.parse(moved.startsAt), Date.parse(newStart))
  assert.equal(moved.endsAt, null)
  pass('3.3 改期与显式清空可选结束时间，未变报名时间保留')

  await edit(owner, 'exitPolicy', '修改退出策略', { exitPolicy: 'FREE', reason: '允许直接退出' }, '保存退出策略', '/exit-policy')
  assert.equal((await current(member)).currentExitRequest.state, 'PENDING')
  pass('3.4 切换自由退出，旧待审退出请求保持')
  await edit(owner, 'enrollmentMode', '切换报名模式', { enrollmentMode: direct, reason: '按原顺序处理' }, '保存报名模式', '/enrollment-mode')
  let queue = await get(owner, api + '/participation-management')
  assert.equal(queue.summary.waitlistedCount, 3)
  const queued = queue.applications.filter(a => a.isCurrent && a.state === 'WAITLISTED')
  assert.deepEqual(queued.map(a => a.username), [first.username, next.username, last.username])
  assert.equal((await current(first)).currentAttempt.applicationSeq, oldPending.applicationSeq)
  await edit(owner, 'enrollmentMode', '切换报名模式', { enrollmentMode: review, reason: '返回审核' }, '保存报名模式', '/enrollment-mode')
  assert.equal((await current(first)).currentAttempt.state, 'PENDING')
  await edit(owner, 'enrollmentMode', '切换报名模式', { enrollmentMode: direct, reason: '恢复原序候补' }, '保存报名模式', '/enrollment-mode')
  pass('3.5 报名模式双向切换，原时间/序号/顺序保持')

  await edit(owner, 'capacity', '调整活动容量', { capacity: '3', reason: '扩容优先补录队首' }, '保存活动容量', '/capacity')
  assert.equal((await current(first)).currentAttempt.state, 'CONFIRMED')
  assert.equal((await current(next)).currentAttempt.state, 'WAITLISTED')
  assert.equal((await get(first, inbox)).unreadCount, 0)
  await button(owner.page, '调整活动容量').click()
  await owner.page.locator('#activity-capacity-capacity').fill('2')
  await owner.page.locator('#activity-capacity-reason').fill('失败时保留输入')
  const denied = owner.page.waitForResponse(r => r.url().endsWith('/capacity'))
  await button(owner.page, '保存活动容量').click()
  assert.equal((await denied).status(), 409)
  await seen(owner.page, '活动容量不能小于当前成功人数')
  assert.equal(await owner.page.locator('#activity-capacity-reason').inputValue(), '失败时保留输入')
  await button(owner.page, '收起编辑').click()
  pass('3.6 扩容按序补录，新补录者不追收本次通知；拒绝缩到占用数以下并保留输入')

  await member.page.goto(subject.detail)
  await button(member.page, '退出活动').click()
  await button(member.page, '确认退出活动').click()
  await seen(member.page, '已退出活动')
  const exited = await current(member)
  assert.equal(exited.latestAttempt.state, 'EXITED')
  assert.equal(exited.currentExitRequest, null)
  assert.equal((await current(next)).currentAttempt.state, 'CONFIRMED')
  assert.equal((await current(last)).currentAttempt.state, 'WAITLISTED')
  assert.equal((await get(guest, api)).confirmedCount, 3)
  pass('旧待审退出者直接退出只释放一次，自动补录第二位，第三位继续候补')

  await owner.page.goto(base + '/my/notifications')
  const noticesBefore = await get(owner, inbox)
  assert.ok(noticesBefore.unreadCount >= 7)
  const marked = owner.page.waitForResponse(r => r.request().method() === 'POST' && r.url().endsWith('/read'))
  await button(owner.page, '标记已读').first().click()
  await data(await marked)
  await seen(owner.page, (noticesBefore.unreadCount - 1) + ' 条未读')
  let read = await get(owner, inbox)
  assert.equal(read.unreadCount, noticesBefore.unreadCount - 1)
  const notification = read.items[0]
  assert.ok(notification.readAt)
  assert.equal((await raw(last, inbox + '/' + notification.notificationId + '/read')).status(), 403)
  await owner.page.screenshot({ path: path.join(run, 'notifications.png'), fullPage: true })
  pass('通知直达、显示与显式已读；他人不能标记，未读数准确')

  const reapply = await publish(owner, '撤回重报回归', review, 1)
  const pending = (await write(last, reapply.api + '/registrations', { expectedEnrollmentMode: review })).attempt
  await write(last, reapply.api + '/registrations/' + pending.attemptId + '/withdraw', { expectedVersion: pending.version })
  const again = (await write(last, reapply.api + '/registrations', { expectedEnrollmentMode: review, expectedPreviousAttemptId: pending.attemptId })).attempt
  assert.notEqual(again.attemptId, pending.attemptId)
  const attempts = (await get(last, reapply.api + '/my-participation/history')).items
  assert.equal(attempts.length, 2)
  pass('Epic 2 回归：撤回后真实重报，新 attempt 和多轮本人历史')
  const race = await publish(owner, '末席并发检查', direct, 1)
  const responses = await Promise.all([first, next].map(a => raw(a, race.api + '/registrations', { expectedEnrollmentMode: direct })))
  assert.deepEqual(responses.map(r => r.status()).sort(), [201, 409])
  assert.equal((await get(guest, race.api)).confirmedCount, 1)
  pass('两个真实并发请求争抢末席，仅一人成功')

  const beforeCancelNotices = new Map()
  for (const a of [owner, first, next, last, member]) beforeCancelNotices.set(a, (await get(a, inbox)).items.length)
  await owner.page.goto(subject.management)
  await edit(owner, 'cancel', '取消活动', { reason: '<em>场地停用，取消活动</em>' }, '确认取消活动', '/cancel')
  await seen(owner.page, '活动已取消。报名、退出及相关历史仍可查看。')
  const cancelled = await get(guest, api)
  assert.equal(cancelled.status, 'CANCELLED')
  assert.equal(cancelled.availableSeats, null)
  for (const a of [owner, first, next]) {
    const mine = await current(a)
    assert.equal(mine.hasParticipation, false)
    assert.equal(mine.currentAttempt.state, 'CONFIRMED')
    assert.equal((await get(a, inbox)).items.length, beforeCancelNotices.get(a) + 1)
  }
  const closed = await current(last)
  assert.equal(closed.currentAttempt, null)
  assert.equal(closed.latestAttempt.state, 'CLOSED_ACTIVITY_CANCELLED')
  for (const a of [last, member]) assert.equal((await get(a, inbox)).items.length, beforeCancelNotices.get(a))
  assert.equal((await raw(owner, api + '/capacity', { expectedConfigVersion: cancelled.configVersion, capacity: 4, reason: '取消后写入应拒绝' })).status(), 409)
  const listing = (await get(guest, '/api/activities')).items
  const cancelledIndex = listing.findIndex(a => a.status === 'CANCELLED')
  assert.ok(cancelledIndex >= 0 && listing.slice(cancelledIndex).every(a => a.status === 'CANCELLED'))
  await last.page.goto(subject.detail)
  await seen(last.page, '因活动取消关闭')
  await last.page.screenshot({ path: path.join(run, 'cancelled-detail.png'), fullPage: true })
  pass('3.7 取消保留成功历史、关闭候补、通知准确、禁止新写入，公开列表全局沉底')

  const before = { activity: await get(guest, api), changes: await get(owner, api + '/changes'), notices: await get(owner, inbox),
    management: await get(owner, api + '/participation-management'), history: await get(last, reapply.api + '/my-participation/history') }
  restart('app', ['-Action', 'Stop', '-Port', port])
  restart('mysql', ['-Action', 'Stop'])
  restart('mysql', ['-Action', 'Start'])
  restart('app', ['-Action', 'Start', '-Port', port, '-TestDatabase'])
  assert.equal((await owner.context.request.get(base + inbox)).status(), 401)
  for (const a of [owner, last]) await login(a)
  const afterActivity = await get(guest, api)
  for (const key of Object.keys(before.activity).filter(k => k !== 'serverTime')) assert.deepEqual(afterActivity[key], before.activity[key])
  assert.deepEqual(await get(owner, api + '/changes'), before.changes)
  assert.deepEqual(await get(owner, inbox), before.notices)
  const afterManagement = await get(owner, api + '/participation-management')
  for (const key of ['summary', 'applications', 'roster']) assert.deepEqual(afterManagement[key], before.management[key])
  assert.deepEqual(await get(last, reapply.api + '/my-participation/history'), before.history)
  assert.equal((await guest.context.request.get(base + '/api/not-an-endpoint')).status(), 404)
  for (const route of ['/activities', '/my/notifications', '/my/participations', '/activities/' + subject.id, '/activities/' + subject.id + '/participation-management']) assert.equal((await guest.context.request.get(base + route)).status(), 200)
  assert.deepEqual(errors, [])
  pass('正常重启应用和 MySQL 后状态/公告/七类变更/名单/重报历史/通知已读保持，直达路由与 API 404 正常')
  await guest.context.close()
} catch (e) { failure = e.stack; console.error(e.stack); process.exitCode = 1 }
finally {
  await writeFile(path.join(run, 'browser-results.json'), JSON.stringify({ checkedAt: new Date().toISOString(), database: 'campus_event_test', activityId: subject?.id, cases, errors, failure }, null, 2))
  for (const a of actors) { if (failure) await a.page.screenshot({ path: path.join(run, 'failure-' + actors.indexOf(a) + '.png'), fullPage: true }).catch(() => {}); await a.context.close() }
  await browser?.close()
}
