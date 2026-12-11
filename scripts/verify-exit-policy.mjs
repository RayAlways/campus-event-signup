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
const run = path.join(project, '.local/run/story-3-4')
const inbox = '/api/my/notifications'
const closed = '已直接退出，原退出申请关闭'
const password = 'story-34-browser-test-password'
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)

const launcher = await chromium.launchPersistentContext(path.join(project, '.local/tmp/story-34-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const contexts = [], errors = [], cases = []
let failure
const button = (page, name) => page.getByRole('button', { name, exact: true })
const seen = (page, message) => page.getByText(message, { exact: true }).first().waitFor()
const policySelect = '#activity-exitPolicy-exitPolicy'
const reasonInput = '#activity-exitPolicy-reason'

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
async function openBrowser() {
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
  const actor = await openBrowser()
  actor.username = 'pol_' + crypto.randomUUID().replaceAll('-', '').slice(0, 16)
  await write(actor, '/api/auth/register', { username: actor.username, nickname: '退出策略验证账号', password })
  await login(actor)
  return actor
}
async function edit(page, policy, reason) {
  await button(page, '修改退出策略').click()
  await page.locator(policySelect).selectOption(policy)
  await page.locator(reasonInput).fill(reason)
  await button(page, '保存退出策略').click()
}
async function seeSaved(page, message) {
  const feedback = page.getByRole('status').filter({ hasText: message })
  await feedback.waitFor()
  await page.getByRole('region', { name: '修改退出策略' }).waitFor({ state: 'detached' })
  assert.equal(await feedback.evaluate(element => document.activeElement === element), true)
}
function runScript(name, ...args) {
  const scriptRoot = process.env.CAMPUS_PROJECT_ROOT ?? project
  execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(scriptRoot, 'scripts', name), ...args],
    { cwd: scriptRoot, stdio: 'inherit', windowsHide: true, timeout: 90000 })
}

try {
  const owner = await account(), member = await account(), guest = await openBrowser()
  const now = Date.now()
  const draft = await write(owner, '/api/activities/drafts', {
    title: 'Story 3.4 浏览器验证活动', description: '退出策略验证', location: '校园',
    capacity: 2, enrollmentMode: 'FIRST_COME_FIRST_SERVED', exitPolicy: 'APPROVAL_REQUIRED',
    registrationOpensAt: new Date(now - 60000).toISOString(),
    registrationClosesAt: new Date(now + 3600000).toISOString(), startsAt: new Date(now + 7200000).toISOString(),
  })
  const id = draft.activityId, api = '/api/activities/' + id, detail = base + '/activities/' + id
  await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion })
  await member.page.goto(detail)
  await button(member.page, '报名参加').click()
  await member.page.getByLabel('退出理由（必填，仅本人和发起者可见）').fill('浏览器测试专用理由')
  await button(member.page, '提交退出申请').click()
  await seen(member.page, '报名成功，退出待审核')
  const pending = (await get(member, api + '/my-participation')).currentExitRequest

  await owner.page.goto(detail)
  await owner.page.getByRole('link', { name: '管理申请与名单', exact: true }).click()
  await owner.page.waitForURL('**/participation-management')
  const management = owner.page.url()
  await edit(owner.page, 'FREE', '<em>可直接退出</em>')
  await seeSaved(owner.page, '退出策略已修改')
  await seen(owner.page, '当前退出策略：自由退出')
  await member.page.reload()
  await seen(member.page, '报名成功，退出待审核')
  await button(member.page, '退出活动').waitFor()
  await member.page.screenshot({ path: path.join(run, 'free-with-pending.png') })
  await edit(owner.page, 'APPROVAL_REQUIRED', '恢复原退出审核')
  await seeSaved(owner.page, '退出策略已修改')
  await member.page.reload()
  await seen(member.page, '报名成功，退出待审核')
  assert.equal(await button(member.page, '退出活动').count(), 0)
  assert.deepEqual((await get(member, api + '/my-participation')).currentExitRequest, pending)
  await button(owner.page, '修改退出策略').click()
  await seen(owner.page, '<em>可直接退出</em>')
  assert.equal(await owner.page.locator(policySelect).inputValue(), 'APPROVAL_REQUIRED')
  assert.equal(await owner.page.locator(reasonInput).inputValue(), '')
  await owner.page.locator(reasonInput).fill('确认当前策略')
  await button(owner.page, '保存退出策略').click()
  await seeSaved(owner.page, '没有变更。')
  cases.push('双向切换、保存收起、重新预填、纯文本历史、无变化及旧申请保留')

  const commandUrl = '**/api/activities/' + id + '/exit-policy'
  let original, replayed, firstStatus, replayStatus, replayHeader
  await owner.page.route(commandUrl, async route => {
    const request = route.request()
    const response = await route.fetch()
    if (!original) {
      firstStatus = response.status()
      original = { key: request.headers()['idempotency-key'], body: request.postData() }
      await route.abort()
    } else {
      replayed = { key: request.headers()['idempotency-key'], body: request.postData() }
      replayStatus = response.status()
      replayHeader = response.headers()['idempotency-replayed']
      await route.fulfill({ response })
    }
  })
  await edit(owner.page, 'FREE', '再次开启自由退出')
  await button(owner.page, '重试原编辑').waitFor()
  await owner.page.reload()
  await button(owner.page, '修改退出策略').click()
  await button(owner.page, '重试原编辑').waitFor()
  assert.equal(await owner.page.locator(reasonInput).inputValue(), '再次开启自由退出')
  await button(owner.page, '重试原编辑').click()
  await seeSaved(owner.page, '退出策略已修改')
  assert.equal(firstStatus, 200)
  assert.equal(replayStatus, 200)
  assert.equal(replayHeader, 'true')
  assert.deepEqual(replayed, original)
  cases.push('真实写入响应丢失后恢复原键、原载荷和原成功回执')

  await member.page.reload()
  await button(member.page, '退出活动').click()
  await button(member.page, '确认退出活动').click()
  await seen(member.page, closed)
  const after = await get(member, api + '/my-participation')
  assert.equal(after.currentAttempt, null)
  assert.equal(after.latestExitRequest.exitRequestId, pending.exitRequestId)
  assert.equal(after.latestExitRequest.state, 'CLOSED_PARTICIPATION_ENDED')
  await guest.page.goto(detail)
  await seen(guest.page, '自由退出')
  const publicly = await get(guest, api)
  assert.equal(publicly.confirmedCount, 0)
  assert.equal(publicly.availableSeats, 2)
  await owner.page.goto(management)
  await button(owner.page, '退出申请').click()
  await seen(owner.page, closed)
  assert.equal(await button(owner.page, '通过退出').count(), 0)
  await owner.page.screenshot({ path: path.join(run, 'closed-request.png') })
  await member.page.goto(base + '/my/participations')
  const record = member.page.locator('[data-activity-id="' + id + '"]')
  await record.getByRole('button', { name: '查看报名历史' }).click()
  await seen(member.page, closed)
  await member.page.goto(base + '/my/notifications')
  await seen(member.page, '3 条未读')
  await button(member.page, '标记已读').first().click()
  await seen(member.page, '2 条未读')
  const history = await get(owner, api + '/changes'), notifications = await get(member, inbox)
  assert.equal(history.items.length, 3)
  assert.ok(notifications.items[0].readAt)
  assert.equal(notifications.items[1].readAt, null)
  cases.push('本人直退、名额释放、发起者及本人关闭历史、通知显式已读')

  runScript('app.ps1', '-Action', 'Stop', '-Port', port)
  runScript('mysql.ps1', '-Action', 'Stop')
  runScript('mysql.ps1', '-Action', 'Start')
  runScript('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await member.context.request.get(base + inbox)).status(), 401)
  await login(owner)
  await login(member)
  assert.deepEqual(await get(owner, api + '/changes'), history)
  assert.deepEqual(await get(member, inbox), notifications)
  assert.deepEqual(await get(member, api + '/my-participation'), after)
  assert.equal((await get(guest, api)).availableSeats, 2)
  assert.deepEqual(errors, [])
  cases.push('应用和 MySQL 正常重启后配置、退出关闭、名额、历史与通知已读状态均持久保留')
  console.log('PASS: Story 3.4 浏览器与正常重启')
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
