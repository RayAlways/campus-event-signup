import { ApiError, request, refreshCsrf } from './auth.js'

export const newWithdrawalCommand = (id, attempt) => Object.freeze({
  id, attemptId: attempt.attemptId, key: crypto.randomUUID(), body: JSON.stringify({ expectedVersion: attempt.version }),
})
export class WithdrawalError extends Error {
  constructor(uncertain, cause) {
    super(uncertain ? '撤回结果暂未确认，请先查询本人结果；重试保留原请求。' : '安全令牌获取失败，尚未提交撤回。', { cause })
    this.uncertain = uncertain
  }
}
export async function withdrawParticipation(command) {
  let csrf
  try { csrf = await refreshCsrf() } catch (error) { throw new WithdrawalError(false, error) }
  try {
    return await request('/api/activities/' + encodeURIComponent(command.id) + '/registrations/' + encodeURIComponent(command.attemptId) + '/withdraw', {
      method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token, 'Idempotency-Key': command.key }, body: command.body,
    })
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new WithdrawalError(true, error)
  }
}
