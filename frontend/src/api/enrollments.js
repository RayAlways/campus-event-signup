import { ApiError, request, refreshCsrf } from './auth.js'
export const myParticipation = id => request('/api/activities/' + encodeURIComponent(id) + '/my-participation', { credentials: 'same-origin', cache: 'no-store' })
export const newEnrollmentCommand = (id, mode, previous = null) => Object.freeze({ id, key: crypto.randomUUID(), body: JSON.stringify({ expectedEnrollmentMode: mode, expectedPreviousAttemptId: previous }) })
export class EnrollmentError extends Error {
  constructor(uncertain, cause) {
    super(uncertain ? '报名结果暂未确认，将先查询本人状态；重试时保留原请求。' : '安全令牌获取失败，尚未提交报名，请重试。', { cause })
    this.uncertain = uncertain
  }
}
export async function enroll(command) {
  let csrf
  try { csrf = await refreshCsrf() } catch (error) { throw new EnrollmentError(false, error) }
  try {
    return await request('/api/activities/' + encodeURIComponent(command.id) + '/registrations', {
      method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token, 'Idempotency-Key': command.key }, body: command.body,
    })
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new EnrollmentError(true, error)
  }
}
