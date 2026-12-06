import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile, copyFile } from 'node:fs/promises'
import { openSync, closeSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'

const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081', base = 'http://127.0.0.1:' + port
const run = path.join(project, '.local/run/story-2-6')
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)
const profile = path.join(project, '.local/tmp', 'exit-browser-' + Date.now())
await mkdir(profile, { recursive: true })
const browser = await chromium.launchPersistentContext(profile, {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const contexts = [], checks = [], errors = [], password = 'exit-browser-test-password'
let failure
const checked = (name, observed = {}) => { checks.push({ name, ...observed }); console.log('PASS: ' + name) }
const api = id => '/api/activities/' + id
async function data(response) {
  assert.ok([200, 201].includes(response.status()), await response.text())
  assert.equal(response.headers()['cache-control'], 'no-store')
  return (await response.json()).data
}
async function write(actor, endpoint, fields, key = crypto.randomUUID()) {
  const csrf = await data(await actor.context.request.get(base + '/api/auth/csrf'))
  return actor.context.request.post(base + endpoint, { headers: { [csrf.headerName]: csrf.token, 'Idempotency-Key': key }, data: fields })
}
async function response(page, endpoint, action) {
  const waiting = page.waitForResponse(r => r.url() === base + endpoint && r.request().method() === 'POST')
  await action(); return await waiting
}
async function login(page, username) {
  await page.locator('#username').fill(username); await page.locator('#password').fill(password)
  assert.equal((await response(page, '/api/auth/login', () => page.getByRole('button', { name: '登录', exact: true }).click())).status(), 200)
  await page.locator('[data-session-user]').waitFor()
}
async function account(context, prefix) {
  const page = await context.newPage(), username = prefix + '_' + Date.now()
  page.on('pageerror', e => errors.push(e.message))
  await page.goto(base + '/register')
  await page.locator('#username').fill(username); await page.locator('#nickname').fill('真实退出验证同学'); await page.locator('#password').fill(password)
  assert.equal((await response(page, '/api/auth/register', () => page.getByRole('button', { name: '注册账号', exact: true }).click())).status(), 201)
  await page.goto(base + '/login'); await login(page, username)
  return { context, page, username }
}
async function publish(owner, mode, policy = 'FREE') {
  const now = Date.now()
  const draft = await data(await write(owner, '/api/activities/drafts', {
    title: '本人退出浏览器验证 ' + mode, description: '仅本实验独立测试数据库中的真实流程。', location: '校园研讨室', capacity: 1,
    enrollmentMode: mode, exitPolicy: policy, registrationOpensAt: new Date(now - 60000).toISOString(),
    registrationClosesAt: new Date(now + 3600000).toISOString(), startsAt: new Date(now + 7200000).toISOString(),
  }))
  await data(await write(owner, api(draft.activityId) + '/publish', { expectedConfigVersion: '1' }))
  return draft.activityId
}
const mine = async (actor, id) => data(await actor.context.request.get(base + api(id) + '/my-participation'))
const management = async (owner, id) => {
  const result = await data(await owner.context.request.get(base + api(id) + '/participation-management'))
  delete result.activity.serverTime; return result
}
const pub = async id => data(await browser.request.get(base + api(id)))
async function join(actor, id, mode) {
  await actor.page.goto(base + '/activities/' + id)
  const label = mode === 'APPROVAL_REQUIRED' ? '提交参加申请' : '报名参加'
  assert.equal((await response(actor.page, api(id) + '/registrations', () => actor.page.getByRole('button', { name: label, exact: true }).click())).status(), 201)
  await actor.page.locator(mode === 'APPROVAL_REQUIRED' ? '.enrollment-pending' : '.enrollment-success').waitFor()
  return (await mine(actor, id)).currentAttempt
}
async function beginExit(page) {
  await page.getByRole('button', { name: '退出活动', exact: true }).click()
  await page.getByRole('button', { name: '确认退出活动', exact: true }).click()
}
function shell(script, ...args) {
  // File descriptors avoid waiting on a pipe inherited by the long-running Java child.
  const log = openSync(path.join(run, 'lifecycle.log'), 'a')
  try {
    execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(project, 'scripts', script), ...args],
      { cwd: project, stdio: ['ignore', log, log], windowsHide: true, timeout: 90000 })
    console.log(script + ' ' + args.join(' ') + ': exit 0')
  } finally { closeSync(log) }
}
try {
  const owner = await account(browser, 'exitowner')
  const firstContext = await browser.browser().newContext({ viewport: { width: 1440, height: 1000 } })
  const secondContext = await browser.browser().newContext({ viewport: { width: 1440, height: 1000 } })
  contexts.push(firstContext, secondContext)
  const a = await account(firstContext, 'exitfirst'), b = await account(secondContext, 'exitother')
  const preserved = []
  for (const mode of ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED']) {
    const id = await publish(owner, mode), applied = await join(a, id, mode)
    if (mode === 'APPROVAL_REQUIRED') {
      await join(b, id, mode)
      assert.equal(await a.page.locator('.exit-button').count(), 0)
      await data(await write(owner, api(id) + '/registrations/' + applied.attemptId + '/approve', { expectedVersion: applied.version }))
      await a.page.reload(); await a.page.locator('.enrollment-success').waitFor()
    }
    const before = await management(owner, id), original = (await mine(a, id)).currentAttempt
    const denied = await write(owner, api(id) + '/registrations/' + original.attemptId + '/exit', { expectedVersion: original.version })
    assert.equal(denied.status(), 404)
    const secondPage = await a.context.newPage()
    await secondPage.goto(base + '/activities/' + id); await secondPage.locator('.exit-button').waitFor()
    // Lose only a real committed response. No route returns a fabricated status or participant state.
    const exitPath = api(id) + '/registrations/' + original.attemptId + '/exit'
    let lostKey, lostBody, receipt, postCount = 0
    a.page.on('request', r => { if (r.method() === 'POST' && r.url() === base + exitPath) postCount++ })
    await a.page.route('**' + exitPath, async route => {
      const actual = await route.fetch(); assert.equal(actual.status(), 200)
      lostKey = (await route.request().allHeaders())['idempotency-key']; lostBody = JSON.parse(route.request().postData()); receipt = (await actual.json()).data
      if (mode === 'APPROVAL_REQUIRED') await a.page.route('**' + api(id) + '/my-participation', own => own.abort('failed'), { times: 1 })
      await route.abort('failed')
    }, { times: 1 })
    await beginExit(a.page)
    if (mode === 'APPROVAL_REQUIRED') {
      await a.page.getByText('暂时无法确认本人状态，请重新查询。', { exact: true }).waitFor()
      assert.equal(await a.page.locator('.enrollment-success').count(), 0)
      assert.equal(await a.page.locator('.enrollment-exited').count(), 0)
      assert.ok((await a.page.locator('.participation-panel').textContent()).includes('退出结果尚未确认'))
      await a.page.screenshot({ path: path.join(run, 'unknown-result.png'), fullPage: true, animations: 'disabled' })
      await a.page.getByRole('button', { name: '重新查询本人结果', exact: true }).click()
      checked('lost committed response plus failed own-result query: displays unknown, manual server query recovers without another write')
    }
    await a.page.locator('.enrollment-exited').waitFor()
    await a.page.waitForFunction(() => document.querySelector('.capacity-value')?.textContent.includes('1'))
    assert.equal(postCount, 1); assert.equal(await a.page.locator('.exit-submit').count(), 0)
    // The stale second page re-reads instead of writing against a new or ended record.
    let stalePosts = 0
    secondPage.on('request', r => { if (r.method() === 'POST' && r.url() === base + exitPath) stalePosts++ })
    await beginExit(secondPage); await secondPage.locator('.enrollment-exited').waitFor(); assert.equal(stalePosts, 0)
    await secondPage.close()
    const after = await mine(a, id), managed = await management(owner, id), publicState = await pub(id)
    assert.equal(after.hasParticipation, false); assert.equal(after.currentAttempt, null); assert.equal(after.latestAttempt.state, 'EXITED')
    assert.equal(after.latestAttempt.submittedAt, original.submittedAt); assert.equal(after.latestAttempt.applicationSeq, original.applicationSeq)
    assert.ok(after.latestAttempt.exitedAt); assert.equal(managed.roster.length, 0); assert.equal(managed.summary.availableSeats, 1)
    assert.equal(managed.applications.find(x => x.attemptId === original.attemptId).exitedAt, after.latestAttempt.exitedAt)
    assert.deepEqual(managed.applications.map(x => [x.attemptId, x.submittedAt, x.applicationSeq]), before.applications.map(x => [x.attemptId, x.submittedAt, x.applicationSeq]))
    assert.equal(publicState.availableSeats, 1); assert.equal(publicState.confirmedCount, 0)
    assert.equal(await a.page.locator('.enrollment-button').count(), 0)
    await a.page.screenshot({ path: path.join(run, mode + '-exited.png'), fullPage: true, animations: 'disabled' })
    await owner.page.goto(base + '/activities/' + id + '/participation-management')
    const exitRow = owner.page.locator('.application-table tbody tr').filter({ hasText: a.username })
    await exitRow.waitFor(); assert.ok((await exitRow.textContent()).includes('退出于'))
    assert.equal(await exitRow.getByRole('button').count(), 0)
    await owner.page.getByRole('button', { name: '当前成功名单（0）', exact: true }).click()
    await owner.page.getByText('当前没有报名成功的参加者。', { exact: true }).waitFor()
    await owner.page.screenshot({ path: path.join(run, mode + '-roster.png'), fullPage: true, animations: 'disabled' })
    checked(mode + ': real exit, lost response reconciled, stale second page, private result / owner history / roster / public seat agree', { activityId: id, postCount, stalePosts, exitedAt: after.latestAttempt.exitedAt })
    if (mode === 'APPROVAL_REQUIRED') {
      const pending = await mine(b, id); assert.equal(pending.currentAttempt.state, 'PENDING'); assert.equal(pending.hasParticipation, false)
      await b.page.reload(); await b.page.locator('.enrollment-pending').waitFor(); assert.equal(await b.page.locator('.exit-button').count(), 0)
      checked('pending application stays pending after seat released')
    } else {
      await join(b, id, mode); assert.equal((await pub(id)).availableSeats, 0)
      checked('another participant can take the released first-come seat while registration is open')
    }
    preserved.push({ id, after, management: await management(owner, id), exitPath, lostKey, lostBody, receipt })
  }
  const restricted = await publish(owner, 'FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED')
  await join(a, restricted, 'FIRST_COME_FIRST_SERVED')
  assert.equal(await a.page.locator('.exit-button').count(), 0)
  assert.ok((await a.page.locator('.participation-panel').textContent()).includes('不能直接退出'))
  const restrictedAttempt = (await mine(a, restricted)).currentAttempt
  assert.equal((await write(a, api(restricted) + '/registrations/' + restrictedAttempt.attemptId + '/exit', { expectedVersion: restrictedAttempt.version })).status(), 409)
  checked('approval-required exit has no direct action or automatic exit application')

  // A failed public refresh must hide the old count, then recover from the actual server.
  const saved = preserved[0]
  await a.page.goto(base + '/activities/' + saved.id); await a.page.locator('.enrollment-exited').waitFor()
  await a.page.route('**' + api(saved.id), route => route.abort('failed'), { times: 1 })
  await a.page.getByRole('button', { name: '重新查询本人结果', exact: true }).click()
  await a.page.getByText('名额信息暂时无法刷新，请重试。').waitFor()
  assert.ok((await a.page.locator('.capacity-value').textContent()).includes('—'))
  await a.page.getByRole('button', { name: '刷新活动信息', exact: true }).click()
  await a.page.waitForFunction(() => document.querySelector('.capacity-value')?.textContent.includes('0'))
  checked('failed public refresh hides stale count and recovers by querying server')

  await copyFile(path.join(project, '.local/run/app-' + port + '.stdout.log'), path.join(run, 'app-before-restart.stdout.log'))
  await copyFile(path.join(project, '.local/run/app-' + port + '.stderr.log'), path.join(run, 'app-before-restart.stderr.log'))
  await writeFile(path.join(run, 'restart-checkpoint.json'), JSON.stringify({ owner: owner.username, participant: a.username, preserved }, null, 2))
  shell('app.ps1', '-Action', 'Stop', '-Port', port)
  shell('mysql.ps1', '-Action', 'Stop')
  shell('mysql.ps1', '-Action', 'Start')
  shell('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await a.context.request.get(base + '/api/auth/me')).status(), 401)
  await owner.page.goto(base + '/login'); await login(owner.page, owner.username)
  await a.page.goto(base + '/login'); await login(a.page, a.username)
  for (const item of preserved) {
    assert.deepEqual(await mine(a, item.id), item.after)
    assert.deepEqual(await management(owner, item.id), item.management)
    const replay = await write(a, item.exitPath, item.lostBody, item.lostKey)
    assert.equal(replay.status(), 200); assert.equal(replay.headers()['idempotency-replayed'], 'true')
    assert.deepEqual((await replay.json()).data, item.receipt)
    await a.page.goto(base + '/activities/' + item.id); await a.page.locator('.enrollment-exited').waitFor()
    assert.equal((await mine(a, item.id)).latestAttempt.exitedAt, item.after.latestAttempt.exitedAt)
  }
  checked('normal app and MySQL restart: old session rejected, real re-login, both histories / timestamps / rosters / receipts preserved')
  assert.deepEqual(errors, [])
  checked('no browser page errors')
} catch (error) {
  failure = error.stack ?? String(error)
  console.error(failure)
  process.exitCode = 1
} finally {
  await writeFile(path.join(run, 'results.json'), JSON.stringify({ verifiedAt: new Date().toISOString(), base, database: 'campus_event_test', checks, errors, failure: failure ?? null }, null, 2))
  for (const context of contexts) await context.close()
  await browser.close()
}
