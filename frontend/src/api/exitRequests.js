import { ApiError, request, refreshCsrf } from './auth.js'

export const newExitRequestCommand = (id, target, reason, withdraw = false) => Object.freeze({
  id, attemptId: target.attemptId, exitRequestId: withdraw ? target.exitRequestId : null,
  version: target.version, withdraw, key: crypto.randomUUID(),
  body: JSON.stringify(withdraw ? { expectedVersion: target.version } : { expectedVersion: target.version, reason }),
})
export class ExitRequestError extends Error {
  constructor(uncertain, cause) {
    super(uncertain ? '退出申请操作结果暂未确认，请先查询；重试保留原请求。' : '安全令牌获取失败，本次尚未提交。', { cause })
    this.uncertain = uncertain
  }
}
export async function changeExitRequest(command) {
  let csrf
  try { csrf = await refreshCsrf() } catch (error) { throw new ExitRequestError(false, error) }
  const target = command.withdraw
    ? '/exit-requests/' + encodeURIComponent(command.exitRequestId) + '/withdraw'
    : '/registrations/' + encodeURIComponent(command.attemptId) + '/exit-requests'
  try {
    return await request('/api/activities/' + encodeURIComponent(command.id) + target, {
      method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token, 'Idempotency-Key': command.key }, body: command.body,
    })
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ExitRequestError(true, error)
  }
}
export const readExitRequests = id => request('/api/activities/' + encodeURIComponent(id) + '/exit-requests', {
  credentials: 'same-origin', cache: 'no-store',
})

export const newExitReviewCommand = (id, target) => Object.freeze({
  id, exitRequestId: target.exitRequestId, version: target.version, action: target.action,
  key: crypto.randomUUID(), body: JSON.stringify({ expectedVersion: target.version }),
})
export async function reviewExitRequest(command) {
  let csrf
  try { csrf = await refreshCsrf() } catch (error) { throw new ExitRequestError(false, error) }
  try {
    return await request('/api/activities/' + encodeURIComponent(command.id) + '/exit-requests/' + encodeURIComponent(command.exitRequestId) + '/' + command.action, {
      method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token, 'Idempotency-Key': command.key }, body: command.body,
    })
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ExitRequestError(true, error)
  }
}