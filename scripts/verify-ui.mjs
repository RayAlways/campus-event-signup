import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'
const project = fileURLToPath(new URL('../', import.meta.url))
const require = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = require('playwright-core')
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081', base = 'http://127.0.0.1:' + port
assert.equal(JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8')).testDatabase, true, 'UI verification requires the independent test database')
const run = path.join(project, '.local/run/ui-refresh'), profile = path.join(project, '.local/tmp', 'ui-refresh-' + Date.now())
await mkdir(run, { recursive: true }); await mkdir(profile, { recursive: true })
const browser = await chromium.launchPersistentContext(profile, {
  executablePath: process.env.CAMPUS_BROWSER_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true, viewport: { width: 1440, height: 1000 },
})
const page = await browser.newPage(), errors = [], viewports = [], contrastChecks = []
page.on('pageerror', error => errors.push(error.message))
const username = 'uiview_' + Date.now(), password = 'ui-verification-password'
async function response(method, endpoint, action) {
  const wait = page.waitForResponse(r => r.url() === base + endpoint && r.request().method() === method)
  await action(); return await wait
}
async function capture(name, width = 1440) {
  await page.setViewportSize({ width, height: 1000 })
  await page.evaluate(() => document.fonts.ready)
  const box = await page.evaluate(() => ({ width: innerWidth, scrollWidth: document.documentElement.scrollWidth }))
  assert.ok(box.scrollWidth <= box.width, 'Desktop layout overflow at ' + width)
  viewports.push({ page: name, ...box })
  await page.evaluate(() => { document.activeElement?.blur(); window.scrollTo(0, 0) })
  await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))))
  if (name === 'register-1440' || name === 'detail-1440') {
    const selector = name === 'register-1440' ? '#username-help' : '.description'
    const color = await page.locator(selector).evaluate(element => getComputedStyle(element).color)
    const rgb = color.match(/[0-9.]+/g).slice(0,3).map(Number).map(x => x / 255)
    const linear = rgb.map(x => x <= .04045 ? x / 12.92 : ((x + .055) / 1.055) ** 2.4)
    const ratio = 1.05 / (linear[0] * .2126 + linear[1] * .7152 + linear[2] * .0722 + .05)
    assert.ok(ratio >= 4.5, 'Instruction/body text contrast must remain readable')
    contrastChecks.push({ selector, color, against: 'white panel', ratio })
  }
  await page.screenshot({ path: path.join(run, name + '.png'), fullPage: false, animations: 'disabled' })
}
const local = instant => new Date(instant + 8 * 3600000).toISOString().slice(0,16)
try {
  await page.goto(base + '/login'); await page.locator('#username').waitFor(); await capture('login-1440')
  await page.goto(base + '/register'); await page.locator('#nickname').waitFor(); await capture('register-1440')
  await page.locator('#username').fill(username); await page.locator('#nickname').fill('界面验证同学'); await page.locator('#password').fill(password)
  assert.equal((await response('POST','/api/auth/register',()=>page.getByRole('button',{name:'注册账号',exact:true}).click())).status(),201)
  await page.goto(base + '/login'); await page.locator('#username').fill(username); await page.locator('#password').fill(password)
  assert.equal((await response('POST','/api/auth/login',()=>page.getByRole('button',{name:'登录',exact:true}).click())).status(),200)
  await page.locator('[data-session-user]').waitFor(); await page.goto(base + '/drafts')
  assert.equal((await response('POST','/api/activities/drafts',()=>page.getByRole('button',{name:'保存草稿',exact:true}).click())).status(),201)
  await page.locator('#title').fill('周末读书交流会'); await page.locator('#description').fill('带一本最近喜欢的书，一起交换阅读感受。\n请提前准备一段想与同学分享的内容。')
  await page.locator('#location').fill('图书馆二楼研讨室'); await page.locator('#capacity').fill('24')
  await page.locator('#enrollmentMode').selectOption('APPROVAL_REQUIRED'); await page.locator('#exitPolicy').selectOption('FREE')
  const t = Date.now(); await page.locator('#registrationOpensAt').fill(local(t - 3600000)); await page.locator('#registrationClosesAt').fill(local(t + 86400000))
  await page.locator('#startsAt').fill(local(t + 2 * 86400000)); await page.locator('#endsAt').fill(local(t + 2 * 86400000 + 7200000))
  assert.equal(await page.getByRole('button',{name:'发布活动',exact:true}).isDisabled(),true)
  const savedPromise = page.waitForResponse(r=>r.url().endsWith('/draft') && r.request().method()==='PUT')
  await page.getByRole('button',{name:'保存草稿',exact:true}).click(); const saved=await savedPromise;assert.equal(saved.status(),200)
  const draft=(await saved.json()).data, id=draft.activityId
  await page.getByRole('button',{name:'周末读书交流会',exact:true}).waitFor()
  await capture('workspace-1440'); await capture('workspace-1280',1280)
  await page.reload(); await page.getByRole('button',{name:'周末读书交流会',exact:true}).click(); await page.locator('#title').waitFor()
  await page.waitForFunction(()=>document.querySelector('#title')?.value==='周末读书交流会')
  const published=await response('POST','/api/activities/'+id+'/publish',()=>page.getByRole('button',{name:'发布活动',exact:true}).click())
  assert.equal(published.status(),200); await page.getByRole('link',{name:'查看公开详情',exact:true}).click()
  await page.getByRole('heading',{name:'周末读书交流会',exact:true}).waitFor()
  assert.equal((await response('POST','/api/auth/logout',()=>page.getByRole('button',{name:'退出登录',exact:true}).click())).status(),200)
  await page.waitForFunction(()=>!document.querySelector('[data-session-user]'))
  await page.reload(); await page.getByRole('heading',{name:'周末读书交流会',exact:true}).waitFor()
  await capture('detail-1440'); await capture('detail-1280',1280)
  assert.equal(await page.locator('article').getByText('自由退出',{exact:true}).count(),1)
  assert.equal(await page.locator('article').getByText('发起者审核',{exact:true}).count(),1)
  assert.deepEqual(errors,[])
  await writeFile(path.join(run,'browser.json'),JSON.stringify({ verifiedAt:new Date().toISOString(),base,browser:'installed Microsoft Edge',
    desktopOnly:true,viewports,contrastChecks,registration:201,login:200,emptyDraft:201,save:200,unsavedPublicationBlocked:true,
    refreshRestored:true,publish:200,logout:200,anonymousDetail:true,independentModesPreserved:true,pageErrors:errors },null,2))
  console.log('Desktop UI at 1280/1440, registration, login, draft editing, publication, logout and anonymous details passed.')
} finally { await browser.close() }
