import { createRouter, createWebHistory } from 'vue-router'
import MyParticipationsView from '../views/MyParticipationsView.vue'
import NotificationsView from '../views/NotificationsView.vue'
import ActivitiesView from '../views/ActivitiesView.vue'
import RegisterView from '../views/RegisterView.vue'
import PublicActivityView from '../views/PublicActivityView.vue'
import DraftsView from '../views/DraftsView.vue'
import LoginView from '../views/LoginView.vue'
import ParticipationManagementView from '../views/ParticipationManagementView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ left: 0, top: 0 }),
  routes: [
    { path: '/', redirect: '/activities' },
    { path: '/activities', component: ActivitiesView },
    { path: '/my/participations', component: MyParticipationsView },
    { path: '/my/notifications', component: NotificationsView, meta: { title: '站内通知' } },
    { path: '/login', component: LoginView, props: route => ({ returnTo: typeof route.query.returnTo === 'string' ? route.query.returnTo : '' }) },
    { path: '/register', component: RegisterView },
    { path: '/drafts', component: DraftsView },
    { path: '/activities/:id/participation-management', component: ParticipationManagementView, props: true },
    { path: '/activities/:id', component: PublicActivityView, props: true },
  ],
})
router.afterEach(to => {
  const name = to.path.endsWith('/participation-management') ? '参加管理' : to.path === '/my/participations' ? '我的报名' : to.path === '/activities' ? '活动广场' : to.path === '/login' ? '登录账号' : to.path === '/register' ? '注册账号' : to.path === '/drafts' ? '我的活动草稿' : '活动详情'
  document.title = (to.meta.title || name) + ' · 校园活动'
})
export default router
