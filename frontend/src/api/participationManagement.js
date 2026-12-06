import { request } from './auth.js'
export const readParticipationManagement = id => request('/api/activities/' + encodeURIComponent(id) + '/participation-management', { credentials: 'same-origin', cache: 'no-store' })
