import { ApiError, request, refreshCsrf } from './auth.js'

export const FIELD_NAMES = ['title', 'description', 'location', 'capacity', 'enrollmentMode', 'exitPolicy',
  'registrationOpensAt', 'registrationClosesAt', 'startsAt', 'endsAt']
export const emptyFields = () => Object.fromEntries(FIELD_NAMES.map(name => [name, null]))
export const listDrafts = () => request('/api/me/activity-drafts', { credentials: 'same-origin', cache: 'no-store' })
export const readDraft = id => request('/api/activities/' + encodeURIComponent(id) + '/draft', { credentials: 'same-origin', cache: 'no-store' })
export function newSaveCommand(id, fields, version) {
  return { id, key: crypto.randomUUID(), body: JSON.stringify({ ...fields, ...(id ? { expectedConfigVersion: version } : {}) }) }
}
export class DraftSaveError extends Error {
  constructor(uncertain, cause, action = '保存') {
    super(uncertain ? '无法确认' + action + '结果，请重试原' + action + '；系统会避免重复执行。' : '安全令牌获取失败，尚未提交' + action + '，请重试。', { cause })
    this.uncertain = uncertain
  }
}
export const saveDraft = command => writeCommand(command, '保存')
export const newPublishCommand = (id, version) => ({ id, key: crypto.randomUUID(), body: JSON.stringify({ expectedConfigVersion: version }) })
export const publishDraft = command => writeCommand(command, '发布')
async function writeCommand(command, action) {
  let csrf
  try { csrf = await refreshCsrf() } catch (error) { throw new DraftSaveError(false, error, action) }
  try {
    const publishing = action === '发布'
    const url = command.id ? '/api/activities/' + encodeURIComponent(command.id) + (publishing ? '/publish' : '/draft') : '/api/activities/drafts'
    return await request(url, {
      method: publishing || !command.id ? 'POST' : 'PUT', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token, 'Idempotency-Key': command.key }, body: command.body,
    })
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new DraftSaveError(true, error, action)
  }
}
// datetime-local always represents Beijing time, independent of the browser's system timezone.
export function beijingInput(instant) {
  if (!instant) return ''
  return new Date(Date.parse(instant) + 8 * 3600000).toISOString().slice(0, 23)
}
export function utcInput(local) {
  if (!local) return null
  const value = new Date(local + '+08:00')
  return Number.isNaN(value.getTime()) ? local : value.toISOString()
}
