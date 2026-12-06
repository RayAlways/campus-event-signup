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
const run = path.join(project, '.local/run/story-2-7')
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
  await page.locator('#username').fill(username); await page.locator('#nickname').fill('退出申请验证同学'); await page.locator('#password').fill(password)
  assert.equal((await response(page, '/api/auth/register', () => page.getByRole('button', { name: '注册账号', exact: true }).click())).status(), 201)
  await page.goto(base + '/login'); await login(page, username)
  return { context, page, username }
}
async function publish(owner, mode) {
  const now = Date.now(), activity = await data(await write(owner, '/api/activities/drafts', {
    title: '受限退出申请验证 ' + mode, description: '真实页面、私人退出理由、名单占位与正常重启；仅测试库。', location: '校园教室', capacity: 1,
    enrollmentMode: mode, exitPolicy: 'APPROVAL_REQUIRED', registrationOpensAt: new Date(now - 60000).toISOString(),
    registrationClosesAt: new Date(now + 6000).toISOString(), startsAt: new Date(now + 3600000).toISOString(),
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
  const owner = await account('erowner'), applicant = await account('erstudent'), other = await account('erother')
  for (const mode of ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED']) {
    const id = await publish(owner, mode), api = endpoint(id), own = api + '/my-participation'
    const enrolled = await data(await write(applicant, api + '/registrations', { expectedEnrollmentMode: mode }))
    if (mode === 'APPROVAL_REQUIRED') await data(await write(owner, api + '/registrations/' + enrolled.attempt.attemptId + '/approve', { expectedVersion: enrolled.attempt.version }))
    await applicant.page.goto(base + '/activities/' + id); await applicant.page.locator('.exit-request-submit').waitFor()
    for (let i = 0; i < 50; i++) { if ((await get(owner, api)).registrationPhase === 'CLOSED') break; await new Promise(r => setTimeout(r, 200)) }
    assert.equal((await get(owner, api)).registrationPhase, 'CLOSED')
    const before = await get(applicant, own), create = api + '/registrations/' + before.currentAttempt.attemptId + '/exit-requests'
    const secret = '<img src=x onerror="window.privateExitReason=1">临时有事 ' + mode
    const stale = await applicant.context.newPage(); await stale.goto(base + '/activities/' + id); await stale.locator('.exit-request-submit').waitFor()
    let firstKey, firstBody, latestKey, latestBody, createPosts = 0, repeatedSameCommand = true
    applicant.page.on('request', r => {
      if (r.method() === 'POST' && r.url() === base + create) {
        createPosts++; const key = r.headers()['idempotency-key'], body = r.postData(); latestKey = key; latestBody = body
        if (!firstKey) { firstKey = key; firstBody = body } else if (mode === 'APPROVAL_REQUIRED' && createPosts <= 2) repeatedSameCommand &&= key === firstKey && body === firstBody
      }
    })
    await applicant.page.route('**' + create, async route => {
      if (mode === 'FIRST_COME_FIRST_SERVED') assert.equal((await route.fetch()).status(), 201)
      await route.abort('failed')
    }, { times: 1 })
    await applicant.page.locator('#exit-request-reason').fill(secret); await applicant.page.locator('.exit-request-submit').click()
    if (mode === 'APPROVAL_REQUIRED') {
      await applicant.page.getByText('结果尚未确认，保留原请求；重试前先查询本人状态。', { exact: true }).waitFor()
      await applicant.page.route('**' + own, route => route.abort('failed'), { times: 1 })
      await applicant.page.locator('.exit-request-submit').click(); await applicant.page.getByText('暂时无法确认本人状态，请重新查询。', { exact: true }).waitFor()
      assert.equal(createPosts, 1)
      await applicant.page.locator('.exit-request-submit').click()
    }
    await applicant.page.getByText('报名成功，退出待审核', { exact: true }).waitFor()
    assert.ok(firstKey); assert.equal(createPosts, mode === 'FIRST_COME_FIRST_SERVED' ? 1 : 2); assert.equal(repeatedSameCommand, true)
    assert.equal(await applicant.page.locator('.exit-request-reason img').count(), 0)
    assert.equal(await applicant.page.evaluate(() => typeof window.privateExitReason), 'undefined')
    let stalePosts = 0; stale.on('request', r => { if (r.method() === 'POST' && r.url() === base + create) stalePosts++ })
    await stale.locator('#exit-request-reason').fill('旧页原因'); await stale.locator('.exit-request-submit').click()
    await stale.getByText('报名成功，退出待审核', { exact: true }).waitFor(); assert.equal(stalePosts, 0); await stale.close()
    const pending = await get(applicant, own), q = pending.currentExitRequest
    assert.equal(pending.currentAttempt.state, 'CONFIRMED'); assert.equal(pending.hasParticipation, true); assert.equal(q.reason, secret.trim())
    assert.equal(pending.currentAttempt.submittedAt, before.currentAttempt.submittedAt); assert.equal(pending.currentAttempt.applicationSeq, before.currentAttempt.applicationSeq)
    assert.equal((await write(owner, create, { expectedVersion: pending.currentAttempt.version, reason: '代操作' })).status(), 404)
    assert.equal((await other.context.request.get(base + api + '/exit-requests')).status(), 403)
    assert.equal((await get(other, own)).currentExitRequest, null); assert.equal(JSON.stringify(await get(other, api)).includes('临时有事 ' + mode), false)
    await applicant.page.screenshot({ path: path.join(run, mode + '-pending.png'), fullPage: true, animations: 'disabled' })
    await owner.page.goto(base + '/activities/' + id + '/participation-management')
    await owner.page.getByRole('button', { name: '退出申请', exact: true }).click(); await owner.page.locator('.exit-requests-table').waitFor()
    assert.ok((await owner.page.locator('.exit-requests-table').textContent()).includes(secret)); assert.equal(await owner.page.locator('.exit-requests-table button').count(), 0)
    await owner.page.screenshot({ path: path.join(run, mode + '-owner.png'), fullPage: true, animations: 'disabled' })
    await owner.page.getByRole('button', { name: '当前成功名单（1）', exact: true }).click(); await owner.page.locator('.roster-table').waitFor()
    assert.equal(await owner.page.locator('.roster-table thead th').count(), 3); assert.equal((await owner.page.locator('.roster-table').textContent()).includes(secret), false)
    const withdraw = api + '/exit-requests/' + q.exitRequestId + '/withdraw'
    let withdrawalKey, withdrawalBody
    applicant.page.on('request', r => { if (r.method() === 'POST' && r.url() === base + withdraw) { withdrawalKey = r.headers()['idempotency-key']; withdrawalBody = JSON.parse(r.postData()) } })
    await applicant.page.locator('.exit-request-withdraw').click()
    await applicant.page.getByText('退出申请已撤回，报名仍然有效', { exact: true }).waitFor()
    const withdrawn = await get(applicant, own); assert.equal(withdrawn.currentAttempt.state, 'CONFIRMED'); assert.equal(withdrawn.currentExitRequest, null)
    assert.equal(withdrawn.latestExitRequest.state, 'WITHDRAWN'); assert.ok(withdrawn.latestExitRequest.resolvedAt)
    await applicant.page.locator('#exit-request-reason').fill('更正后原因 ' + mode); await applicant.page.locator('.exit-request-submit').click()
    await applicant.page.getByText('报名成功，退出待审核', { exact: true }).waitFor()
    const latest = await get(applicant, own); assert.notEqual(latest.currentExitRequest.exitRequestId, q.exitRequestId)
    assert.equal((await write(applicant, withdraw, withdrawalBody, withdrawalKey)).status(), 200)
    assert.equal((await write(applicant, withdraw, { expectedVersion: '2' })).status(), 409)
    assert.equal((await get(applicant, own)).currentExitRequest.exitRequestId, latest.currentExitRequest.exitRequestId)
    const publicState = await get(owner, api), managed = await get(owner, api + '/participation-management'), exits = await get(owner, api + '/exit-requests')
    assert.equal(publicState.confirmedCount, 1); assert.equal(publicState.availableSeats, 0)
    assert.equal(managed.summary.pendingCount, 0); assert.equal(managed.roster.length, 1); assert.equal(exits.items.length, 2)
    preserved.push({ id, own: latest, exits, create, latestKey, latestBody: JSON.parse(latestBody), withdraw, withdrawalKey, withdrawalBody }); cases.push({ mode, activityId: id, realRegistrationClosed: true, initialRequestPosts: mode === 'FIRST_COME_FIRST_SERVED' ? 1 : 2, sameKeyOnRetry: mode === 'APPROVAL_REQUIRED' ? repeatedSameCommand : null, stalePagePosts: stalePosts, reasonPureText: true, pendingStillConfirmed: true, oldWithdrawReplayDoesNotClearNewRequest: true, confirmedCount: 1, availableSeats: 0 })
    console.log('PASS: ' + mode + ' request / unknown response / withdraw / resubmit / private reason / unchanged seat')
  }
  await copyFile(path.join(project, '.local/run/app-' + port + '.stdout.log'), path.join(run, 'app-before-restart.txt'))
  shell('app.ps1', '-Action', 'Stop', '-Port', port); shell('mysql.ps1', '-Action', 'Stop')
  shell('mysql.ps1', '-Action', 'Start'); shell('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await applicant.context.request.get(base + '/api/auth/me')).status(), 401)
  for (const actor of [owner, applicant, other]) { await actor.page.goto(base + '/login'); await login(actor.page, actor.username) }
  for (const saved of preserved) {
    assert.deepEqual(await get(applicant, endpoint(saved.id) + '/my-participation'), saved.own)
    assert.deepEqual(await get(owner, endpoint(saved.id) + '/exit-requests'), saved.exits)
    assert.equal((await get(owner, endpoint(saved.id))).confirmedCount, 1)
    const replay = await write(applicant, saved.create, saved.latestBody, saved.latestKey)
    assert.equal(replay.status(), 201); assert.equal(replay.headers()['idempotency-replayed'], 'true')
    assert.equal((await data(replay)).exitRequest.exitRequestId, saved.own.currentExitRequest.exitRequestId)
    assert.equal((await write(applicant, saved.withdraw, saved.withdrawalBody, saved.withdrawalKey)).status(), 200)
    assert.equal((await get(applicant, endpoint(saved.id) + '/my-participation')).currentExitRequest.exitRequestId, saved.own.currentExitRequest.exitRequestId)
  }
  assert.deepEqual(errors, [])
  console.log('PASS: normal app/MySQL restart, old Session 401, real relogin, parent versions / pointers / reasons / timestamps / history preserved')
} catch (error) { failure = String(error?.stack ?? error); console.error(failure); process.exitCode = 1 }
finally {
  await writeFile(path.join(run, 'browser-results.json'), JSON.stringify({ verifiedAt: new Date().toISOString(), database: 'campus_event_test', browser: 'installed Microsoft Edge', base, cases, normalRestart: !failure, errors, failure }, null, 2))
  for (const c of contexts) await c.close()
  await browser.close()
}
