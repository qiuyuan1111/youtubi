import { createRouter, createWebHistory } from 'vue-router'
import api from './api'
import { auth, logout, updateUser } from './auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', component: () => import('./views/HomeView.vue') },
    { path: '/login', component: () => import('./views/LoginView.vue') },
    { path: '/upload', component: () => import('./views/UploadView.vue'), meta: { requiresAuth: true } },
    { path: '/video/:id/edit', component: () => import('./views/EditVideoView.vue'), meta: { requiresAuth: true } },
    { path: '/video/:id', component: () => import('./views/VideoView.vue') },
    { path: '/user/:id', component: () => import('./views/ChannelView.vue') },
    { path: '/notifications', component: () => import('./views/NotificationView.vue'), meta: { requiresAuth: true } },
    { path: '/profile', component: () => import('./views/ProfileView.vue'), meta: { requiresAuth: true } },
    { path: '/admin', component: () => import('./views/AdminView.vue'), meta: { requiresAuth: true, requiresAdmin: true } },
    { path: '/:pathMatch(.*)*', component: () => import('./views/NotFoundView.vue') }
  ],
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach(async (to) => {
  if (to.meta.requiresAuth && !auth.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin) {
    try {
      const { data } = await api.get('/users/me')
      updateUser(data)
      if (data.role !== 'ADMIN') return '/'
    } catch {
      logout()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }
})

export default router
