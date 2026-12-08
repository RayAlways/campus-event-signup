import { computed, readonly, ref } from 'vue'
import { markNotificationRead, readNotifications } from '../api/activityInformation.js'
import { refreshCsrf } from '../api/auth.js'

export const notificationsKey = Symbol('notifications')

export function createNotifications(session) {
  const inbox = ref(null), failure = ref(''), loading = ref(false), marking = ref(null)
  const actor = computed(() => session.state.status === 'authenticated' ? session.state.user?.userId : null)
  let generation = 0, revision = 0

  function reset() {
    ++generation
    ++revision
    inbox.value = null
    loading.value = false
    marking.value = null
    failure.value = ''
  }

  function isCurrent(ticket, recipient) {
    return ticket === generation && recipient === actor.value && !session.state.pending
  }

  async function refresh() {
    const recipient = actor.value, ticket = generation, request = ++revision
    if (!recipient || session.state.pending) return
    loading.value = true
    failure.value = ''
    try {
      const data = await readNotifications()
      if (isCurrent(ticket, recipient) && request === revision) inbox.value = data
    } catch (error) {
      if (!isCurrent(ticket, recipient) || request !== revision) return
      inbox.value = null
      failure.value = '暂时无法读取通知，请重试。'
      if (error.status === 401) session.restore()
    } finally {
      if (request === revision) loading.value = false
    }
  }

  async function markRead(id) {
    const recipient = actor.value, ticket = generation
    if (!recipient || session.state.pending || marking.value) return
    marking.value = id
    failure.value = ''
    try {
      const csrf = await refreshCsrf()
      if (!isCurrent(ticket, recipient)) return
      await markNotificationRead(id, csrf)
      if (isCurrent(ticket, recipient)) await refresh()
    } catch (error) {
      if (!isCurrent(ticket, recipient)) return
      if (error.status === 401) session.restore()
      else {
        await refresh()
        if (isCurrent(ticket, recipient)) failure.value = '请查看最新已读状态，仍未读时可再次标记。'
      }
    } finally {
      if (ticket === generation) marking.value = null
    }
  }

  return { actor, inbox: readonly(inbox), loading: readonly(loading), failure: readonly(failure),
    marking: readonly(marking), reset, refresh, markRead }
}
