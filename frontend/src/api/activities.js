import { request } from './auth.js'
export const readPublicActivity = id => request('/api/activities/' + encodeURIComponent(id), { credentials: 'same-origin', cache: 'no-store' })
export const listPublicActivities = () => request('/api/activities', { credentials: 'same-origin', cache: 'no-store' })
