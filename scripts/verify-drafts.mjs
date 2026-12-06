import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile } from 'node:fs/promises'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'
const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081'
const base = 'http://127.0.0.1:' + port
const run = path.join(project, '.local/run')
// Refuse to restart a developer database or an unrelated application.
const appState = JSON.parse(await readFile(path.join(run, 'app-' + port + '.json'), 'utf8'))
assert.equal(appState.testDatabase, true, 'Draft verification requires the independent test database')
const profile = path.join(project, '.local/tmp', 'draft-page-' + Date.now())
await mkdir(profile, { recursive: true })
const browser = await chromium.launchPersistentContext(profile, {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, timezoneId: 'America/New_York',
})
const page = await browser.newPage(), errors = []
page.on('pageerror', error => errors.push(error.message))
const username = 'draftui_' + Date.now(), password = 'draft-browser-test-password'
async function response(method, endpoint, action) {
  const waiting = page.waitForResponse(r => r.url() === base + endpoint && r.request().method() === method)
  await action()
  return await waiting
}
async function login() {
  await page.goto(base + '/login')
  await page.locator('#username').fill(username); await page.locator('#password').fill(password)
  const r = await response('POST', '/api/auth/login', () => page.getByRole('button', { name: '登录', exact: true }).click())
  assert.equal(r.status(), 200); await page.locator('[data-session-user]').waitFor()
}
async function openDraft(id, title) {
  await page.goto(base + '/drafts')
  const item = page.getByRole('button', { name: title, exact: true })
  await item.waitFor()
  const r = await response('GET', '/api/activities/' + id + '/draft', () => item.click())
  assert.equal(r.status(), 200); return (await r.json()).data
}
try {
  await page.goto(base + '/register')
  await page.locator('#username').fill(username); await page.locator('#nickname').fill('草稿验证同学'); await page.locator('#password').fill(password)
  assert.equal((await response('POST', '/api/auth/register', () => page.getByRole('button', { name: '注册账号', exact: true }).click())).status(), 201)
  await login()
  await page.goto(base + '/drafts')
  const created = await response('POST', '/api/activities/drafts', () => page.getByRole('button', { name: '保存草稿', exact: true }).click())
  assert.equal(created.status(), 201)
  const blank = (await created.json()).data, id = blank.activityId
  assert.equal(blank.title, null); assert.equal(blank.enrollmentMode, null); assert.equal(blank.exitPolicy, null)
  await page.getByRole('button', { name: '未命名草稿', exact: true }).waitFor()
  await page.locator('#title').fill('草稿示例🌱'); await page.locator('#description').fill('<script>window.draftExecuted=1</script>\n纯文本说明')
  await page.locator('#capacity').fill('0')
  assert.equal((await response('PUT', '/api/activities/' + id + '/draft', () => page.getByRole('button', { name: '保存草稿', exact: true }).click())).status(), 400)
  assert.equal(await page.locator('#title').inputValue(), '草稿示例🌱')
  await page.getByRole('alert').filter({ hasText: '请检查草稿内容' }).waitFor()
  await page.locator('#capacity').fill('20'); await page.locator('#location').fill(' 教室一 ')
  await page.locator('#enrollmentMode').selectOption('FIRST_COME_FIRST_SERVED'); await page.locator('#exitPolicy').selectOption('APPROVAL_REQUIRED')
  await page.locator('#startsAt').fill('2020-01-01T08:00:00')
  const updated = await response('PUT', '/api/activities/' + id + '/draft', () => page.getByRole('button', { name: '保存草稿', exact: true }).click())
  assert.equal(updated.status(), 200)
  const saved = (await updated.json()).data
  assert.equal(saved.configVersion, '2'); assert.equal(saved.startsAt, '2020-01-01T00:00:00Z'); assert.equal(saved.location, '教室一')
  await page.getByText('草稿已保存，尚未发布。', { exact: true }).waitFor()
  const refreshed = await openDraft(id, '草稿示例🌱')
  const snapshot = { ...saved }; delete snapshot.changed
  assert.deepEqual(refreshed, snapshot)
  assert.equal(await page.locator('#startsAt').inputValue(), '2020-01-01T08:00')
  assert.equal(await page.evaluate(() => window.draftExecuted), undefined)
  await page.screenshot({ path: path.join(run, 'story-1-3-drafts.png'), fullPage: true })
  execFileSync('pwsh', ['-NoProfile', '-File', path.join(project, 'scripts/app.ps1'), '-Action', 'Restart', '-Port', port],
    { cwd: project, stdio: 'ignore', timeout: 90000, windowsHide: true })
  assert.equal((await browser.request.get(base + '/api/auth/me')).status(), 401)
  await login()
  assert.deepEqual(await openDraft(id, '草稿示例🌱'), snapshot)
  assert.deepEqual(errors, [])
  await writeFile(path.join(run, 'story-1-3-browser.json'), JSON.stringify({ checkedAt: new Date().toISOString(), base,
    database: 'campus_event_test', browser: 'installed Microsoft Edge', browserTimezone: 'America/New_York',
    registration: 201, login: 200, emptyCreate: 201, nullsPreserved: true, invalidEdit: 400, inputPreserved: true,
    validEdit: 200, activityId: id, configVersion: saved.configVersion, independentModeAndPolicy: true,
    beijingUtcRoundTrip: true, pureText: true, refreshRestored: true, normalRestartRestored: true, oldSessionRejected: 401,
    pageErrors: errors }, null, 2))
  console.log('Edge draft creation, validation, editing, refresh and normal-restart persistence passed.')
} finally { await browser.close() }
