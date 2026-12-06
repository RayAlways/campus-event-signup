import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile } from 'node:fs/promises'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'
const project=fileURLToPath(new URL('../',import.meta.url)),require=createRequire(new URL('../frontend/package.json',import.meta.url))
const { chromium }=require('playwright-core')
const port=process.env.CAMPUS_VERIFY_PORT??'8081',base='http://127.0.0.1:'+port,run=path.join(project,'.local/run/story-1-5')
assert.equal(JSON.parse(await readFile(path.join(project,'.local/run/app-'+port+'.json'),'utf8')).testDatabase,true,'Only the independent test database is verified/restarted')
const profile=path.join(project,'.local/tmp','public-activities-'+Date.now());await mkdir(profile,{recursive:true});await mkdir(run,{recursive:true})
const browser=await chromium.launchPersistentContext(profile,{executablePath:process.env.CAMPUS_BROWSER_PATH??'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true,timezoneId:'America/New_York',viewport:{width:1440,height:1000}})
const page=await browser.newPage(),errors=[];page.on('pageerror',e=>errors.push(e.message))
const username='discover_'+Date.now(),password='discovery-browser-password',title='校园读书交流会_'+Date.now()
const local=t=>new Date(t+8*3600000).toISOString().slice(0,16)
const stable=data=>{const {serverTime,registrationPhase,hasStarted,hasEnded,...durable}=data;return durable}
async function response(method,endpoint,action){const wait=page.waitForResponse(r=>r.url()===base+endpoint&&r.request().method()===method);await action();return await wait}
async function snapshot(){const r=await browser.request.get(base+'/api/activities');assert.equal(r.status(),200);assert.ok(r.headers()['cache-control'].includes('no-store'));return(await r.json()).data.items}
async function screenshot(name,width=1440){await page.setViewportSize({width,height:1000});await page.evaluate(()=>{document.activeElement?.blur();scrollTo(0,0)});assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));await page.screenshot({path:path.join(run,name+'.png'),fullPage:false,animations:'disabled'})}
try{
  await page.goto(base+'/register');await page.locator('#username').fill(username);await page.locator('#nickname').fill('活动发现验证同学');await page.locator('#password').fill(password)
  assert.equal((await response('POST','/api/auth/register',()=>page.getByRole('button',{name:'注册账号',exact:true}).click())).status(),201)
  await page.goto(base+'/login');await page.locator('#username').fill(username);await page.locator('#password').fill(password)
  assert.equal((await response('POST','/api/auth/login',()=>page.getByRole('button',{name:'登录',exact:true}).click())).status(),200);await page.locator('[data-session-user]').waitFor()
  await page.goto(base+'/drafts');const created=await response('POST','/api/activities/drafts',()=>page.getByRole('button',{name:'保存草稿',exact:true}).click());assert.equal(created.status(),201)
  const id=(await created.json()).data.activityId
  await page.locator('#title').fill(title);await page.locator('#description').fill('这是由真实发布流程创建的浏览器测试活动。\n欢迎了解活动安排。')
  await page.locator('#location').fill('校园图书馆');await page.locator('#capacity').fill('16');await page.locator('#enrollmentMode').selectOption('FIRST_COME_FIRST_SERVED');await page.locator('#exitPolicy').selectOption('APPROVAL_REQUIRED')
  const t=Date.now();await page.locator('#registrationOpensAt').fill(local(t-3600000));await page.locator('#registrationClosesAt').fill(local(t+86400000));await page.locator('#startsAt').fill(local(t+2*86400000))
  assert.equal((await response('PUT','/api/activities/'+id+'/draft',()=>page.getByRole('button',{name:'保存草稿',exact:true}).click())).status(),200)
  assert.equal((await response('POST','/api/activities/'+id+'/publish',()=>page.getByRole('button',{name:'发布活动',exact:true}).click())).status(),200)
  const token=(await(await browser.request.get(base+'/api/auth/csrf')).json()).data
  const privateResponse=await browser.request.post(base+'/api/activities/drafts',{headers:{[token.headerName]:token.token,'Idempotency-Key':'private-discovery-'+Date.now()},data:{title:'私有草稿不可公开_'+Date.now()}})
  assert.equal(privateResponse.status(),201);const privateId=(await privateResponse.json()).data.activityId
  assert.equal((await response('POST','/api/auth/logout',()=>page.getByRole('button',{name:'退出登录',exact:true}).click())).status(),200)
  await browser.addCookies([{name:'JSESSIONID',value:'expired-discovery-cookie',url:base,httpOnly:true,sameSite:'Lax'}])
  await page.goto(base+'/');await page.getByRole('heading',{name:'活动广场',exact:true}).waitFor();assert.ok(page.url().endsWith('/activities'))
  await page.getByRole('link',{name:'查看活动：'+title,exact:true}).waitFor()
  const before=await snapshot(),own=before.find(x=>x.activityId===id);assert.ok(own);assert.equal(own.confirmedCount,0);assert.equal(own.availableSeats,16);assert.ok(before.every(x=>x.activityId!==privateId))
  assert.equal((await browser.request.get(base+'/api/activities/'+privateId)).status(),404);assert.equal((await browser.request.get(base+'/api/auth/me')).status(),401)
  const fullApproval=before.find(x=>x.availableSeats===0&&x.enrollmentMode==='APPROVAL_REQUIRED'&&x.registrationPhase==='OPEN'&&!x.hasStarted)
  const fullFirst=before.find(x=>x.availableSeats===0&&x.enrollmentMode==='FIRST_COME_FIRST_SERVED'&&x.registrationPhase==='OPEN'&&!x.hasStarted)
  assert.ok(fullApproval&&fullFirst,'Real SQL read fixtures for both full modes must exist')
  assert.ok((await page.getByRole('link',{name:'查看活动：'+fullApproval.title,exact:true}).innerText()).includes('仍可提交待审核申请'))
  assert.ok((await page.getByRole('link',{name:'查看活动：'+fullFirst.title,exact:true}).innerText()).includes('名额已满'))
  await screenshot('list-1440');await screenshot('list-1280',1280)
  assert.equal((await response('GET','/api/activities',()=>page.getByRole('button',{name:'刷新活动',exact:true}).click())).status(),200)
  await page.getByRole('link',{name:'查看活动：'+title,exact:true}).click();await page.getByRole('heading',{name:title,exact:true}).waitFor()
  assert.ok((await page.locator('.capacity-value').innerText()).includes('16'));assert.equal(await page.locator('[data-session-user]').count(),0)
  await screenshot('detail-1440')
  execFileSync('pwsh',['-NoProfile','-File',path.join(project,'scripts/app.ps1'),'-Action','Restart','-Port',port],{cwd:project,stdio:'ignore',windowsHide:true,timeout:90000})
  const after=await snapshot();assert.deepEqual(after.map(stable),before.map(stable));const afterOwn=after.find(x=>x.activityId===id);assert.notEqual(afterOwn.serverTime,own.serverTime)
  await page.reload();await page.getByRole('heading',{name:title,exact:true}).waitFor();assert.ok((await page.locator('.capacity-value').innerText()).includes('16'))
  assert.deepEqual(errors,[])
  await writeFile(path.join(run,'browser.json'),JSON.stringify({verifiedAt:new Date().toISOString(),base,database:'campus_event_test',browser:'installed Microsoft Edge',browserTimezone:'America/New_York',desktopWidths:[1280,1440],
    registration:201,login:200,save:200,publish:200,logout:200,anonymousDiscovery:true,defaultRoute:'/activities',refresh:200,expiredCookieStillPublic:true,
    privateDraftHidden:true,publicPrivateId:404,realZeroConfirmed:true,remainingSeats:16,fullModeHintsFromSqlFixtures:true,noClientClockEligibility:true,
    normalRestartPreservedRowsOrderAndCounts:true,readTimeRefreshed:true,pageErrors:errors},null,2))
  console.log('Public discovery, real seats, full-mode hints, private filtering and normal-restart read persistence passed.')
}finally{await browser.close()}
