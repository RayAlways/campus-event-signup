import { request } from './auth.js'
export const readMyParticipations = () => request('/api/my/participations', { credentials: 'same-origin', cache: 'no-store' })
export const readParticipationHistory = id => request('/api/activities/' + encodeURIComponent(id) + '/my-participation/history', { credentials: 'same-origin', cache: 'no-store' })
