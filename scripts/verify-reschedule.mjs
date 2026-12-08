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
const run = path.join(project, '.local/run/story-3-3-ui-follow-up')
const inbox = '/api/my/notifications'
const password = 'story-33-browser-test-password'
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)

const launcher = await chromium.launchPersistentContext(path.join(project, '.local/tmp/story-33-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const contexts = [], errors = [], cases = []
let failure
const button = (page, name) => page.getByRole('button', { name, exact: true })
const seen = (page, message) => page.getByText(message, { exact: true }).first().waitFor()

async function seeSaved(page, message) {
  const feedback = page.getByRole('status').filter({ hasText: message })
  await feedback.waitFor()
  await page.getByRole('region', { name: '调整活动时间' }).waitFor({ state: 'detached' })
  assert.equal(await feedback.evaluate(element => document.activeElement === element), true)
}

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

async function browser() {
  const context = await launcher.browser().newContext({ viewport: { width: 1440, height: 1000 } })
  contexts.push(context)
  const page = await context.newPage()
  page.on('pageerror', error => errors.push(error.message))
  return { context, page }
}

async function login(actor) {
  await actor.page.goto(base + '/login')
  await actor.page.locator('#username').fill(actor.username)
  await actor.page.locator('#password').fill(password)
  await button(actor.page, '登录').click()
  await actor.page.locator('[data-session-user]').waitFor()
}

async function account() {
  const actor = await browser()
  actor.username = 'sch_' + crypto.randomUUID().replaceAll('-', '').slice(0, 16)
  await write(actor, '/api/auth/register', { username: actor.username, nickname: '改期验收测试账号', password })
  await login(actor)
  return actor
}

function runScript(name, ...args) {
  const scriptRoot = process.env.CAMPUS_PROJECT_ROOT ?? project
  execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(scriptRoot, 'scripts', name), ...args],
    { cwd: scriptRoot, stdio: 'inherit', windowsHide: true, timeout: 90000 })
}

try {
  const owner = await account(), member = await account(), guest = await browser()
  const { page } = owner
  const origin = Date.now()
  const iso = offset => new Date(origin + offset).toISOString()
  const closing = iso(9000), opening = iso(-60_000), end = iso(3_600_000)
  const draft = await write(owner, '/api/activities/drafts', {
    title: 'Story 3.3 浏览器验证活动', description: '改期验证', location: '校园',
    capacity: 4, enrollmentMode: 'FIRST_COME_FIRST_SERVED', exitPolicy: 'FREE',
    registrationOpensAt: opening, registrationClosesAt: closing, startsAt: iso(1_800_000), endsAt: end,
  })
  const id = draft.activityId, api = '/api/activities/' + id, detail = base + '/activities/' + id
  await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion })
  await write(member, api + '/registrations', { expectedEnrollmentMode: 'FIRST_COME_FIRST_SERVED' })
  const before = await get(member, api + '/my-participation')

  for (let i = 0; (await get(guest, api)).registrationPhase !== 'CLOSED'; i++) {
    assert.ok(i < 60, '报名未在正常等待期间截止')
    await new Promise(resolve => setTimeout(resolve, 250))
  }
  await page.goto(detail)
  await page.getByRole('link', { name: '管理申请与名单' }).click()
  await button(page, '调整活动时间').click()
  const startInput = page.locator('#activity-schedule-startsAt'), endInput = page.getByLabel('活动结束', { exact: true })
  const reasonInput = page.locator('#activity-schedule-reason')
  await startInput.waitFor()
  assert.equal(await page.locator('#activity-schedule-registrationOpensAt').isDisabled(), true)
  assert.equal(await page.locator('#activity-schedule-registrationClosesAt').isDisabled(), true)
  const moved = iso(2_700_000)
  const beijing = value => new Date(Date.parse(value) + 8 * 3600000).toISOString().slice(0, 23)
  await startInput.fill(beijing(moved))
  await reasonInput.fill('<em>调整入场时间</em>')

  const sent = [], url = base + api + '/schedule'
  page.on('request', request => {
    if (request.method() === 'PATCH' && request.url() === url) {
      sent.push({ key: request.headers()['idempotency-key'], body: request.postData() })
    }
  })
  await page.route(url, async route => {
    assert.equal((await route.fetch()).status(), 200)
    await route.abort('failed')
  }, { times: 1 })
  await button(page, '保存活动时间').click()
  await button(page, '重试原编辑').waitFor()
  assert.equal(await reasonInput.inputValue(), '<em>调整入场时间</em>')
  await page.reload()
  await button(page, '调整活动时间').click()
  const retry = button(page, '重试原编辑')
  await retry.waitFor()
  await page.getByText('正在读取最新活动信息…', { exact: true }).waitFor({ state: 'hidden' })
  assert.equal(Date.parse(await startInput.inputValue() + '+08:00'), Date.parse(moved))
  assert.equal(await reasonInput.inputValue(), '<em>调整入场时间</em>')
  await page.route(base + api + '/changes', route => route.abort('failed'), { times: 1 })
  await retry.click()
  await seen(page, '无法读取最新活动信息与变更记录，请重试。')
  assert.equal(Date.parse(await startInput.inputValue() + '+08:00'), Date.parse(moved))
  assert.equal(await reasonInput.inputValue(), '<em>调整入场时间</em>')
  assert.equal(sent.length, 1)
  const replay = page.waitForResponse(response => response.url() === url && response.status() === 200)
  await retry.click()
  assert.equal((await replay).headers()['idempotency-replayed'], 'true')
  await seeSaved(page, '活动时间已调整，通知已发给变更前的成功名单。')
  assert.deepEqual(sent, [sent[0], sent[0]])
  const command = JSON.parse(sent[0].body)
  assert.deepEqual(Object.keys(command).sort(), ['expectedConfigVersion', 'reason', 'startsAt'])
  assert.equal(command.startsAt, moved)
  const updated = await get(guest, api)
  assert.equal(Date.parse(updated.startsAt), Date.parse(moved))
  assert.equal(Date.parse(updated.endsAt), Date.parse(end))
  assert.equal(updated.registrationPhase, 'CLOSED')
  const first = (await get(owner, api + '/changes')).items[0]
  assert.equal(Date.parse(first.after.admissionClosedAt), Date.parse(closing))
  assert.equal(first.before.admissionClosedAt, null)
  assert.deepEqual(await get(member, api + '/my-participation'), before)
  cases.push('自然截止后调整开始，旧边界锁定，结束时间缺省保留，原报名和关闭事实保持')
  cases.push('真实提交丢响应，失败预读阻止再次写入，刷新后原键及原载荷重放')

  await page.screenshot({ path: path.join(run, 'schedule-saved.png'), fullPage: true })
  const stale = await owner.context.newPage()
  stale.on('pageerror', error => errors.push(error.message))
  await stale.goto(page.url())
  await button(stale, '调整活动时间').click()
  const staleStart = stale.locator('#activity-schedule-startsAt')
  const staleReason = stale.locator('#activity-schedule-reason')
  const staleDraft = beijing(iso(2_850_000))
  await staleStart.fill(staleDraft)
  await staleReason.fill('保留未提交的改期说明')

  await button(page, '调整活动时间').click()
  await startInput.waitFor()
  assert.equal(Date.parse(await startInput.inputValue() + '+08:00'), Date.parse(moved))
  assert.equal(await reasonInput.inputValue(), '')
  await endInput.fill('')
  await reasonInput.fill('清除结束时间')
  await button(page, '保存活动时间').click()
  await seeSaved(page, '活动时间已调整，通知已发给变更前的成功名单。')
  assert.equal(JSON.parse(sent[2].body).endsAt, null)
  assert.equal((await get(guest, api)).endsAt, null)
  const conflict = stale.waitForResponse(response => response.url() === url && response.status() === 409)
  await button(stale, '保存活动时间').click()
  assert.equal((await conflict).status(), 409)
  await stale.getByRole('alert').filter({ hasText: '活动版本已变化' }).waitFor()
  await stale.getByText('正在读取最新活动信息…', { exact: true }).waitFor({ state: 'hidden' })
  assert.equal(Date.parse(await staleStart.inputValue() + '+08:00'), Date.parse(staleDraft + '+08:00'))
  assert.equal(await staleReason.inputValue(), '保留未提交的改期说明')
  await stale.screenshot({ path: path.join(run, 'schedule-conflict.png'), fullPage: true })
  await stale.close()

  await button(page, '调整活动时间').click()
  await page.getByRole('heading', { name: '活动时间已调整 · 版本 4' }).waitFor()
  assert.equal(await endInput.inputValue(), '')
  assert.equal(await reasonInput.inputValue(), '')
  await page.evaluate(() => window.scrollTo(0, 0))
  await page.screenshot({ path: path.join(run, 'schedule-editor.png'), fullPage: true })
  await reasonInput.fill('确认当前时间')
  await button(page, '保存活动时间').click()
  await seeSaved(page, '没有变更。')
  const history = await get(owner, api + '/changes')
  assert.equal(history.items.length, 2)
  assert.equal(Date.parse(history.items[0].after.admissionClosedAt), Date.parse(closing))
  await guest.page.goto(detail)
  await guest.page.getByRole('heading', { name: 'Story 3.3 浏览器验证活动' }).waitFor()
  assert.equal(await button(guest.page, '调整活动时间').count(), 0)

  await member.page.goto(base + '/my/notifications')
  await seen(member.page, '2 条未读')
  await seen(member.page, '<em>调整入场时间</em>')
  assert.equal(await member.page.locator('.participation-record em').count(), 0)
  await button(member.page, '标记已读').first().click()
  await seen(member.page, '1 条未读')
  await member.page.screenshot({ path: path.join(run, 'schedule-inbox.png') })
  const notifications = await get(member, inbox)
  assert.ok(notifications.items[0].readAt)
  assert.equal(notifications.items[1].readAt, null)
  cases.push('显式清空结束、无变化、匿名详情、纯文本通知及显式已读')
  cases.push('改期成功收起并聚焦提示，重开预填最新时间与空说明，真实 409 和未知结果均保留输入')

  runScript('app.ps1', '-Action', 'Stop', '-Port', port)
  runScript('mysql.ps1', '-Action', 'Stop')
  runScript('mysql.ps1', '-Action', 'Start')
  runScript('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await member.context.request.get(base + inbox)).status(), 401)
  await login(owner)
  await login(member)
  assert.deepEqual(await get(owner, api + '/changes'), history)
  assert.deepEqual(await get(member, inbox), notifications)
  assert.deepEqual(await get(member, api + '/my-participation'), before)
  const readAfterRestart = await get(guest, api)
  assert.equal(readAfterRestart.registrationPhase, 'CLOSED')
  assert.equal(Date.parse(readAfterRestart.startsAt), Date.parse(moved))
  assert.equal(readAfterRestart.endsAt, null)
  assert.deepEqual(errors, [])
  cases.push('正常重启后关闭事实、改期版本、报名、通知及已读状态保留')
  console.log('PASS: Story 3.3 浏览器及应用和 MySQL 正常重启')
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
