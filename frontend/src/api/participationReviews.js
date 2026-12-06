import { ApiError, request, refreshCsrf } from './auth.js'
export class ReviewError extends Error {
  constructor(uncertain, cause) { super(uncertain ? '审核结果暂未确认，请先重新读取；重试会保留原请求。' : '安全令牌获取失败，尚未提交本次审核。', { cause }); this.uncertain = uncertain }
}
export const newReviewCommand = (id, target, reason) => Object.freeze({ id, attemptId: target.attemptId, action: target.action, key: crypto.randomUUID(), body: JSON.stringify(target.action === 'approve' ? { expectedVersion: target.version } : { expectedVersion: target.version, reason }) })
export async function reviewParticipation(command) {
  let csrf
  try { csrf = await refreshCsrf() } catch (error) { throw new ReviewError(false, error) }
  try {
    return await request('/api/activities/' + encodeURIComponent(command.id) + '/registrations/' + encodeURIComponent(command.attemptId) + '/' + command.action, {
      method: 'POST', credentials: 'same-origin', cache: 'no-store', headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token, 'Idempotency-Key': command.key }, body: command.body,
    })
  } catch (error) { if (error instanceof ApiError) throw error; throw new ReviewError(true, error) }
}
