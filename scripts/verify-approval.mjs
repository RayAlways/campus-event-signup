import { createRequire } from 'node:module'
import { mkdir, writeFile, readFile } from 'node:fs/promises'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import assert from 'node:assert/strict'
const project=fileURLToPath(new URL('../',import.meta.url)),require=createRequire(new URL('../frontend/package.json',import.meta.url))
const { chromium }=require('playwright-core')
const port=process.env.CAMPUS_VERIFY_PORT??'8081',base='http://127.0.0.1:'+port,run=path.join(project,'.local/run/story-2-2')
assert.equal(JSON.parse(await readFile(path.join(project,'.local/run/app-'+port+'.json'),'utf8')).testDatabase,true,'Verifier requires the independent test database')
const fullFixture=JSON.parse(await readFile(path.join(project,'.local/run/story-2-2-concurrency.json'),'utf8'))
assert.equal(fullFixture.database,'campus_event_test')
const profile=path.join(project,'.local/tmp','approval-'+Date.now());await mkdir(profile,{recursive:true});await mkdir(run,{recursive:true})
const browser=await chromium.launchPersistentContext(profile,{executablePath:process.env.CAMPUS_BROWSER_PATH??'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true,viewport:{width:1440,height:1000}})
const contexts=[],errors=[],password='approval-browser-password'
async function response(page,method,endpoint,action){const wait=page.waitForResponse(r=>r.url()===base+endpoint&&r.request().method()===method);await action();return await wait}
async function login(page,username){await page.locator('#username').fill(username);await page.locator('#password').fill(password);assert.equal((await response(page,'POST','/api/auth/login',()=>page.getByRole('button',{name:'登录',exact:true}).click())).status(),200);await page.locator('[data-session-user]').waitFor()}
async function account(context,prefix,nickname){const page=await context.newPage();page.on('pageerror',e=>errors.push(e.message));const username=prefix+'_'+Date.now();await page.goto(base+'/register');await page.locator('#username').fill(username);await page.locator('#nickname').fill(nickname);await page.locator('#password').fill(password);assert.equal((await response(page,'POST','/api/auth/register',()=>page.getByRole('button',{name:'注册账号',exact:true}).click())).status(),201);await page.goto(base+'/login');await login(page,username);return {context,page,username}}
async function mine(actor,id){const r=await actor.context.request.get(base+'/api/activities/'+id+'/my-participation');assert.equal(r.status(),200);return(await r.json()).data}
async function publicActivity(id){const r=await browser.request.get(base+'/api/activities/'+id);assert.equal(r.status(),200);return(await r.json()).data}
const local=t=>new Date(t+8*3600000).toISOString().slice(0,16)
try{
 const owner=await account(browser,'approvalowner','审核活动发起验证同学');const page=owner.page;await page.goto(base+'/drafts')
 const draft=await response(page,'POST','/api/activities/drafts',()=>page.getByRole('button',{name:'保存草稿',exact:true}).click());assert.equal(draft.status(),201);const id=(await draft.json()).data.activityId
 await page.locator('#title').fill('读书交流参加申请验证');await page.locator('#description').fill('参加需要发起者审核，待审核不占名额。本活动仅用于独立测试库验证。');await page.locator('#location').fill('校园研讨室');await page.locator('#capacity').fill('1');await page.locator('#enrollmentMode').selectOption('APPROVAL_REQUIRED');await page.locator('#exitPolicy').selectOption('FREE')
 const t=Date.now();await page.locator('#registrationOpensAt').fill(local(t-3600000));await page.locator('#registrationClosesAt').fill(local(t+86400000));await page.locator('#startsAt').fill(local(t+2*86400000))
 assert.equal((await response(page,'PUT','/api/activities/'+id+'/draft',()=>page.getByRole('button',{name:'保存草稿',exact:true}).click())).status(),200)
 assert.equal((await response(page,'POST','/api/activities/'+id+'/publish',()=>page.getByRole('button',{name:'发布活动',exact:true}).click())).status(),200);await page.getByRole('link',{name:'查看公开详情',exact:true}).click();await page.getByRole('heading',{name:'读书交流参加申请验证',exact:true}).waitFor()
 const initial=await publicActivity(id);assert.equal(initial.confirmedCount,0);assert.equal((await mine(owner,id)).currentAttempt,null)
 assert.equal((await response(page,'POST','/api/activities/'+id+'/registrations',()=>page.getByRole('button',{name:'提交参加申请',exact:true}).click())).status(),201);await page.locator('.enrollment-pending').waitFor();assert.equal((await mine(owner,id)).currentAttempt.state,'PENDING');assert.equal((await mine(owner,id)).hasParticipation,false)
 const secondContext=await browser.browser().newContext({viewport:{width:1440,height:1000}});contexts.push(secondContext)
 const second=await account(secondContext,'approvalnext','参加申请验证同学');await second.page.goto(base+'/activities/'+id);await second.page.getByRole('button',{name:'提交参加申请',exact:true}).waitFor()
 let lostKey,lostBody,lostMutation,submissions=0,statusReads=0
 second.page.on('request',r=>{if(r.url()===base+'/api/activities/'+id+'/registrations'&&r.method()==='POST')submissions++;if(r.url()===base+'/api/activities/'+id+'/my-participation')statusReads++})
 await second.page.route('**/api/activities/'+id+'/registrations',async route=>{const actual=await route.fetch();assert.equal(actual.status(),201);lostKey=(await route.request().allHeaders())['idempotency-key'];lostBody=JSON.parse(route.request().postData());lostMutation=(await actual.json()).data;await route.abort('failed')},{times:1})
 await second.page.getByRole('button',{name:'提交参加申请',exact:true}).click();await second.page.locator('.enrollment-pending').waitFor();assert.equal(submissions,1);assert.ok(statusReads>=1);assert.equal(await second.page.locator('.enrollment-button').count(),0);assert.equal(await second.page.locator('.enrollment-success').count(),0)
 const before=await mine(second,id);assert.equal(before.currentAttempt.state,'PENDING');assert.equal(before.hasParticipation,false);assert.equal(before.currentAttempt.attemptId,lostMutation.attempt.attemptId)
 const pendingPublic=await publicActivity(id);assert.equal(pendingPublic.confirmedCount,0);assert.equal(pendingPublic.availableSeats,1);assert.equal(pendingPublic.configVersion,initial.configVersion)
 await second.page.evaluate(()=>scrollTo(0,0));await second.page.screenshot({path:path.join(run,'pending.png'),fullPage:false,animations:'disabled'})
 // The full roster comes from the real HTTP/MySQL test's confirmed fixture, not a future review endpoint.
 const fullId=fullFixture.activityId,fullBefore=await publicActivity(fullId);assert.equal(fullBefore.capacity,1);assert.equal(fullBefore.confirmedCount,1);assert.equal(fullBefore.availableSeats,0);await page.goto(base+'/activities/'+fullId)
 const tokenBefore=(await(await owner.context.request.get(base+'/api/auth/csrf')).json()).data
 const wrong=await owner.context.request.post(base+'/api/activities/'+fullId+'/registrations',{headers:{[tokenBefore.headerName]:tokenBefore.token,'Idempotency-Key':crypto.randomUUID()},data:{expectedEnrollmentMode:'FIRST_COME_FIRST_SERVED'}});assert.equal(wrong.status(),409);assert.equal((await wrong.json()).error.code,'STATE_CONFLICT')
 assert.equal((await response(page,'POST','/api/activities/'+fullId+'/registrations',()=>page.getByRole('button',{name:'提交参加申请',exact:true}).click())).status(),201);await page.locator('.enrollment-pending').waitFor();const fullOwn=await mine(owner,fullId);assert.equal(fullOwn.currentAttempt.state,'PENDING');assert.equal(fullOwn.hasParticipation,false);const fullAfter=await publicActivity(fullId);assert.equal(fullAfter.confirmedCount,1);assert.equal(fullAfter.availableSeats,0)
 await page.evaluate(()=>scrollTo(0,0));await page.screenshot({path:path.join(run,'full-pending.png'),fullPage:false,animations:'disabled'})
 execFileSync('pwsh',['-NoProfile','-File',path.join(project,'scripts/app.ps1'),'-Action','Restart','-Port',port],{cwd:project,stdio:'ignore',windowsHide:true,timeout:90000})
 assert.equal((await second.context.request.get(base+'/api/auth/me')).status(),401);await second.page.reload();await second.page.getByRole('link',{name:'登录后报名',exact:true}).click();await login(second.page,second.username);await second.page.getByRole('link',{name:'返回活动继续报名',exact:true}).click();await second.page.locator('.enrollment-pending').waitFor();assert.deepEqual(await mine(second,id),before)
 await page.reload();await page.getByRole('link',{name:'登录后报名',exact:true}).click();await login(page,owner.username);await page.getByRole('link',{name:'返回活动继续报名',exact:true}).click();await page.locator('.enrollment-pending').waitFor();assert.deepEqual(await mine(owner,fullId),fullOwn)
 const token=(await(await second.context.request.get(base+'/api/auth/csrf')).json()).data
 const replay=await second.context.request.post(base+'/api/activities/'+id+'/registrations',{headers:{[token.headerName]:token.token,'Idempotency-Key':lostKey},data:lostBody});assert.equal(replay.status(),201);assert.equal(replay.headers()['idempotency-replayed'],'true');assert.deepEqual((await replay.json()).data,lostMutation)
 const after=await publicActivity(id);assert.equal(after.confirmedCount,0);assert.equal(after.availableSeats,1);assert.deepEqual(errors,[])
 await writeFile(path.join(run,'browser.json'),JSON.stringify({verifiedAt:new Date().toISOString(),base,database:'campus_event_test',browser:'installed Microsoft Edge',ownerNotAutomaticallyApplied:true,ownerManualApplicationState:'PENDING',lostResponseAfterActual201:true,recoveredThroughPersonalGet:true,secondUserPostCount:submissions,pendingUsesNoSeat:true,normalConfirmed:0,normalRemaining:1,fullFixtureSource:'Real HTTP/MySQL test confirmed row; no review endpoint used',fullApplicationStatus:201,fullApplicationState:'PENDING',fullConfirmed:1,fullRemaining:0,wrongModeIntent:409,oldSessionAfterRestart:401,normalPendingSnapshotPreserved:true,fullPendingSnapshotPreserved:true,originalReceiptAfterRestart:201,pageErrors:errors},null,2))
 console.log('Approval-mode normal/full pending, owner application, lost response, mode intent and normal restart passed in real Edge/MySQL.')
}finally{for(const context of contexts)await context.close();await browser.close()}
