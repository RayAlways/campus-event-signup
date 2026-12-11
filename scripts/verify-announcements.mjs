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
const run = path.join(project, '.local/run/story-3-2-ui-follow-up')
const inbox = '/api/my/notifications'
const password = 'story-32-browser-test-password'
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)

const launcher = await chromium.launchPersistentContext(path.join(project, '.local/tmp/story-32-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const contexts = [], errors = [], cases = []
let failure
const button = (page, name) => page.getByRole('button', { name, exact: true })
const seen = (page, message) => page.getByText(message, { exact: true }).first().waitFor()

async function assertAlignedControls(page, label) {
  const control = button(page, label)
  await control.waitFor()
  const link = page.getByRole('link', { name: '管理申请与名单' })
  const a = await link.boundingBox(), b = await control.boundingBox()
  assert.ok(a && b)
  for (const key of ['x', 'width', 'height']) assert.ok(Math.abs(a[key] - b[key]) < 0.5, label + ': ' + key)
  const gap = await link.evaluate(element => Number.parseFloat(getComputedStyle(element).marginTop))
  assert.ok(Math.abs(b.y - (a.y + a.height) - gap) < 0.5, label + ': gap')
}

async function seeSaved(page) {
  const notice = page.getByRole('status').filter({ hasText: '公告已保存' })
  await notice.waitFor()
  await page.getByRole('region', { name: '编辑活动公告' }).waitFor({ state: 'detached' })
  assert.equal(await notice.evaluate(element => element === document.activeElement), true)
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
  actor.username = 'an_b_' + crypto.randomUUID().replaceAll('-', '').slice(0, 16)
  await write(actor, '/api/auth/register', { username: actor.username, nickname: '公告验收测试账号', password })
  await login(actor)
  return actor
}
function runScript(name, ...args) {
  const scriptRoot = process.env.CAMPUS_PROJECT_ROOT ?? project
  execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(scriptRoot, 'scripts', name), ...args],
    { cwd: scriptRoot, stdio: 'inherit', windowsHide: true, timeout: 90000 })
}

try {
  const owner = await account(), member = await account(), anonymous = await browser()
  const { page } = owner
  const time = Date.now()
  const iso = ms => new Date(time + ms).toISOString()
  const draft = await write(owner, '/api/activities/drafts', {
    title: 'Story 3.2 浏览器验证活动', description: '原活动介绍', location: '原地点',
    capacity: 5, enrollmentMode: 'FIRST_COME_FIRST_SERVED', exitPolicy: 'FREE',
    registrationOpensAt: iso(-60_000), registrationClosesAt: iso(3_600_000), startsAt: iso(7_200_000),
  })
  const id = draft.activityId, api = '/api/activities/' + id, detail = base + '/activities/' + id
  await write(owner, api + '/publish', { expectedConfigVersion: draft.configVersion })
  await write(member, api + '/registrations', { expectedEnrollmentMode: 'FIRST_COME_FIRST_SERVED' })
  const participation = await get(member, api + '/my-participation')

  await page.goto(detail)
  await assertAlignedControls(page, '发布公告')
  await button(page, '发布公告').click()
  const body = page.locator('#activity-announcement-body'), reason = page.locator('#activity-announcement-reason')
  const firstBody = '<em>第一版公告</em>\n请在图书馆集合。'
  const firstReason = '首次发布集合安排'
  await body.fill(firstBody)
  await reason.fill(firstReason)

  const sent = [], url = base + api + '/announcement'
  page.on('request', request => {
    if (request.method() === 'PUT' && request.url() === url) {
      sent.push({ key: request.headers()['idempotency-key'], body: request.postData() })
    }
  })
  await page.route(url, async route => {
    assert.equal((await route.fetch()).status(), 200)
    await route.abort('failed')
  }, { times: 1 })
  await button(page, '保存公告').click()
  await button(page, '重试原编辑').waitFor()
  await page.reload()
  await button(page, '更新公告').click()
  const retry = button(page, '重试原编辑')
  await retry.waitFor()
  await page.getByText('正在读取最新活动信息…', { exact: true }).waitFor({ state: 'hidden' })
  await page.route(base + api + '/changes', route => route.abort('failed'), { times: 1 })
  await retry.click()
  await seen(page, '无法读取最新活动信息与变更记录，请重试。')
  assert.equal(sent.length, 1)
  const replay = page.waitForResponse(response => response.url() === url && response.status() === 200)
  await retry.click()
  assert.equal((await replay).headers()['idempotency-replayed'], 'true')
  await seeSaved(page)
  assert.deepEqual(sent, [sent[0], sent[0]])
  assert.equal(JSON.parse(sent[0].body).expectedAnnouncementVersion, null)
  assert.equal(JSON.parse(sent[0].body).expectedConfigVersion, '2')
  assert.equal((await get(owner, api + '/changes')).items.length, 1)
  cases.push('详情首发、真实提交响应丢失、刷新后恢复、GET 失败阻止写入、原键原载荷重放')
  await assertAlignedControls(page, '更新公告')
  await page.screenshot({ path: path.join(run, 'announcement-saved.png'), fullPage: true })

  await anonymous.page.goto(detail)
  const publicAnnouncement = anonymous.page.locator('[aria-labelledby="current-announcement"]')
  await publicAnnouncement.waitFor()
  assert.match(await publicAnnouncement.innerText(), /版本 1.*北京时间/)
  assert.equal(await publicAnnouncement.locator('em').count(), 0)
  assert.equal(await publicAnnouncement.locator('.description').textContent(), firstBody)
  assert.equal(await button(anonymous.page, '更新公告').count(), 0)

  const stalePage = await owner.context.newPage()
  stalePage.on('pageerror', error => errors.push(error.message))
  await stalePage.goto(detail)
  await button(stalePage, '更新公告').click()
  const staleBody = stalePage.locator('#activity-announcement-body')
  const staleReason = stalePage.locator('#activity-announcement-reason')
  await staleBody.fill('旧标签中的未保存正文')
  await staleReason.fill('旧标签中的未保存理由')

  await button(page, '更新公告').click()
  await body.waitFor()
  assert.equal(await body.inputValue(), firstBody)
  assert.equal(await reason.inputValue(), '')
  const secondBody = '第二版公告：改到第二教学楼。'
  await body.fill(secondBody)
  await reason.fill('调整集合地点')
  await button(page, '保存公告').click()
  await seeSaved(page)
  const conflict = stalePage.waitForResponse(response => response.url() === url && response.status() === 409)
  await button(stalePage, '保存公告').click()
  assert.equal((await conflict).status(), 409)
  await stalePage.getByRole('alert').filter({ hasText: '活动版本已变化' }).waitFor()
  await stalePage.getByText('正在读取最新活动信息…', { exact: true }).waitFor({ state: 'hidden' })
  assert.equal(await staleBody.inputValue(), '旧标签中的未保存正文')
  assert.equal(await staleReason.inputValue(), '旧标签中的未保存理由')
  await stalePage.screenshot({ path: path.join(run, 'announcement-conflict.png'), fullPage: true })
  await stalePage.close()

  await button(page, '更新公告').click()
  await body.waitFor()
  assert.equal(await body.inputValue(), secondBody)
  assert.equal(await reason.inputValue(), '')
  await page.getByRole('heading', { name: '活动公告已更新 · 版本 2', exact: true }).waitFor()
  assert.equal(JSON.parse(sent[2].body).expectedConfigVersion, '3')
  assert.equal(JSON.parse(sent[2].body).expectedAnnouncementVersion, '1')
  await page.getByRole('heading', { name: '活动公告已发布 · 版本 1', exact: true }).waitFor()
  await page.evaluate(() => window.scrollTo(0, 0))
  await page.screenshot({ path: path.join(run, 'announcement-editor.png'), fullPage: true })

  await reason.fill('核对当前公告')
  await button(page, '保存公告').click()
  await seen(page, '没有变更。')
  await page.getByRole('region', { name: '编辑活动公告' }).waitFor({ state: 'detached' })
  const before = {
    history: await get(owner, api + '/changes'),
    announcement: (await get(anonymous, api)).announcement,
  }
  assert.equal(before.history.items.length, 2)
  assert.equal(before.history.items[1].before.announcement, null)
  assert.deepEqual(before.history.items[0].before.announcement, before.history.items[1].after.announcement)
  assert.deepEqual(before.history.items[0].after.announcement, before.announcement)
  await anonymous.page.reload()
  await seen(anonymous.page, secondBody)
  assert.equal(await anonymous.page.getByText(firstBody, { exact: true }).count(), 0)
  cases.push('更新双版本、不可变历史、无变化、匿名仅见当前纯文本公告')
  cases.push('两种公告入口与管理按钮等宽等高及对齐、保存成功收起并聚焦提示、重开载入最新正文和空说明、真实版本冲突保留输入')

  await member.page.goto(detail)
  await member.page.locator('.enrollment-success').waitFor()
  assert.equal(await button(member.page, '更新公告').count(), 0)
  await member.page.goto(base + '/my/notifications')
  await seen(member.page, '2 条未读')
  await member.page.getByRole('heading', { name: '活动公告已发布', exact: true }).waitFor()
  const latestNotice = member.page.locator('.participation-record').filter({ hasText: '活动公告已更新' })
  await latestNotice.getByRole('button', { name: '标记已读' }).click()
  await seen(member.page, '1 条未读')
  before.inbox = await get(member, inbox)
  assert.equal(before.inbox.items[1].readAt, null)
  assert.ok(before.inbox.items[0].readAt)
  await member.page.screenshot({ path: path.join(run, 'announcement-inbox.png') })
  await latestNotice.getByRole('link', { name: '查看活动 #' + id }).click()
  await seen(member.page, secondBody)
  cases.push('公告首发和更新通知、未读数、显式已读、详情入口及参加者无编辑权限')

  runScript('app.ps1', '-Action', 'Stop', '-Port', port)
  runScript('mysql.ps1', '-Action', 'Stop')
  runScript('mysql.ps1', '-Action', 'Start')
  runScript('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await member.context.request.get(base + inbox)).status(), 401)
  await login(owner)
  await login(member)
  assert.deepEqual(await get(member, inbox), before.inbox)
  assert.deepEqual(await get(owner, api + '/changes'), before.history)
  assert.deepEqual((await get(anonymous, api)).announcement, before.announcement)
  assert.deepEqual(await get(member, api + '/my-participation'), participation)
  await member.page.goto(base + '/my/notifications')
  await seen(member.page, '1 条未读')
  await anonymous.page.goto(detail)
  await seen(anonymous.page, secondBody)
  assert.deepEqual(errors, [])
  cases.push('应用和 MySQL 正常重启，旧会话失效，公告、历史、通知已读与原报名完整保留')
  console.log('PASS: Story 3.2 Edge 浏览器及应用/MySQL 正常重启验证')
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
