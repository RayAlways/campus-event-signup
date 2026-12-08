import { request } from './auth.js'

const activityPath = id => '/api/activities/' + encodeURIComponent(id)
const options = { credentials: 'same-origin', cache: 'no-store' }

export const readActivityChanges = id => request(activityPath(id) + '/changes', options)

export function updateActivityInformation(id, command, csrf) {
  return request(activityPath(id) + '/info', {
    ...options,
    method: 'PATCH',
    headers: {
      'Content-Type': 'application/json',
      [csrf.headerName]: csrf.token,
      'Idempotency-Key': command.key,
    },
    body: command.body,
  })
}

export const readNotifications = () => request('/api/my/notifications', options)

export function markNotificationRead(id, csrf) {
  return request('/api/my/notifications/' + encodeURIComponent(id) + '/read', {
    ...options, method: 'POST', headers: { [csrf.headerName]: csrf.token },
  })
}
