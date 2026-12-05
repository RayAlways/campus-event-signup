import { createRouter, createWebHistory } from 'vue-router'
import RegisterView from '../views/RegisterView.vue'
import PublicActivityView from '../views/PublicActivityView.vue'
import DraftsView from '../views/DraftsView.vue'
import LoginView from '../views/LoginView.vue'

export default createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/login' },
    { path: '/login', component: LoginView },
    { path: '/register', component: RegisterView },
    { path: '/drafts', component: DraftsView },
    { path: '/activities/:id', component: PublicActivityView, props: true },
  ],
})