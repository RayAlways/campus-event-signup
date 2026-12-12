import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { execFileSync } from 'node:child_process'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import path from 'node:path'
import crypto from 'node:crypto'
import { performance } from 'node:perf_hooks'

const project = process.env.CAMPUS_PROJECT_ROOT
assert.ok(project, 'Load scripts/dev-env.ps1 first')
const port = process.env.CAMPUS_VERIFY_PORT ?? '8081'
assert.match(port, /^\d+$/)
const concurrency = Number(process.env.CAMPUS_CONCURRENCY ?? 50)
const rounds = Number(process.env.CAMPUS_CONCURRENCY_ROUNDS ?? 20)
assert.ok(Number.isInteger(concurrency) && concurrency >= 2 && concurrency <= 100)
assert.ok(Number.isInteger(rounds) && rounds >= 1 && rounds <= 50)
const run = path.resolve(process.env.CAMPUS_CONCURRENCY_RUN_DIR ?? path.join(project, '.local/run/concurrency-load-' + new Date().toISOString().replace(/[:.]/g, '-') + '-' + crypto.randomUUID().slice(0, 8)))
assert.ok(run.startsWith(path.join(project, '.local/run') + path.sep), 'Evidence output must stay in the private project run directory')
await mkdir(run, { recursive: true })
const state = JSON.parse(await readFile(path.join(project, '.local/run/app-' + port + '.json'), 'utf8'))
assert.equal(state.testDatabase, true, 'Refuse a development-database application')
assert.equal(Number(state.port), Number(port))
process.kill(state.processId, 0)
const require = createRequire(path.join(project, 'frontend/package.json'))
const { request } = require('playwright-core')
const baseURL = 'http://127.0.0.1:' + port
const mysql = path.join(process.env.CAMPUS_MYSQL_HOME, 'bin/mysql.exe')
const secretDirectory = path.join(project, '.local/secrets')
function sql(config, query) {
  return execFileSync(mysql, ['--defaults-file=' + config, '--no-login-paths', '--protocol=TCP', '--connect-timeout=5', '--batch', '--raw', '--skip-column-names', '--default-character-set=utf8mb4'],
    { cwd: secretDirectory, input: query, encoding: 'utf8', windowsHide: true }).trim()
}
assert.equal(sql('test.ini', 'SELECT DATABASE();'), 'campus_event_test')
const developmentCounts = () => JSON.parse(sql('development.ini', "SELECT JSON_OBJECT('database',DATABASE(),'users',(SELECT COUNT(*) FROM users),'activities',(SELECT COUNT(*) FROM activities),'registrationAttempts',(SELECT COUNT(*) FROM registration_attempts));"))
const modeNames = ['FIRST_COME_FIRST_SERVED', 'APPROVAL_REQUIRED']
const password = crypto.randomUUID()
const contexts = []
const requestCounts = { setup: 0, race: 0, assertion: 0 }
const result = { startedAt: new Date().toISOString(), sourceCommit: execFileSync('git', ['rev-parse', 'HEAD'], { cwd: project, encoding: 'utf8' }).trim(), database: 'campus_event_test', mysqlVersion: sql('test.ini', 'SELECT VERSION();'), concurrency, roundsPerMode: rounds, capacity: 3, preconfirmed: 2, freeSeatsAtBarrier: 1,
  setup: 'Fresh activity and fresh per-activity attempts/slots each round; two incumbents remain confirmed; no database truncation', requestCounts, developmentBefore: developmentCounts(), results: [], status: 'running' }
let phase = 'setup'
async function api(actor, endpoint, { method = 'GET', body, form, key = crypto.randomUUID(), category = 'setup' } = {}) {
  requestCounts[category]++
  const headers = method === 'GET' ? {} : { [actor.csrf.headerName]: actor.csrf.token, 'Idempotency-Key': key }
  let response
  try { response = await actor.http.fetch(endpoint, { method, headers, ...(form ? { form } : body === undefined ? {} : { data: body }), timeout: 60000, maxRetries: 0 }) }
  catch (error) {
    await writeFile(path.join(run, 'transport-error-private.txt'), String(error.stack ?? error), 'utf8')
    throw new Error('HTTP transport failed at ' + endpoint + '; private diagnostic retained')
  }
  const payload = await response.json()
  return { status: response.status(), code: payload.error?.code ?? null, data: payload.data }
}
async function ok(actor, endpoint, options) {
  const response = await api(actor, endpoint, options)
  assert.ok(response.status >= 200 && response.status < 300, endpoint + ': HTTP ' + response.status + ' ' + response.code)
  return response.data
}
async function account(index) {
  const http = await request.newContext({ baseURL })
  contexts.push(http)
  const actor = { http, username: 'conc_' + crypto.randomUUID().replaceAll('-', '').slice(0, 12) + '_' + index }
  actor.csrf = await ok(actor, '/api/auth/csrf')
  await ok(actor, '/api/auth/register', { method: 'POST', body: { username: actor.username, nickname: '并发检查' + index, password } })
  const user = await ok(actor, '/api/auth/login', { method: 'POST', form: { username: actor.username, password } })
  actor.userId = user.userId
  actor.csrf = await ok(actor, '/api/auth/csrf')
  return actor
}
async function batches(items, count, operation) {
  const output = []
  for (let i = 0; i < items.length; i += count) output.push(...await Promise.all(items.slice(i, i + count).map(operation)))
  return output
}
async function publish(owner, mode, round) {
  const at = Date.now()
  const draft = await ok(owner, '/api/activities/drafts', { method: 'POST', body: { title: '并发验证 ' + mode + ' ' + round, description: '独立测试库生成的并发验证夹具', location: '测试场地', capacity: 3, enrollmentMode: mode, exitPolicy: 'FREE', registrationOpensAt: new Date(at - 60000).toISOString(), registrationClosesAt: new Date(at + 3600000).toISOString(), startsAt: new Date(at + 7200000).toISOString(), endsAt: new Date(at + 10800000).toISOString() } })
  const endpoint = '/api/activities/' + draft.activityId
  await ok(owner, endpoint + '/publish', { method: 'POST', body: { expectedConfigVersion: draft.configVersion } })
  return { id: draft.activityId, endpoint }
}
async function apply(actor, activity, mode) { return (await ok(actor, activity.endpoint + '/registrations', { method: 'POST', body: { expectedEnrollmentMode: mode } })).attempt }
async function approve(owner, activity, attempt) { return ok(owner, activity.endpoint + '/registrations/' + attempt.attemptId + '/approve', { method: 'POST', body: { expectedVersion: attempt.version } }) }
function databaseState(activity) {
  assert.match(activity.id, /^\d+$/)
  const id = activity.id
  return JSON.parse(sql('test.ini', `SELECT JSON_OBJECT('activityId',CAST(a.activity_id AS CHAR),'capacity',a.capacity,'confirmedCount',(SELECT COUNT(*) FROM registration_attempts r WHERE r.activity_id=a.activity_id AND r.state='CONFIRMED'),'pendingCount',(SELECT COUNT(*) FROM registration_attempts r WHERE r.activity_id=a.activity_id AND r.state='PENDING'),'waitlistedCount',(SELECT COUNT(*) FROM registration_attempts r WHERE r.activity_id=a.activity_id AND r.state='WAITLISTED'),'attemptCount',(SELECT COUNT(*) FROM registration_attempts r WHERE r.activity_id=a.activity_id),'confirmedCurrentSlots',(SELECT COUNT(*) FROM participation_slots s JOIN registration_attempts r ON r.attempt_id=s.current_attempt_id WHERE s.activity_id=a.activity_id AND r.state='CONFIRMED'),'duplicateConfirmedSlots',(SELECT COUNT(*)-COUNT(DISTINCT r.slot_id) FROM registration_attempts r WHERE r.activity_id=a.activity_id AND r.state='CONFIRMED')) FROM activities a WHERE a.activity_id=${id};`))
}
async function burst(specs) {
  let release
  const gate = new Promise(resolve => { release = resolve })
  let active = 0, maxOutstanding = 0
  const at = performance.now()
  const jobs = specs.map(spec => (async () => {
    await gate
    const startedMs = performance.now() - at
    active++; maxOutstanding = Math.max(maxOutstanding, active)
    try { const response = await api(spec.actor, spec.endpoint, { method: 'POST', body: spec.body, key: spec.key, category: 'race' }); return { participant: spec.participant, startedMs, latencyMs: performance.now() - at - startedMs, ...response } }
    finally { active-- }
  })())
  release()
  const responses = await Promise.all(jobs)
  return { responses, batchMs: performance.now() - at, maxOutstanding, dispatchWindowMs: Math.max(...responses.map(r => r.startedMs)) - Math.min(...responses.map(r => r.startedMs)) }
}
const percentile = (values, fraction) => [...values].sort((a, b) => a - b)[Math.max(0, Math.ceil(values.length * fraction) - 1)]
try {
  const owner = await account('owner'), incumbent = await account('incumbent')
  const participants = await batches(Array.from({ length: concurrency }, (_, i) => i), 8, account)
  console.log('Ready: ' + (concurrency + 2) + ' synthetic accounts; test DB verified')
  for (const mode of modeNames) for (let round = 1; round <= rounds; round++) {
    phase = mode + '/' + round
    const activity = await publish(owner, mode, round)
    for (const actor of [owner, incumbent]) { const attempt = await apply(actor, activity, mode); if (mode === 'APPROVAL_REQUIRED') await approve(owner, activity, attempt) }
    const pending = mode === 'APPROVAL_REQUIRED' ? await batches(participants, 10, actor => apply(actor, activity, mode)) : null
    const before = await ok(owner, activity.endpoint + '/participation-management', { category: 'assertion' })
    assert.equal(before.summary.capacity, 3); assert.equal(before.summary.confirmedCount, 2); assert.equal(before.summary.availableSeats, 1)
    assert.equal(before.summary.pendingCount, pending ? concurrency : 0)
    const jobs = participants.map((actor, index) => ({ participant: index, actor: pending ? owner : actor, endpoint: activity.endpoint + (pending ? '/registrations/' + pending[index].attemptId + '/approve' : '/registrations'), body: pending ? { expectedVersion: pending[index].version } : { expectedEnrollmentMode: mode }, key: crypto.randomUUID() }))
    const batch = await burst(jobs)
    const successStatus = pending ? 200 : 201
    const successful = batch.responses.filter(r => r.status === successStatus)
    const full = batch.responses.filter(r => r.status === 409 && r.code === 'CAPACITY_FULL')
    const summary = { mode, round, activityId: activity.id, attempted: concurrency, successStatus, succeeded: successful.length, capacityFull: full.length, unexpected: batch.responses.filter(r => r.status !== successStatus && !(r.status === 409 && r.code === 'CAPACITY_FULL')).map(r => ({ status: r.status, code: r.code })), maxClientOutstanding: batch.maxOutstanding, batchMs: batch.batchMs, dispatchWindowMs: batch.dispatchWindowMs, samples: batch.responses.map(r => ({ participant: r.participant, status: r.status, code: r.code, latencyMs: r.latencyMs, startedMs: r.startedMs })), passed: false }
    result.results.push(summary)
    assert.equal(successful.length, 1, phase + ': exactly one mutation must win')
    assert.equal(full.length, concurrency - 1, phase + ': all losers must report CAPACITY_FULL')
    assert.equal(summary.unexpected.length, 0)
    assert.equal(batch.maxOutstanding, concurrency)
    const after = await ok(owner, activity.endpoint + '/participation-management', { category: 'assertion' })
    const publicActivity = await ok(owner, activity.endpoint, { category: 'assertion' })
    const persisted = databaseState(activity)
    const expectedPending = pending ? concurrency - 1 : 0
    const expectedAttempts = pending ? concurrency + 2 : 3
    for (const view of [after.summary, publicActivity]) { assert.equal(view.capacity, 3); assert.equal(view.confirmedCount, 3); assert.equal(view.availableSeats, 0) }
    assert.equal(after.summary.pendingCount, expectedPending); assert.equal(after.summary.waitlistedCount, 0)
    assert.equal(after.applications.length, expectedAttempts); assert.equal(after.roster.length, 3)
    const rosterIds = after.roster.map(r => r.username)
    assert.equal(new Set(rosterIds).size, 3); assert.ok(rosterIds.includes(owner.username)); assert.ok(rosterIds.includes(incumbent.username)); assert.ok(rosterIds.includes(participants[successful[0].participant].username))
    assert.equal(persisted.capacity, 3); assert.equal(persisted.confirmedCount, 3); assert.equal(persisted.pendingCount, expectedPending); assert.equal(persisted.waitlistedCount, 0); assert.equal(persisted.attemptCount, expectedAttempts); assert.equal(persisted.confirmedCurrentSlots, 3); assert.equal(persisted.duplicateConfirmedSlots, 0)
    summary.persisted = persisted; summary.confirmed = 3; summary.pending = expectedPending; summary.roster = 3; summary.passed = true
    await writeFile(path.join(run, 'load-results.json'), JSON.stringify(result, null, 2) + '\n')
    console.log('PASS ' + phase + ': ' + concurrency + ' requests, 1 winner, ' + full.length + ' CAPACITY_FULL; roster=3/3; batch=' + Math.round(batch.batchMs) + 'ms')
  }
  result.developmentAfter = developmentCounts()
  assert.deepEqual(result.developmentAfter, result.developmentBefore, 'Development DB core counts must remain unchanged')
  result.summary = modeNames.map(mode => { const all = result.results.filter(r => r.mode === mode); const samples = all.flatMap(r => r.samples); return { mode, rounds: all.length, concurrentRequestsPerRound: concurrency, attempted: samples.length, succeeded: all.reduce((n, r) => n + r.succeeded, 0), capacityFull: all.reduce((n, r) => n + r.capacityFull, 0), unexpected: all.reduce((n, r) => n + r.unexpected.length, 0), allInvariantsPassed: all.every(r => r.passed), latencyMs: { p50: percentile(samples.map(r => r.latencyMs), 0.5), p95: percentile(samples.map(r => r.latencyMs), 0.95), max: Math.max(...samples.map(r => r.latencyMs)) }, dispatchWindowMsMax: Math.max(...all.map(r => r.dispatchWindowMs)) } })
  result.status = 'passed'
} catch (error) {
  result.status = 'failed'; result.failure = { phase, message: error.message }
  console.error('FAIL ' + phase + ': ' + error.message)
  process.exitCode = 1
} finally {
  result.completedAt = new Date().toISOString()
  for (const http of contexts) await http.dispose()
  await writeFile(path.join(run, 'load-results.json'), JSON.stringify(result, null, 2) + '\n')
  console.log('RESULT=' + path.join(run, 'load-results.json'))
}
