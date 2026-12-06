import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile } from 'node:fs/promises'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'
const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081', base = 'http://127.0.0.1:' + port
const run = path.join(project, '.local/run')
assert.equal(JSON.parse(await readFile(path.join(run, 'app-' + port + '.json'), 'utf8')).testDatabase, true, 'Only the independent test database can be restarted')
const profile = path.join(project, '.local/tmp', 'publish-page-' + Date.now())
await mkdir(profile, { recursive: true })
const browser = await chromium.launchPersistentContext(profile, {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', headless: true,
})
const page = await browser.newPage(), errors = []
page.on('pageerror', error => errors.push(error.message))
const username = 'publishui_' + Date.now(), password = 'publication-browser-test-password'
const localTime = value => new Date(value + 8 * 3600000).toISOString().slice(0, 16)
function withoutReadTime(data) { const { serverTime, ...stable } = data; return stable }
async function response(method, endpoint, action) {
  const waiting = page.waitForResponse(r => r.url() === base + endpoint && r.request().method() === method)
  await action(); return await waiting
}
async function login() {
  await page.goto(base + '/login')
  await page.locator('#username').fill(username); await page.locator('#password').fill(password)
  assert.equal((await response('POST', '/api/auth/login', () => page.getByRole('button', { name: '登录', exact: true }).click())).status(), 200)
  await page.locator('[data-session-user]').waitFor()
}
let anonymous
try {
  await page.goto(base + '/register')
  await page.locator('#username').fill(username); await page.locator('#nickname').fill('发布验证同学'); await page.locator('#password').fill(password)
  assert.equal((await response('POST', '/api/auth/register', () => page.getByRole('button', { name: '注册账号', exact: true }).click())).status(), 201)
  await login(); await page.goto(base + '/drafts')
  const created = await response('POST', '/api/activities/drafts', () => page.getByRole('button', { name: '保存草稿', exact: true }).click())
  assert.equal(created.status(), 201); const draft = (await created.json()).data, id = draft.activityId
  await page.getByRole('button', { name: '发布活动', exact: true }).waitFor()
  assert.equal((await response('POST', '/api/activities/' + id + '/publish', () => page.getByRole('button', { name: '发布活动', exact: true }).click())).status(), 400)
  await page.getByRole('alert').filter({ hasText: '请检查草稿内容' }).waitFor()
  anonymous = await browser.browser().newContext()
  const publicEndpoint = base + '/api/activities/' + id
  assert.equal((await anonymous.request.get(publicEndpoint)).status(), 404)
  await page.locator('#title').fill('已发布的校园活动🌱'); await page.locator('#description').fill('<script>window.publicExecuted=1</script>\n活动说明按纯文本展示')
  await page.locator('#location').fill('校园教室一'); await page.locator('#capacity').fill('30')
  await page.locator('#enrollmentMode').selectOption('FIRST_COME_FIRST_SERVED'); await page.locator('#exitPolicy').selectOption('APPROVAL_REQUIRED')
  const time = Date.now(), closes = localTime(time + 48 * 3600000)
  await page.locator('#registrationOpensAt').fill(localTime(time - 3600000))
  await page.locator('#registrationClosesAt').fill(closes); await page.locator('#startsAt').fill(closes)
  assert.equal(await page.getByRole('button', { name: '发布活动', exact: true }).isDisabled(), true)
  assert.equal((await response('PUT', '/api/activities/' + id + '/draft', () => page.getByRole('button', { name: '保存草稿', exact: true }).click())).status(), 200)
  const published = await response('POST', '/api/activities/' + id + '/publish', () => page.getByRole('button', { name: '发布活动', exact: true }).click())
  assert.equal(published.status(), 200)
  const result = (await published.json()).data, originalKey = (await published.request().allHeaders())['idempotency-key']
  const originalBody = JSON.parse(published.request().postData())
  assert.equal(result.activityId, id); assert.equal(result.status, 'PUBLISHED'); assert.equal(result.configVersion, '3')
  await page.getByRole('link', { name: '查看公开详情', exact: true }).click()
  await page.getByRole('heading', { name: '已发布的校园活动🌱', exact: true }).waitFor()
  const anonPage = await anonymous.newPage(); anonPage.on('pageerror', error => errors.push(error.message))
  await anonPage.goto(base + result.detailUrl); await anonPage.getByRole('heading', { name: '已发布的校园活动🌱', exact: true }).waitFor()
  assert.equal(await anonPage.locator('[data-session-user]').count(), 0)
  assert.equal(await anonPage.evaluate(() => window.publicExecuted), undefined)
  assert.equal(await anonPage.getByText('退出须发起者审核', { exact: true }).count(), 1)
  const body = await anonPage.locator('article').innerText()
  assert.equal(body.includes(username), false); assert.equal(body.includes('剩余名额'), false)
  const publicResponse = await anonymous.request.get(publicEndpoint); assert.equal(publicResponse.status(), 200)
  assert.deepEqual(withoutReadTime((await publicResponse.json()).data), withoutReadTime(result))
  await anonPage.screenshot({ path: path.join(run, 'story-1-4-public.png'), fullPage: true })
  execFileSync('pwsh', ['-NoProfile', '-File', path.join(project, 'scripts/app.ps1'), '-Action', 'Restart', '-Port', port],
    { cwd: project, stdio: 'ignore', windowsHide: true, timeout: 90000 })
  assert.equal((await browser.request.get(base + '/api/auth/me')).status(), 401)
  assert.deepEqual(withoutReadTime((await (await anonymous.request.get(publicEndpoint)).json()).data), withoutReadTime(result))
  await login()
  const token = (await (await browser.request.get(base + '/api/auth/csrf')).json()).data
  const replay = await browser.request.post(publicEndpoint + '/publish', { headers: { [token.headerName]: token.token, 'Idempotency-Key': originalKey }, data: originalBody })
  assert.equal(replay.status(), 200); assert.equal(replay.headers()['idempotency-replayed'], 'true'); assert.deepEqual((await replay.json()).data, result)
  assert.equal((await browser.request.get(publicEndpoint + '/draft')).status(), 404)
  assert.equal((await browser.request.post(publicEndpoint + '/publish', { headers: { [token.headerName]: token.token, 'Idempotency-Key': 'new-after-restart-' + Date.now() }, data: originalBody })).status(), 409)
  assert.deepEqual((await (await browser.request.get(base + '/api/me/activity-drafts')).json()).data.items, [])
  assert.deepEqual(errors, [])
  await writeFile(path.join(run, 'story-1-4-browser.json'), JSON.stringify({ verifiedAt: new Date().toISOString(), base,
    database: 'campus_event_test', browser: 'installed Microsoft Edge', registration: 201, login: 200, draftCreate: 201,
    incompletePublish: 400, unsavedEditsBlocked: true, save: 200, publish: 200, activityId: id, configVersion: result.configVersion,
    anonymousDraft: 404, anonymousPublished: 200, publicTextSafe: true, noPrivateAccountFields: true, noInventedCounts: true,
    independentModesAndPolicy: true, normalRestartPreserved: true, oldSessionAfterRestart: 401, originalReceiptAfterRestart: 200,
    freshPublishAfterRestart: 409, draftAfterPublish: 404, draftListAfterPublishEmpty: true, pageErrors: errors }, null, 2))
  console.log('Edge publication, anonymous details, saved-edit protection and normal-restart/receipt persistence passed.')
} finally { if (anonymous) await anonymous.close(); await browser.close() }
