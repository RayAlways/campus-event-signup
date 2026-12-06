import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile, copyFile } from 'node:fs/promises'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'

const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081', base = 'http://127.0.0.1:' + port
const run = path.join(project, '.local/run/story-2-5'), stamp = Date.now()
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true)
await mkdir(run, { recursive: true })
const profile = path.join(project, '.local/tmp', 'withdrawal-' + stamp)
const browser = await chromium.launchPersistentContext(profile, {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const contexts = [], pageErrors = [], password = 'withdrawal-browser-password', cases = [], receipts = []
async function response(page, method, endpoint, action) {
  const wait = page.waitForResponse(r => r.url() === base + endpoint && r.request().method() === method)
  await action(); return await wait
}
async function login(page, username) {
  await page.locator('#username').fill(username); await page.locator('#password').fill(password)
  assert.equal((await response(page, 'POST', '/api/auth/login', () => page.getByRole('button', { name: '登录', exact: true }).click())).status(), 200)
  await page.locator('[data-session-user]').waitFor()
}
async function account(context, prefix) {
  const page = await context.newPage(), username = prefix + '_' + stamp
  page.on('pageerror', e => pageErrors.push(e.message))
  await page.goto(base + '/register'); await page.locator('#username').fill(username)
  await page.locator('#nickname').fill('撤回浏览器验证同学'); await page.locator('#password').fill(password)
  assert.equal((await response(page, 'POST', '/api/auth/register', () => page.getByRole('button', { name: '注册账号', exact: true }).click())).status(), 201)
  await page.goto(base + '/login'); await login(page, username)
  return { context, page, username }
}
async function command(actor, endpoint, body, key = crypto.randomUUID()) {
  const csrf = (await (await actor.context.request.get(base + '/api/auth/csrf')).json()).data
  return await actor.context.request.post(base + endpoint, { headers: { [csrf.headerName]: csrf.token, 'Idempotency-Key': key }, data: body })
}
async function get(actor, endpoint) {
  const r = await actor.context.request.get(base + endpoint); assert.equal(r.status(), 200)
  return (await r.json()).data
}
const api = id => '/api/activities/' + id, own = id => api(id) + '/my-participation'
async function publish(owner, policy) {
  const t = Date.now()
  // Real application endpoints create a short registration window. The server alone closes it.
  const created = await command(owner, '/api/activities/drafts', {
    title: '截止后撤回验证 ' + policy, description: '真实申请、撤回、管理与重启，仅独立测试库。', location: '校园教室', capacity: 2,
    enrollmentMode: 'APPROVAL_REQUIRED', exitPolicy: policy,
    registrationOpensAt: new Date(t - 60000).toISOString(), registrationClosesAt: new Date(t + 12000).toISOString(), startsAt: new Date(t + 3600000).toISOString(),
  })
  assert.equal(created.status(), 201); const id = (await created.json()).data.activityId
  assert.equal((await command(owner, api(id) + '/publish', { expectedConfigVersion: '1' })).status(), 200)
  return id
}
async function management(owner, id) {
  const d = await get(owner, api(id) + '/participation-management'); delete d.activity.serverTime; return d
}
try {
  const owner = await account(browser, 'wdowner')
  for (const policy of ['FREE', 'APPROVAL_REQUIRED']) {
    const context = await browser.browser().newContext({ viewport: { width: 1440, height: 1000 } }); contexts.push(context)
    const applicant = await account(context, policy === 'FREE' ? 'wdfree' : 'wdreview')
    const id = await publish(owner, policy), page = applicant.page
    await page.goto(base + '/activities/' + id)
    assert.equal((await response(page, 'POST', api(id) + '/registrations', () => page.getByRole('button', { name: '提交参加申请', exact: true }).click())).status(), 201)
    await page.locator('.enrollment-pending').waitFor()
    const before = await get(applicant, own(id)), publicBefore = await get(owner, api(id)), attempt = before.currentAttempt
    const deadline = Date.now() + 20000
    while ((await get(owner, api(id))).registrationPhase !== 'CLOSED') {
      assert.ok(Date.now() < deadline, 'Server registration phase never closed')
      await new Promise(resolve => setTimeout(resolve, 250))
    }
    await page.reload(); await page.locator('.enrollment-pending').waitFor()
    await page.getByRole('button', { name: '撤回参加申请', exact: true }).waitFor()
    const endpoint = api(id) + '/registrations/' + attempt.attemptId + '/withdraw'
    let key, body, mutation, posts = 0
    page.on('request', r => { if (r.method() === 'POST' && r.url() === base + endpoint) { posts++; key = r.headers()['idempotency-key']; body = JSON.parse(r.postData()) } })
    if (policy === 'FREE') {
      // Abort only after the real server commits 200; no fabricated response or state.
      await page.route('**' + endpoint, async route => {
        const actual = await route.fetch(); assert.equal(actual.status(), 200); mutation = (await actual.json()).data
        await route.abort('failed')
      }, { times: 1 })
      await page.getByRole('button', { name: '撤回参加申请', exact: true }).click()
    } else {
      // First request is genuinely not delivered. A retry must retain the original key and body.
      await page.route('**' + endpoint, route => route.abort('failed'), { times: 1 })
      await page.getByRole('button', { name: '撤回参加申请', exact: true }).click()
      await page.getByRole('button', { name: '重试原撤回', exact: true }).waitFor()
      const originalKey = key, originalBody = body
      const result = await response(page, 'POST', endpoint, () => page.getByRole('button', { name: '重试原撤回', exact: true }).click())
      assert.equal(result.status(), 200); mutation = (await result.json()).data
      assert.equal(key, originalKey); assert.deepEqual(body, originalBody)
    }
    await page.locator('.enrollment-withdrawn').waitFor()
    assert.equal(await page.getByText('撤回结果暂未确认，请先查询本人结果；重试保留原请求。', { exact: true }).count(), 0)
    assert.equal(posts, policy === 'FREE' ? 1 : 2)
    assert.equal(await page.locator('.withdrawal-button').count(), 0); assert.equal(await page.locator('.enrollment-button').count(), 0)
    const after = await get(applicant, own(id)); assert.equal(after.currentAttempt, null); assert.equal(after.latestAttempt.state, 'WITHDRAWN')
    assert.equal(after.latestAttempt.version, '2'); assert.ok(after.latestAttempt.withdrawnAt)
    assert.equal(after.latestAttempt.submittedAt, attempt.submittedAt); assert.equal(after.latestAttempt.applicationSeq, attempt.applicationSeq)
    const publicAfter = await get(owner, api(id)); assert.equal(publicAfter.confirmedCount, publicBefore.confirmedCount); assert.equal(publicAfter.availableSeats, publicBefore.availableSeats)
    assert.equal(JSON.stringify(publicAfter).includes(applicant.username), false); assert.equal(JSON.stringify(publicAfter).includes('withdrawnAt'), false)
    await page.screenshot({ path: path.join(run, 'withdrawn-' + policy + '.png'), fullPage: false, animations: 'disabled' })
    await owner.page.goto(base + '/activities/' + id + '/participation-management')
    await owner.page.locator('.application-table tbody tr').first().waitFor()
    const row = owner.page.locator('.application-table tbody tr').filter({ hasText: applicant.username })
    assert.ok((await row.textContent()).includes('申请已撤回')); assert.ok((await row.textContent()).includes('历史记录'))
    assert.equal(await row.getByRole('button').count(), 0)
    const managed = await management(owner, id); assert.equal(managed.summary.pendingCount, 0); assert.equal(managed.roster.length, 0)
    await owner.page.screenshot({ path: path.join(run, 'management-' + policy + '.png'), fullPage: false, animations: 'disabled' })
    receipts.push({ applicant, id, endpoint, key, body, mutation, after, managed })
    cases.push({ policy, activityId: id, afterServerRegistrationClosed: true, withdrawnAt: after.latestAttempt.withdrawnAt, posts, responseLoss: policy === 'FREE' ? 'afterActualServer200' : 'beforeDeliveryThenOriginalRetry', currentPointer: null, pendingCount: 0, confirmedCount: publicAfter.confirmedCount })
  }
  for (const stream of ['stdout', 'stderr']) await copyFile(path.join(project, '.local/run/app-' + port + '.' + stream + '.log'), path.join(run, 'app-before-restart.' + stream + '.log'))
  // Ignore child stdio: on Windows a background Java process can inherit a captured pipe.
  const child = { cwd: project, stdio: 'ignore', windowsHide: true, timeout: 60000 }
  execFileSync('pwsh', ['-NoProfile', '-File', path.join(project, 'scripts/app.ps1'), '-Action', 'Stop', '-Port', port], child)
  for (const stream of ['stdout', 'stderr']) await copyFile(path.join(project, '.local/run/app-' + port + '.' + stream + '.log'), path.join(run, 'app-normal-shutdown.' + stream + '.log'))
  execFileSync('pwsh', ['-NoProfile', '-File', path.join(project, 'scripts/app.ps1'), '-Action', 'Start', '-Port', port, '-TestDatabase'], child)
  await writeFile(path.join(run, 'restart.json'), JSON.stringify({ completedAt: new Date().toISOString(), stopExitCode: 0, startExitCode: 0, database: 'campus_event_test' }, null, 2))
  assert.equal((await owner.context.request.get(base + '/api/auth/me')).status(), 401)
  await owner.page.goto(base + '/login'); await login(owner.page, owner.username)
  for (const saved of receipts) {
    const { applicant, id, endpoint, key, body, mutation, after, managed } = saved
    assert.equal((await applicant.context.request.get(base + '/api/auth/me')).status(), 401)
    await applicant.page.goto(base + '/login'); await login(applicant.page, applicant.username)
    await applicant.page.goto(base + '/activities/' + id); await applicant.page.locator('.enrollment-withdrawn').waitFor()
    assert.deepEqual(await get(applicant, own(id)), after); assert.deepEqual(await management(owner, id), managed)
    const replay = await command(applicant, endpoint, body, key)
    assert.equal(replay.status(), 200); assert.equal(replay.headers()['idempotency-replayed'], 'true'); assert.deepEqual((await replay.json()).data, mutation)
    assert.equal((await command(applicant, endpoint, { expectedVersion: '2' })).status(), 409)
  }
  assert.deepEqual(pageErrors, [])
  await writeFile(path.join(run, 'browser.json'), JSON.stringify({ verifiedAt: new Date().toISOString(), database: 'campus_event_test', browser: 'installed Microsoft Edge', base, cases, normalRestart: true, oldSessionsRejected: 401, applicantAndOwnerRelogin: true, originalAttemptsAndClearedPointersAndReceiptsPreserved: true, replayAfterRestart: 200, newKeyOnTerminal: 409, pageErrors }, null, 2))
  console.log('Real Edge withdrawal after server cutoff under both exit policies, lost-response recovery, original retry, management and normal restart passed.')
} finally {
  for (const context of contexts) await context.close()
  await browser.close()
}
