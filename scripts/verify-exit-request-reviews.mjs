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
const run = path.join(project, '.local/run/story-2-8')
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
    title: '退出审核验证 ' + mode, description: '真实页面、私人退出理由、名单占位与正常重启；仅测试库。', location: '校园教室', capacity: 1,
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
  const owner = await account('reviewowner'), applicant = await account('reviewstudent'), other = await account('reviewother')
  for (const mode of ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED']) {
    const id = await publish(owner, mode), api = endpoint(id), own = api + '/my-participation', requests = api + '/exit-requests'
    const enrolled = await data(await write(applicant, api + '/registrations', { expectedEnrollmentMode: mode }))
    if (mode === 'APPROVAL_REQUIRED') await data(await write(owner, api + '/registrations/' + enrolled.attempt.attemptId + '/approve', { expectedVersion: enrolled.attempt.version }))
    await applicant.page.goto(base + '/activities/' + id); await applicant.page.locator('.exit-request-submit').waitFor()
    await applicant.page.locator('#exit-request-reason').fill('<img src=x onerror="window.privateExitReason=1">临时有事')
    await applicant.page.locator('.exit-request-submit').click(); await applicant.page.getByText('报名成功，退出待审核', { exact: true }).waitFor()
    const first = await get(applicant, own), q = first.currentExitRequest, reject = requests + '/' + q.exitRequestId + '/reject'
    await owner.page.goto(base + '/activities/' + id + '/participation-management')
    await owner.page.getByRole('button', { name: '退出申请', exact: true }).click(); await owner.page.locator('.exit-review-reject').waitFor()
    const stale = await owner.context.newPage(); await stale.goto(base + '/activities/' + id + '/participation-management')
    await stale.getByRole('button', { name: '退出申请', exact: true }).click()
    await stale.locator('.exit-review-approve').click(); await stale.locator('.exit-review-submit').waitFor()
    for (let i = 0; i < 50; i++) { if ((await get(owner, api)).registrationPhase === 'CLOSED') break; await new Promise(r => setTimeout(r, 200)) }
    assert.equal((await get(owner, api)).registrationPhase, 'CLOSED')
    let firstKey, firstBody, posts = 0, sameCommand = true
    owner.page.on('request', r => {
      if (r.method() === 'POST' && r.url() === base + reject) {
        posts++; const key = r.headers()['idempotency-key'], body = r.postData()
        if (!firstKey) { firstKey = key; firstBody = body } else sameCommand &&= firstKey === key && firstBody === body
      }
    })
    await owner.page.route('**' + reject, async route => {
      if (mode === 'FIRST_COME_FIRST_SERVED') assert.equal((await route.fetch()).status(), 200)
      await route.abort('failed')
    }, { times: 1 })
    await owner.page.locator('.exit-review-reject').click(); await owner.page.locator('.exit-review-submit').click()
    if (mode === 'APPROVAL_REQUIRED') {
      await owner.page.getByText('结果尚未确认，保留原审核请求；重试前先重新读取。', { exact: true }).waitFor()
      await owner.page.route('**' + requests, route => route.abort('failed'), { times: 1 })
      await owner.page.locator('.exit-review-submit').click()
      await owner.page.locator('.exit-requests-table').waitFor({ state: 'hidden' }); await owner.page.locator('.exit-review-submit:not([disabled])').waitFor()
      assert.equal(posts, 1)
      await owner.page.locator('.exit-review-submit').click()
    }
    await owner.page.getByText('退出申请已拒绝，继续参加活动', { exact: true }).waitFor()
    assert.equal(posts, mode === 'FIRST_COME_FIRST_SERVED' ? 1 : 2); assert.equal(sameCommand, true)
    await applicant.page.locator('.own-state-refresh').click()
    await applicant.page.getByText('退出申请已拒绝，报名仍然有效', { exact: true }).waitFor()
    assert.equal(await applicant.page.locator('.exit-request-submit').count(), 1)
    assert.equal((await get(owner, api)).confirmedCount, 1)
    await applicant.page.screenshot({ path: path.join(run, mode + '-rejected.png'), fullPage: true, animations: 'disabled' })
    await applicant.page.locator('#exit-request-reason').fill('再次申请：临时无法参加'); await applicant.page.locator('.exit-request-submit').click()
    await applicant.page.getByText('报名成功，退出待审核', { exact: true }).waitFor()
    const next = (await get(applicant, own)).currentExitRequest; assert.notEqual(next.exitRequestId, q.exitRequestId)
    let stalePosts = 0; stale.on('request', r => { if (r.method() === 'POST' && r.url().includes('/exit-requests/')) stalePosts++ })
    await stale.locator('.exit-review-submit').click()
    await stale.getByText('退出申请已拒绝，继续参加活动', { exact: true }).waitFor()
    assert.equal(stalePosts, 0); assert.equal((await get(applicant, own)).currentExitRequest.exitRequestId, next.exitRequestId); await stale.close()
    await owner.page.locator('.exit-requests-refresh').click(); await owner.page.locator('.exit-review-approve').waitFor()
    await owner.page.locator('.exit-review-approve').click()
    await owner.page.screenshot({ path: path.join(run, mode + '-confirm.png'), fullPage: true, animations: 'disabled' })
    const approve = requests + '/' + next.exitRequestId + '/approve'
    let approveKey, approveBody
    owner.page.on('request', r => { if (r.method() === 'POST' && r.url() === base + approve) { approveKey = r.headers()['idempotency-key']; approveBody = JSON.parse(r.postData()) } })
    assert.equal((await response(owner.page, approve, () => owner.page.locator('.exit-review-submit').click())).status(), 200)
    await owner.page.getByText('退出已通过，已退出活动', { exact: true }).waitFor()
    await owner.page.locator('[data-summary="confirmed"]').filter({ hasText: '0' }).waitFor()
    await applicant.page.locator('.own-state-refresh').click()
    await applicant.page.getByText('退出申请已通过，已退出活动', { exact: true }).waitFor()
    const exited = await get(applicant, own)
    assert.equal(exited.hasParticipation, false); assert.equal(exited.currentAttempt, null); assert.equal(exited.currentExitRequest, null)
    assert.equal(exited.latestAttempt.state, 'EXITED'); assert.equal(exited.latestExitRequest.state, 'APPROVED'); assert.ok(exited.latestExitRequest.reviewedAt)
    assert.equal(exited.latestExitRequest.reviewedAt, exited.latestAttempt.exitedAt)
    assert.equal((await get(owner, api)).confirmedCount, 0); assert.equal((await get(owner, api)).availableSeats, 1)
    assert.equal((await get(owner, api + '/participation-management')).roster.length, 0)
    assert.equal((await other.context.request.get(base + requests)).status(), 403)
    assert.equal((await get(other, own)).latestExitRequest, null); assert.equal(JSON.stringify(await get(other, api)).includes('临时有事'), false)
    assert.equal(await owner.page.locator('.exit-request-reason img').count(), 0)
    assert.equal(await applicant.page.evaluate(() => typeof window.privateExitReason), 'undefined')
    await applicant.page.screenshot({ path: path.join(run, mode + '-approved.png'), fullPage: true, animations: 'disabled' })
    preserved.push({ id, own: exited, exits: await get(owner, requests), reject, rejectKey: firstKey, rejectBody: JSON.parse(firstBody), approve, approveKey, approveBody })
    cases.push({ mode, activityId: id, registrationClosed: true, rejectPosts: posts, sameKeyAndBodyOnRetry: sameCommand, failedPreQueryDoesNotPost: mode === 'APPROVAL_REQUIRED', staleOwnerPagePosts: stalePosts, rejectionKeepsSeat: true, reapplicationCreatesNewRequest: true, approvalReleasesOneSeat: true, privateReasonPureText: true })
    console.log('PASS: ' + mode + ' reject / retain seat / resubmit / stale owner / approve / release seat / privacy')
  }
  await copyFile(path.join(project, '.local/run/app-' + port + '.stdout.log'), path.join(run, 'app-before-restart.txt'))
  shell('app.ps1', '-Action', 'Stop', '-Port', port); shell('mysql.ps1', '-Action', 'Stop')
  shell('mysql.ps1', '-Action', 'Start'); shell('app.ps1', '-Action', 'Start', '-Port', port, '-TestDatabase')
  assert.equal((await applicant.context.request.get(base + '/api/auth/me')).status(), 401)
  for (const actor of [owner, applicant, other]) { await actor.page.goto(base + '/login'); await login(actor.page, actor.username) }
  for (const saved of preserved) {
    assert.deepEqual(await get(applicant, endpoint(saved.id) + '/my-participation'), saved.own)
    assert.deepEqual(await get(owner, endpoint(saved.id) + '/exit-requests'), saved.exits)
    for (const action of ['approve', 'reject']) {
      const replay = await write(owner, saved[action], saved[action + 'Body'], saved[action + 'Key'])
      assert.equal(replay.status(), 200); assert.equal(replay.headers()['idempotency-replayed'], 'true')
    }
    assert.deepEqual(await get(applicant, endpoint(saved.id) + '/my-participation'), saved.own)
    assert.equal((await get(owner, endpoint(saved.id))).confirmedCount, 0)
  }
  assert.deepEqual(errors, [])
  console.log('PASS: normal app/MySQL restart, old Session 401, relogin, review results/times/pointers/parent audit/history/receipts preserved')
} catch (error) { failure = String(error?.stack ?? error); console.error(failure); process.exitCode = 1 }
finally {
  await writeFile(path.join(run, 'browser-results.json'), JSON.stringify({ verifiedAt: new Date().toISOString(), database: 'campus_event_test', browser: 'installed Microsoft Edge', base, cases, normalRestart: !failure, errors, failure }, null, 2))
  for (const c of contexts) await c.close()
  await browser.close()
}
