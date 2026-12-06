import { ApiError, request, refreshCsrf } from './auth.js'

export const newExitCommand = (id, attempt) => Object.freeze({
  id, attemptId: attempt.attemptId, version: attempt.version, key: crypto.randomUUID(),
  body: JSON.stringify({ expectedVersion: attempt.version }),
})
export class ExitError extends Error {
  constructor(uncertain, cause) {
    super(uncertain ? '退出结果暂未确认，请重新查询本人结果；重试会保留原请求。'
      : '安全令牌获取失败，尚未提交退出，请重试。', { cause })
    this.uncertain = uncertain
  }
}
export async function exitParticipation(command) {
  let csrf
  try { csrf = await refreshCsrf() } catch (error) { throw new ExitError(false, error) }
  try {
    return await request('/api/activities/' + encodeURIComponent(command.id) + '/registrations/' + encodeURIComponent(command.attemptId) + '/exit', {
      method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token, 'Idempotency-Key': command.key }, body: command.body,
    })
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ExitError(true, error)
  }
}
