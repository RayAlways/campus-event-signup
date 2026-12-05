import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'
const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const run = path.join(project, '.local/run')
const profile = path.join(project, '.local/tmp', 'session-page-' + Date.now())
await mkdir(profile, { recursive: true })
const base = 'http://127.0.0.1:' + (process.env.CAMPUS_VERIFY_PORT ?? '8081')
const browser = await chromium.launchPersistentContext(profile, {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', headless: true,
})
const page = await browser.newPage()
const errors = [], hidden = [], materialReads = []
page.on('pageerror', error => errors.push(error.message))
const username = 'session_' + Date.now(), password = '  browser-original-🌱  '
const failedPassword = 'unique-browser-failed-password_' + Date.now()
hidden.push(password, failedPassword)
page.on('request', request => {
  if (!request.url().startsWith(base + '/api/')) return
  materialReads.push((async () => {
    const headers = await request.allHeaders()
    if (headers['x-csrf-token']) hidden.push(headers['x-csrf-token'])
    for (const part of (headers.cookie ?? '').split(';')) {
      const match = part.trim().match(/^JSESSIONID=(.+)$/)
      if (match) hidden.push(match[1])
    }
    const body = request.postData()
    if (body && headers['content-type']?.includes('application/x-www-form-urlencoded')) {
      const submittedPassword = new URLSearchParams(body).get('password')
      if (submittedPassword) hidden.push(submittedPassword)
    } else if (body && headers['content-type']?.includes('application/json')) {
      const submittedPassword = JSON.parse(body).password
      if (typeof submittedPassword === 'string') hidden.push(submittedPassword)
    }
  })())
})
let submissions = 0
page.on('request', req => { if (req.url() === base + '/api/auth/login' && req.method() === 'POST') submissions++ })
const postStatus = async (route, action) => {
  const pending = page.waitForResponse(response => response.url() === base + '/api/auth/' + route && response.request().method() === 'POST')
  await action(); return (await pending).status()
}
const raw = (route, cookie, token) => fetch(base + route, {
  ...(token ? { method: 'POST' } : {}), headers: { Cookie: cookie, ...(token ? { 'X-CSRF-TOKEN': token } : {}) },
})
try {
  await page.goto(base + '/register')
  await page.locator('#username').fill(username); await page.locator('#nickname').fill('登录浏览器同学🌱')
  await page.locator('#password').fill(password)
  assert.equal(await postStatus('register', () => page.getByRole('button', { name: '注册账号', exact: true }).click()), 201)
  await page.getByText('注册成功', { exact: true }).waitFor()
  await page.getByRole('link', { name: '前往登录', exact: true }).click()
  await page.getByRole('heading', { name: '登录你的账号' }).waitFor()
  await page.locator('#username').fill('!'); await page.locator('#password').fill(failedPassword)
  assert.equal(await postStatus('login', () => page.getByRole('button', { name: '登录', exact: true }).click()), 400)
  await page.locator('#username-error').waitFor()
  await page.locator('#username').fill(username)
  assert.equal(await postStatus('login', () => page.getByRole('button', { name: '登录', exact: true }).click()), 401)
  assert.match(await page.getByRole('alert').innerText(), /用户名或密码错误/)
  const anonymousCookie = (await browser.cookies(base)).find(c => c.name === 'JSESSIONID')
  const oldToken = (await (await browser.request.get(base + '/api/auth/csrf')).json()).data.token
  hidden.push(anonymousCookie.value, oldToken)
  await page.locator('#username').fill(' ' + username.toUpperCase() + ' ')
  await page.locator('#password').fill(password)
  const before = submissions
  assert.equal(await postStatus('login', () => page.getByRole('button', { name: '登录', exact: true }).click()), 200)
  await page.locator('[data-session-user]').waitFor()
  assert.equal(submissions, before + 1)
  const cookie = (await browser.cookies(base)).find(c => c.name === 'JSESSIONID')
  hidden.push(cookie.value)
  assert.notEqual(cookie.value, anonymousCookie.value)
  assert.equal(cookie.httpOnly, true); assert.equal(cookie.sameSite, 'Lax')
  assert.equal((await raw('/api/auth/me', 'JSESSIONID=' + anonymousCookie.value)).status, 401)
  await page.reload(); await page.locator('[data-session-user]').waitFor()
  assert.match(await page.locator('[data-session-user]').innerText(), new RegExp(username))
  assert.equal(submissions, before + 1)
  assert.equal((await browser.request.get(base + '/api/auth/me')).headers()['cache-control'], 'no-store')
  const stale = await browser.request.post(base + '/api/auth/logout', { headers: { 'X-CSRF-TOKEN': oldToken } })
  assert.equal(stale.status(), 403)
  assert.equal((await browser.request.get(base + '/api/auth/me')).status(), 200)
  assert.equal((await browser.request.post(base + '/api/auth/logout')).status(), 403)
  assert.equal((await browser.request.get(base + '/api/auth/logout')).status(), 405)
  assert.equal((await browser.request.get(base + '/api/auth/me')).status(), 200)
  const currentToken = (await (await browser.request.get(base + '/api/auth/csrf')).json()).data.token
  hidden.push(currentToken)
  const absentHandler = await browser.request.post(base + '/api/_test/protected-write', { headers: { 'X-CSRF-TOKEN': currentToken } })
  assert.equal(absentHandler.status(), 404)
  await page.screenshot({ path: path.join(run, 'story-1-2-logged-in.png'), fullPage: true })
  assert.equal(await postStatus('logout', () => page.getByRole('button', { name: '退出登录', exact: true }).click()), 200)
  await page.getByText('已退出登录。', { exact: true }).waitFor()
  assert.equal(await page.locator('[data-session-user]').count(), 0)
  assert.equal((await raw('/api/auth/me', 'JSESSIONID=' + cookie.value)).status, 401)
  assert.equal((await raw('/api/_test/protected-write', 'JSESSIONID=' + cookie.value, currentToken)).status, 403)
  const anonymousToken = (await (await browser.request.get(base + '/api/auth/csrf')).json()).data.token
  hidden.push(anonymousToken)
  assert.equal((await browser.request.post(base + '/api/_test/protected-write', { headers: { 'X-CSRF-TOKEN': anonymousToken } })).status(), 401)
  await page.reload(); await page.getByRole('heading', { name: '登录你的账号' }).waitFor()
  assert.equal(await page.locator('[data-session-user]').count(), 0)
  assert.equal(await page.evaluate(() => Object.keys(localStorage).length), 0)
  assert.equal(await page.evaluate(() => document.cookie.includes('JSESSIONID')), false)
  await page.locator('#username').fill(username); await page.locator('#password').fill(password)
  assert.equal(await postStatus('login', () => page.getByRole('button', { name: '登录', exact: true }).click()), 200)
  await page.locator('[data-session-user]').waitFor()
  assert.deepEqual(errors, [])
  // Drain every asynchronous header/body read before scanning; never persist the collected values.
  for (let index = 0; index < materialReads.length; index++) await materialReads[index]
  const port = process.env.CAMPUS_VERIFY_PORT ?? '8081'
  for (const suffix of ['stdout', 'stderr']) {
    const log = await readFile(path.join(run, 'app-' + port + '.' + suffix + '.log'), 'utf8')
    for (const secret of hidden) assert.equal(log.includes(secret), false, 'Application log disclosed authentication material')
  }
  await writeFile(path.join(run, 'story-1-2-page.json'), JSON.stringify({ checkedAt: new Date().toISOString(),
    base, browser: 'installed Microsoft Edge', registered: 201, invalidInput: 400, wrongPassword: 401, login: 200,
    refreshRestored: true, sessionRotated: true, logout: 200, oldCookieMe: 401, oldCookieWrite: 403,
    anonymousValidCsrfWrite: 401, staleToken: 403, missingToken: 403, getLogout: 405,
    testHandlerAbsent: 404, reLogin: 200, cookie: { httpOnly: true, sameSite: 'Lax' },
    noLocalStorageAuth: true, noReadableSessionCookie: true, actualRequestMaterialCollected: true, secretsAbsentFromLogs: true, pageErrors: errors }, null, 2))
  console.log('Edge login, refresh, logout, old credential rejection, re-login and secret-boundary checks passed.')
} finally { await browser.close() }
