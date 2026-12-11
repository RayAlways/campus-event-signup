import { request } from './auth.js'

const activityPath = id => '/api/activities/' + encodeURIComponent(id)
const options = { credentials: 'same-origin', cache: 'no-store' }

export const readActivityChanges = id => request(activityPath(id) + '/changes', options)

function writeActivityChange(id, path, method, command, csrf) {
  return request(activityPath(id) + path, {
    ...options,
    method,
    headers: {
      'Content-Type': 'application/json',
      [csrf.headerName]: csrf.token,
      'Idempotency-Key': command.key,
    },
    body: command.body,
  })
}

export const updateActivityInformation = (id, command, csrf) => writeActivityChange(id, '/info', 'PATCH', command, csrf)
export const updateAnnouncement = (id, command, csrf) => writeActivityChange(id, '/announcement', 'PUT', command, csrf)
export const updateSchedule = (id, command, csrf) => writeActivityChange(id, '/schedule', 'PATCH', command, csrf)
export const updateExitPolicy = (id, command, csrf) => writeActivityChange(id, '/exit-policy', 'POST', command, csrf)
export const updateEnrollmentMode = (id, command, csrf) => writeActivityChange(id, '/enrollment-mode', 'POST', command, csrf)
export const updateCapacity = (id, command, csrf) => writeActivityChange(id, '/capacity', 'POST', command, csrf)
export const cancelActivity = (id, command, csrf) => writeActivityChange(id, '/cancel', 'POST', command, csrf)

export const readNotifications = () => request('/api/my/notifications', options)

export function markNotificationRead(id, csrf) {
  return request('/api/my/notifications/' + encodeURIComponent(id) + '/read', {
    ...options, method: 'POST', headers: { [csrf.headerName]: csrf.token },
  })
}
