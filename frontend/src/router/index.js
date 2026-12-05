import { createRouter, createWebHistory } from 'vue-router'
import RegisterView from '../views/RegisterView.vue'
import PublicActivityView from '../views/PublicActivityView.vue'
import DraftsView from '../views/DraftsView.vue'
import LoginView from '../views/LoginView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/login' },
    { path: '/login', component: LoginView },
    { path: '/register', component: RegisterView },
    { path: '/drafts', component: DraftsView },
    { path: '/activities/:id', component: PublicActivityView, props: true },
  ],
})
router.afterEach(to => {
  const name = to.path === '/login' ? '登录账号' : to.path === '/register' ? '注册账号' : to.path === '/drafts' ? '我的活动草稿' : '活动详情'
  document.title = name + ' · 校园活动'
})
export default router
