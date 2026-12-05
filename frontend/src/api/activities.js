import { request } from './auth.js'
export const readPublicActivity = id => request('/api/activities/' + encodeURIComponent(id), { credentials: 'same-origin', cache: 'no-store' })
