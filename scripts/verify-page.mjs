import { createRequire } from 'node:module'
import { mkdir, writeFile, access } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'

const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const run = path.join(project, '.local', 'run')
const profile = path.join(project, '.local', 'tmp', `page-check-${Date.now()}`)
await mkdir(run, { recursive: true })
await mkdir(profile, { recursive: true })
const browserPath = process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
await access(browserPath)
const base = `http://127.0.0.1:${process.env.CAMPUS_VERIFY_PORT ?? '8081'}`
const browser = await chromium.launchPersistentContext(profile, { executablePath: browserPath, headless: true })
const page = await browser.newPage()
const errors = []
page.on('pageerror', error => errors.push(error.message))
let submissions = 0
page.on('request', request => { if (request.url() === `${base}/api/auth/register` && request.method() === 'POST') submissions++ })
const username = `page_${Date.now()}`
const password = 'browser-test-password_1_1'
const responseStatus = async action => {
  const response = page.waitForResponse(response => response.url() === `${base}/api/auth/register` && response.request().method() === 'POST')
  await action()
  return (await response).status()
}
try {
  await page.goto(`${base}/register`)
  await page.getByRole('heading', { name: '创建你的账号' }).waitFor()
  await page.locator('#username').fill('invalid!')
  await page.locator('#nickname').fill('页面验证同学🌱')
  await page.locator('#password').fill(password)
  assert.equal(await responseStatus(() => page.getByRole('button', { name: '注册账号' }).click()), 400)
  await page.locator('#username-error').waitFor()
  assert.equal(await page.locator('#username').inputValue(), 'invalid!')
  assert.equal(await page.locator('#nickname').inputValue(), '页面验证同学🌱')
  await page.locator('#username').fill(username)
  const before = submissions
  assert.equal(await responseStatus(() => page.locator('form').evaluate(form => {
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  })), 201)
  await page.locator('[data-registration-success]').waitFor()
  assert.ok((await page.locator('[data-registration-success]').textContent()).includes('当前尚未登录'))
  assert.equal(submissions, before + 1)
  await page.screenshot({ path: path.join(run, 'story-1-1-page.png'), fullPage: true })
  const savedRequests = submissions
  await page.reload()
  await page.getByRole('heading', { name: '创建你的账号' }).waitFor()
  assert.equal(submissions, savedRequests)
  assert.equal(await page.locator('[data-registration-success]').count(), 0)
  await page.locator('#username').fill(` ${username.toUpperCase()} `)
  await page.locator('#nickname').fill('不应覆盖原昵称')
  await page.locator('#password').fill(password)
  assert.equal(await responseStatus(() => page.getByRole('button', { name: '注册账号' }).click()), 409)
  await page.locator('#username-error').waitFor()
  assert.equal(await page.locator('#nickname').inputValue(), '不应覆盖原昵称')
  const denied = await browser.request.post(`${base}/api/auth/register`, { data: { username: `csrf_${Date.now()}`, nickname: 'CSRF验证', password } })
  assert.equal(denied.status(), 403)
  assert.equal((await denied.json()).error.code, 'CSRF_INVALID')
  const missing = await browser.request.get(`${base}/api/not-a-route`)
  assert.equal(missing.status(), 404)
  assert.equal((await missing.json()).error.code, 'NOT_FOUND')
  const cookies = await browser.cookies(base)
  const session = cookies.find(cookie => cookie.name === 'JSESSIONID')
  assert.equal(session.httpOnly, true)
  assert.equal(session.sameSite, 'Lax')
  assert.deepEqual(errors, [])
  const evidence = { checkedAt: new Date().toISOString(), base, browser: 'installed Microsoft Edge',
    username, invalidStatus: 400, successStatus: 201, duplicateStatus: 409, csrfStatus: 403, api404: 404,
    duplicateSubmissionGuard: true, refreshDidNotResubmit: true, correctableFieldsRetained: true,
    sessionCookie: { httpOnly: session.httpOnly, sameSite: session.sameSite }, pageErrors: errors }
  await writeFile(path.join(run, 'story-1-1-page.json'), JSON.stringify(evidence, null, 2))
  console.log('Real browser registration, validation, duplicate prevention, refresh, cookie and CSRF checks passed.')
} finally {
  await browser.close()
}