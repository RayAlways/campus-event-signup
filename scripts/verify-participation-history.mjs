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
const run = path.join(project, '.local/run/story-2-9')
await mkdir(run, { recursive: true })
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)
const browser = await chromium.launchPersistentContext(path.join(project, '.local/tmp/exit-request-' + Date.now()), {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1100 },
})
const contexts = [], errors = [], cases = [], preserved = [], password = 'exit-request-browser-password'
const endpoint = id => '/api/activities/' + id
let failure
async function data(r) { assert.ok([200, 201].includes(r.status()), await r.text()); return (await r.json()).data }
async function get(actor, url) { return data(await actor.context.request.get(base + url)) }
async function write(actor, url, fields, key = crypto.randomUUID()) {
  const csrf = await get(actor, '/api/auth/csrf')
  return actor.context.request.post(base + url, { headers: { [csrf.headerName]: csrf.token, 'Idempotency-Key': key }, data: fields })
}
async function response(page, url, action) { const wait = page.waitForResponse(r => r.url() === base + url && r.request().method() === 'POST'); await action(); return wait }
async function login(page, username) {
  await page.locator('#username').fill(username); await page.locator('#password').fill(password)
  assert.equal((await response(page, '/api/auth/login', () => page.getByRole('button', { name: '登录', exact: true }).click())).status(), 200)
  await page.locator('[data-session-user]').waitFor()
}
async function account(prefix) {
  const context = await browser.browser().newContext({ viewport: { width: 1440, height: 1100 } }); contexts.push(context)
  const page = await context.newPage(), username = prefix + '_' + Date.now()
  page.on('pageerror', e => errors.push(e.message))
  await page.goto(base + '/register')
  await page.locator('#username').fill(username); await page.locator('#nickname').fill('报名历史验证同学'); await page.locator('#password').fill(password)
  assert.equal((await response(page, '/api/auth/register', () => page.getByRole('button', { name: '注册账号', exact: true }).click())).status(), 201)
  await page.goto(base + '/login'); await login(page, username)
  return { context, page, username }
}
async function publish(owner, mode, policy = 'FREE', ttl = 600000) {
  const now = Date.now(), activity = await data(await write(owner, '/api/activities/drafts', {
    title: '本人报名历史验证 ' + mode, description: '真实页面、私人退出理由、名单占位与正常重启；仅测试库。', location: '校园教室', capacity: 1,
    enrollmentMode: mode, exitPolicy: policy, registrationOpensAt: new Date(now - 60000).toISOString(),
    registrationClosesAt: new Date(now + ttl).toISOString(), startsAt: new Date(now + 3600000).toISOString(),
  }))
  await data(await write(owner, endpoint(activity.activityId) + '/publish', { expectedConfigVersion: '1' }))
  return activity.activityId
}
function shell(script, ...args) {
  const fd = openSync(path.join(run, 'lifecycle.txt'), 'a')
  try { execFileSync('pwsh', ['-NoProfile', '-NonInteractive', '-File', path.join(project, 'scripts', script), ...args], { cwd: project, stdio: ['ignore', fd, fd], windowsHide: true, timeout: 90000 }) }
  finally { closeSync(fd) }
}
try {
  const owner = await account('histowner'), applicant = await account('histstudent'), other = await account('histother')
  await applicant.page.goto(base + '/my/participations'); await applicant.page.locator('.my-participations-empty').waitFor()
  await applicant.page.reload(); await applicant.page.locator('.my-participations-empty').waitFor()
  for (const kind of ['REJECTED', 'WITHDRAWN', 'FREE_DIRECT', 'FREE_REVIEW', 'EXIT_DIRECT', 'EXIT_REVIEW']) {
    const mode = kind.endsWith('DIRECT') ? 'FIRST_COME_FIRST_SERVED' : 'APPROVAL_REQUIRED'
    const policy = kind.startsWith('EXIT') ? 'APPROVAL_REQUIRED' : 'FREE'
    const id = await publish(owner, mode, policy), api = endpoint(id), own = api + '/my-participation', hpath = own + '/history'
    const firstKey = crypto.randomUUID(), firstBody = { expectedEnrollmentMode: mode, expectedPreviousAttemptId: null }
    const first = await data(await write(applicant, api + '/registrations', firstBody, firstKey)), old = first.attempt.attemptId
    let endingPath, endingKey = crypto.randomUUID(), endingBody
    if (kind === 'REJECTED') {
      endingPath = api + '/registrations/' + old + '/reject'; endingBody = { expectedVersion: '1', reason: '<img src=x onerror="window.historyPrivate=1">参加原拒绝理由' }
      await data(await write(owner, endingPath, endingBody, endingKey))
    } else if (kind === 'WITHDRAWN') {
      endingPath = api + '/registrations/' + old + '/withdraw'; endingBody = { expectedVersion: '1' }
      await data(await write(applicant, endingPath, endingBody, endingKey))
    } else {
      if (mode === 'APPROVAL_REQUIRED') await data(await write(owner, api + '/registrations/' + old + '/approve', { expectedVersion: '1' }))
      const before = await get(applicant, own)
      if (policy === 'FREE') {
        endingPath = api + '/registrations/' + old + '/exit'; endingBody = { expectedVersion: before.currentAttempt.version }
        await data(await write(applicant, endingPath, endingBody, endingKey))
      } else {
        const request = await data(await write(applicant, api + '/registrations/' + old + '/exit-requests', { expectedVersion: before.currentAttempt.version, reason: '<img src=x onerror="window.historyPrivate=1">退出原理由' }))
        endingPath = api + '/exit-requests/' + request.exitRequest.exitRequestId + '/approve'; endingBody = { expectedVersion: '1' }
        await data(await write(owner, endingPath, endingBody, endingKey))
      }
    }
    const originalHistory = await get(applicant, hpath)
    await applicant.page.goto(base + '/activities/' + id); await applicant.page.locator('.enrollment-button:not([disabled])').waitFor()
    const stale = await applicant.context.newPage(); await stale.goto(base + '/activities/' + id); await stale.locator('.enrollment-button:not([disabled])').waitFor()
    let posts = 0, firstReapplyKey, firstReapplyBody, latestKey, latestBody, sameCommand = true
    applicant.page.on('request', r => {
      if (r.method() === 'POST' && r.url() === base + api + '/registrations') {
        posts++; latestKey = r.headers()['idempotency-key']; latestBody = r.postData()
        if (!firstReapplyKey) { firstReapplyKey = latestKey; firstReapplyBody = latestBody }
        else if (kind === 'FREE_DIRECT' && posts <= 2) sameCommand &&= latestKey === firstReapplyKey && latestBody === firstReapplyBody
      }
    })
    if (kind === 'REJECTED' || kind === 'FREE_DIRECT') {
      await applicant.page.route('**' + api + '/registrations', async route => {
        if (kind === 'REJECTED') assert.equal((await route.fetch()).status(), 201)
        await route.abort('failed')
      }, { times: 1 })
    }
    await applicant.page.locator('.enrollment-button').click()
    if (kind === 'FREE_DIRECT') {
      await applicant.page.getByText('结果尚未确认，保留原请求；重试前会先查询本人状态。', { exact: true }).waitFor()
      await applicant.page.route('**' + own, route => route.abort('failed'), { times: 1 })
      await applicant.page.locator('.enrollment-button').click()
      await applicant.page.getByText('暂时无法确认本人状态，请重新查询。', { exact: true }).waitFor(); assert.equal(posts, 1)
      await applicant.page.locator('.enrollment-button').click()
    }
    await applicant.page.locator(mode === 'FIRST_COME_FIRST_SERVED' ? '.enrollment-success' : '.enrollment-pending').waitFor()
    assert.equal(JSON.parse(firstReapplyBody).expectedPreviousAttemptId, old)
    assert.equal(posts, kind === 'FREE_DIRECT' ? 2 : 1); assert.equal(sameCommand, true)
    let current = await get(applicant, own), expectedAttempts = 2
    assert.notEqual(current.currentAttempt.attemptId, old)
    let stalePosts = 0
    stale.on('request', r => { if (r.method() === 'POST' && r.url() === base + api + '/registrations') stalePosts++ })
    if (kind === 'WITHDRAWN') {
      const second = current.currentAttempt
      await data(await write(applicant, api + '/registrations/' + second.attemptId + '/withdraw', { expectedVersion: second.version }))
      await stale.locator('.enrollment-button').click()
      await stale.locator('.enrollment-withdrawn').waitFor(); assert.equal(stalePosts, 0)
      assert.equal((await get(applicant, hpath)).items.length, 2)
      await applicant.page.locator('.own-state-refresh').click(); await applicant.page.locator('.enrollment-button:not([disabled])').waitFor()
      await applicant.page.locator('.enrollment-button').click(); await applicant.page.locator('.enrollment-pending').waitFor()
      assert.equal(JSON.parse(latestBody).expectedPreviousAttemptId, second.attemptId)
      current = await get(applicant, own); expectedAttempts = 3
    } else {
      await stale.locator('.enrollment-button').click()
      await stale.locator(mode === 'FIRST_COME_FIRST_SERVED' ? '.enrollment-success' : '.enrollment-pending').waitFor(); assert.equal(stalePosts, 0)
    }
    await stale.close()
    assert.equal(current.currentAttempt.state, mode === 'FIRST_COME_FIRST_SERVED' ? 'CONFIRMED' : 'PENDING')
    const history = await get(applicant, hpath)
    assert.equal(history.items.length, expectedAttempts); assert.equal(history.currentAttemptId, current.currentAttempt.attemptId)
    assert.deepEqual(history.items.at(-1), originalHistory.items[0]); assert.equal(history.items[0].exitRequests.length, 0)
    await applicant.page.getByRole('link', { name: '我的报名', exact: true }).click()
    const card = applicant.page.locator('[data-activity-id="' + id + '"]'); await card.locator('.history-toggle').click()
    await card.locator('.attempt-history-entry').first().waitFor()
    assert.deepEqual(await card.locator('.attempt-history-entry').evaluateAll(rows => rows.map(r => r.dataset.attemptId)), history.items.map(r => r.attempt.attemptId))
    assert.equal(await card.getByText('当前有效记录', { exact: true }).count(), 1)
    assert.equal(await card.locator('img').count(), 0); assert.equal(await applicant.page.evaluate(() => typeof window.historyPrivate), 'undefined')
    const records = await get(applicant, '/api/my/participations')
    assert.deepEqual(await applicant.page.locator('[data-activity-id]').evaluateAll(rows => rows.map(r => r.dataset.activityId)), records.items.map(r => r.activity.activityId))
    if (kind === 'REJECTED' || kind === 'EXIT_REVIEW') await card.screenshot({ path: path.join(run, kind + '-history.png'), animations: 'disabled' })
    assert.equal((await get(other, '/api/my/participations')).items.length, 0)
    assert.equal((await get(other, hpath)).items.length, 0)
    assert.equal((await get(owner, '/api/my/participations')).items.length, 0)
    assert.equal((await other.context.request.get(base + hpath + '?userId=' + current.currentAttempt.attemptId)).status(), 400)
    assert.equal(JSON.stringify(await get(other, api)).includes('原理由'), false)
    preserved.push({ id, mine: current, history, firstKey, firstBody, first, latestKey, latestBody: JSON.parse(latestBody), endingPath, endingKey, endingBody, endingOwner: kind === 'REJECTED' || policy !== 'FREE' })
    cases.push({ kind, mode, activityId: id, attempts: expectedAttempts, newAttemptId: current.currentAttempt.attemptId, initialReapplyPosts: kind === 'FREE_DIRECT' ? 2 : 1, sameKeyOnRetry: sameCommand, stalePagePosts: stalePosts, originalHistoryPreserved: true, privateReasonPureText: true, linkedExitRequests: true })
    console.log('PASS: ' + kind + ' real terminal / UI reapply / new record / old page / complete private history')
  }
  const closed = await publish(owner, 'APPROVAL_REQUIRED', 'FREE', 6000), api = endpoint(closed)
  const pending = await data(await write(applicant, api + '/registrations', { expectedEnrollmentMode: 'APPROVAL_REQUIRED' }))
  await data(await write(applicant, api + '/registrations/' + pending.attempt.attemptId + '/withdraw', { expectedVersion: '1' }))
  for (let i = 0; i < 50; i++) { if ((await get(owner, api)).registrationPhase === 'CLOSED') break; await new Promise(r => setTimeout(r, 200)) }
  await applicant.page.goto(base + '/activities/' + closed); await applicant.page.locator('.enrollment-withdrawn').waitFor()
  assert.equal(await applicant.page.locator('.enrollment-button').count(), 0); await applicant.page.getByText('报名已截止，历史记录仍可查看。', { exact: true }).waitFor()
  assert.equal((await get(applicant, api + '/my-participation/history')).items.length, 1)
  const allBefore = await get(applicant, '/api/my/participations')
  await copyFile(path.join(project, '.local/run/app-' + port + '.stdout.log'), path.join(run, 'app-before-restart.txt'))
  shell('app.ps1', '-Action', 'Stop', '-Port', port); shell('mysql.ps1', '-Action', 'Stop')
  shell('mysql.ps1', '-Action', 'Start'); shell('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await applicant.context.request.get(base + '/api/my/participations')).status(), 401)
  for (const actor of [owner, applicant, other]) { await actor.page.goto(base + '/login'); await login(actor.page, actor.username) }
  for (const saved of preserved) {
    const api = endpoint(saved.id), own = api + '/my-participation'
    assert.deepEqual(await get(applicant, own), saved.mine)
    assert.deepEqual(await get(applicant, own + '/history'), saved.history)
    const reapply = await write(applicant, api + '/registrations', saved.latestBody, saved.latestKey)
    assert.equal(reapply.status(), 201); assert.equal(reapply.headers()['idempotency-replayed'], 'true')
    assert.equal((await data(reapply)).attempt.attemptId, saved.mine.currentAttempt.attemptId)
    assert.deepEqual(await data(await write(applicant, api + '/registrations', saved.firstBody, saved.firstKey)), saved.first)
    const ended = await write(saved.endingOwner ? owner : applicant, saved.endingPath, saved.endingBody, saved.endingKey)
    assert.equal(ended.status(), 200); assert.equal(ended.headers()['idempotency-replayed'], 'true')
    assert.deepEqual(await get(applicant, own), saved.mine)
  }
  await applicant.page.goto(base + '/my/participations'); await applicant.page.locator('.participation-record').first().waitFor()
  await applicant.page.reload(); await applicant.page.locator('.participation-record').first().waitFor()
  const allAfter = await get(applicant, '/api/my/participations')
  const stable = data => data.items.map(r => ({ id: r.activity.activityId, latestSubmittedAt: r.latestSubmittedAt, own: r.myParticipation }))
  assert.deepEqual(stable(allAfter), stable(allBefore)); assert.deepEqual(errors, [])
  console.log('PASS: natural cutoff readonly history; app/MySQL restart; old Session 401; relogin; all rounds/reasons/order/current pointers/old and new receipts retained')
} catch (error) { failure = String(error?.stack ?? error); console.error(failure); process.exitCode = 1 }
finally {
  await writeFile(path.join(run, 'browser-results.json'), JSON.stringify({ verifiedAt: new Date().toISOString(), database: 'campus_event_test', browser: 'installed Microsoft Edge', base, cases, naturalClosedReadonlyHistory: !failure, normalRestart: !failure, errors, failure }, null, 2))
  for (const c of contexts) await c.close()
  await browser.close()
}
