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
const run = path.join(project, '.local/run/story-3-1')
const inbox = '/api/my/notifications'
const password = 'story-31-browser-test-password'
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)

const launcher = await chromium.launchPersistentContext(path.join(project, '.local/tmp/story-31-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const contexts = [], errors = [], cases = []
let failure
const button = (page, name) => page.getByRole('button', { name, exact: true })
const visibleText = (page, message) => page.getByText(message, { exact: true }).first().waitFor()

async function success(response) {
  assert.ok(response.ok(), 'HTTP ' + response.status() + ' ' + new URL(response.url()).pathname)
  return (await response.json()).data
}
const get = (actor, url) => actor.context.request.get(base + url).then(success)
async function write(actor, url, data, method = 'POST') {
  const csrf = await get(actor, '/api/auth/csrf')
  return actor.context.request.fetch(base + url, {
    method, headers: { [csrf.headerName]: csrf.token, 'Idempotency-Key': crypto.randomUUID() }, data,
  })
}
async function login(actor) {
  const { page, username } = actor
  await page.goto(base + '/login')
  await page.locator('#username').fill(username)
  await page.locator('#password').fill(password)
  await button(page, '登录').click()
  await page.locator('[data-session-user]').waitFor()
}
async function account() {
  const context = await launcher.browser().newContext({ viewport: { width: 1440, height: 1000 } })
  contexts.push(context)
  const page = await context.newPage()
  page.on('pageerror', error => errors.push(error.message))
  const username = 'info_b_' + crypto.randomUUID().replaceAll('-', '').slice(0, 16)
  const actor = { context, page, username }
  await success(await write(actor, '/api/auth/register', { username, nickname: '验收测试账号', password }))
  await login(actor)
  return actor
}
function runScript(name, ...args) {
  const scriptRoot = process.env.CAMPUS_PROJECT_ROOT ?? project
  execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(scriptRoot, 'scripts', name), ...args],
    { cwd: scriptRoot, stdio: 'inherit', windowsHide: true, timeout: 90000 })
}

try {
  const owner = await account(), reader = await account(), unread = await account()
  const time = Date.parse((await get(owner, '/api/activities')).items[0]?.serverTime ?? new Date().toISOString())
  const iso = ms => new Date(time + ms).toISOString()
  const draft = await success(await write(owner, '/api/activities/drafts', {
    title: 'Story 3.1 浏览器验证活动', description: '原活动介绍', location: '原地点',
    capacity: 5, enrollmentMode: 'FIRST_COME_FIRST_SERVED', exitPolicy: 'FREE',
    registrationOpensAt: iso(-60_000), registrationClosesAt: iso(3_600_000), startsAt: iso(7_200_000),
  }))
  const id = draft.activityId, api = '/api/activities/' + id, detail = '/activities/' + id
  await success(await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion }))
  for (const member of [reader, unread]) {
    await success(await write(member, api + '/registrations', { expectedEnrollmentMode: 'FIRST_COME_FIRST_SERVED' }))
  }

  await owner.page.goto(base + detail)
  await owner.page.getByRole('link', { name: '管理申请与名单' }).click()
  await button(owner.page, '编辑活动信息').click()
  await owner.page.locator('#activity-info-title').fill('更新后的验收活动')
  await owner.page.locator('#activity-info-location').fill('第二教学楼')
  const reason = '<em>地点更正</em>'
  await owner.page.locator('#activity-info-reason').fill(reason)
  const sent = []
  owner.page.on('request', request => {
    if (request.method() === 'PATCH' && request.url() === base + api + '/info') {
      sent.push({ key: request.headers()['idempotency-key'], body: request.postData() })
    }
  })
  const infoUrl = base + api + '/info'
  await owner.page.route(infoUrl, async route => {
    assert.equal((await route.fetch()).status(), 200)
    await route.abort('failed')
  }, { times: 1 })
  await button(owner.page, '保存活动信息').click()
  await button(owner.page, '重试原编辑').waitFor()
  await owner.page.reload()
  await button(owner.page, '编辑活动信息').click()
  const retry = button(owner.page, '重试原编辑')
  await retry.waitFor()
  await owner.page.getByText('正在读取最新活动信息…', { exact: true }).waitFor({ state: 'hidden' })
  await owner.page.route(base + api + '/changes', route => route.abort('failed'), { times: 1 })
  await retry.click()
  await visibleText(owner.page, '无法读取最新活动信息与变更记录，请重试。')
  assert.equal(sent.length, 1)
  await owner.page.route(infoUrl, route => route.fulfill({ status: 403, json: {
    error: { code: 'CSRF_INVALID', message: '测试用令牌过期' }, requestId: 'simulated-csrf',
  } }), { times: 1 })
  await retry.click()
  await visibleText(owner.page, '编辑结果尚未确认，请重新读取后重试原请求。')
  const replayResponse = owner.page.waitForResponse(response => response.url() === infoUrl && response.status() === 200)
  await retry.click()
  assert.equal((await replayResponse).headers()['idempotency-replayed'], 'true')
  await visibleText(owner.page, '活动信息已更新，通知已发给变更前的成功名单。')
  assert.deepEqual(sent, [sent[0], sent[0], sent[0]])
  assert.equal((await get(owner, api + '/changes')).items.length, 1)
  await owner.page.getByRole('heading', { name: '更新后的验收活动' }).waitFor()
  await owner.page.locator('.activity-info-editor').screenshot({ path: path.join(run, 'editor.png') })
  cases.push('活动详情进入管理并编辑；真实提交丢响应；刷新、失败预读、CSRF 拒绝后仍以原请求重放')

  const noChange = button(owner.page, '保存活动信息')
  await owner.page.locator('#activity-info-reason').fill('确认信息')
  await noChange.click()
  await visibleText(owner.page, '没有变更。')
  assert.equal((await get(owner, api + '/changes')).items.length, 1)

  assert.equal((await reader.page.goto(base + '/my/notifications')).status(), 200)
  await visibleText(reader.page, '1 条未读')
  const card = reader.page.locator('.participation-record').first()
  assert.equal(await card.locator('em').count(), 0)
  await visibleText(reader.page, reason)
  await reader.page.reload()
  await visibleText(reader.page, '1 条未读')
  const item = (await get(reader, inbox)).items[0]
  assert.equal(item.readAt, null)
  assert.equal((await write(unread, inbox + '/' + item.notificationId + '/read')).status(), 403)
  await reader.page.screenshot({ path: path.join(run, 'inbox.png') })
  await button(reader.page, '标记已读').click()
  await visibleText(reader.page, '0 条未读')
  await reader.page.getByRole('link', { name: '查看活动 #' + id }).click()
  await reader.page.getByRole('heading', { name: '更新后的验收活动' }).waitFor()
  await visibleText(reader.page, '第二教学楼')
  const before = { read: await get(reader, inbox), unread: await get(unread, inbox), history: await get(owner, api + '/changes') }
  assert.ok(before.read.items[0].readAt)
  assert.equal(before.unread.items[0].readAt, null)
  assert.equal((await reader.context.request.get(base + '/api/my/notifications/unknown')).status(), 404)
  assert.deepEqual(errors, [])
  cases.push('通知直接访问及刷新；未读提示；纯文本；显式已读；越权拒绝；查看公开活动')

  runScript('app.ps1', '-Action', 'Stop', '-Port', port)
  runScript('mysql.ps1', '-Action', 'Stop')
  runScript('mysql.ps1', '-Action', 'Start')
  runScript('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await reader.context.request.get(base + inbox)).status(), 401)
  for (const actor of [owner, reader, unread]) await login(actor)
  assert.deepEqual(await get(reader, inbox), before.read)
  assert.deepEqual(await get(unread, inbox), before.unread)
  assert.deepEqual(await get(owner, api + '/changes'), before.history)
  const saved = await get(reader, api)
  assert.equal(saved.location, '第二教学楼')
  assert.equal(saved.confirmedCount, 2)
  await reader.page.goto(base + '/my/notifications')
  await visibleText(reader.page, '0 条未读')
  await unread.page.goto(base + '/my/notifications')
  await visibleText(unread.page, '1 条未读')
  assert.deepEqual(errors, [])
  cases.push('正常应用和 MySQL 重启后旧会话失效；重登恢复活动、历史、已读与未读、原成功名单人数')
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
