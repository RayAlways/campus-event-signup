export const modeLabels = { FIRST_COME_FIRST_SERVED: '先到先得', APPROVAL_REQUIRED: '发起者审核' }
export const exitLabels = { FREE: '自由退出', APPROVAL_REQUIRED: '退出须发起者审核' }
export const exitClosedByDirectExit = '已直接退出，原退出申请关闭'
export const waitingLabel = '候补中，尚未报名成功'
export const closedByCancellation = '因活动取消关闭'
export const historicalConfirmation = '历史报名成功'
export function beijingTime(value) {
  return value ? new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false }).format(new Date(value)) : '未设置'
}
// Only server classifications decide the phase; the visitor's clock never decides eligibility.
export function activityStage(activity) {
  if (activity.status === 'CANCELLED') return '活动已取消'
  if (activity.hasEnded === true) return '活动已结束'
  if (activity.hasStarted === true) return '活动已开始'
  return { NOT_OPEN: '报名未开始', OPEN: '报名中', CLOSED: '报名已截止' }[activity.registrationPhase] || '状态待确认'
}
export function participationHint(activity) {
  if (activity.status === 'CANCELLED') return '活动已取消，报名和退出处理已关闭。'
  if (activity.hasEnded === true) return '活动已结束。'
  if (activity.hasStarted === true) return '活动已开始，报名已结束。'
  if (activity.registrationPhase === 'CLOSED') return '报名已截止。'
  if (activity.registrationPhase === 'NOT_OPEN') return '报名尚未开始，请留意开放时间。'
  if (activity.registrationPhase !== 'OPEN') return '请刷新查看当前状态。'
  if (activity.availableSeats === 0) return activity.enrollmentMode === 'APPROVAL_REQUIRED'
    ? '名额已满，仍可提交待审核申请；待审核不代表报名成功。' : '名额已满。'
  return activity.enrollmentMode === 'APPROVAL_REQUIRED' ? '参加需要发起者审核，审核通过后才算报名成功。' : '先到先得，请留意当前剩余名额。'
}
export const activityChangeLabels = {
  INFO_UPDATED: '活动信息已更新',
  ANNOUNCEMENT_PUBLISHED: '活动公告已发布',
  ANNOUNCEMENT_UPDATED: '活动公告已更新',
  TIME_UPDATED: '活动时间已调整',
  EXIT_POLICY_UPDATED: '退出策略已修改',
  ENROLLMENT_MODE_UPDATED: '报名模式已切换',
  CAPACITY_UPDATED: '活动容量已调整',
  ACTIVITY_CANCELLED: '活动已取消',
}
