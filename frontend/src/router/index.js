import { createRouter, createWebHashHistory } from 'vue-router'
import { useUserStore } from '../store/user'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/Login.vue'),
    meta: { public: true, title: 'Sign in' }
  },
  {
    path: '/',
    component: () => import('../layout/MainLayout.vue'),
    children: [
      { path: '', redirect: '/home' },
      {
        path: 'home',
        name: 'home',
        component: () => import('../views/Home.vue'),
        meta: { title: 'Home' }
      },
      {
        path: 'ask',
        name: 'ask',
        component: () => import('../views/Ask.vue'),
        meta: { title: 'Ask a question' }
      },
      {
        path: 'history',
        name: 'history',
        component: () => import('../views/History.vue'),
        meta: { title: 'My history' }
      },
      {
        path: 'materials',
        name: 'materials',
        component: () => import('../views/MyMaterials.vue'),
        meta: { title: 'My materials', roles: ['INSTRUCTOR'] }
      },
      {
        path: 'faqs',
        name: 'faqs',
        component: () => import('../views/FaqManage.vue'),
        meta: { title: 'FAQs', roles: ['INSTRUCTOR', 'ADMIN'] }
      },
      {
        path: 'low-satisfaction',
        name: 'low-satisfaction',
        component: () => import('../views/LowSatisfaction.vue'),
        meta: { title: 'Low-satisfaction questions', roles: ['INSTRUCTOR', 'ADMIN'] }
      },
      {
        path: 'documents',
        name: 'documents',
        component: () => import('../views/Documents.vue'),
        meta: { title: 'Documents', roles: ['ADMIN'] }
      },
      {
        path: 'courses',
        name: 'courses',
        component: () => import('../views/Courses.vue'),
        meta: { title: 'Courses', roles: ['ADMIN'] }
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('../views/Users.vue'),
        meta: { title: 'Users', roles: ['ADMIN'] }
      },
      {
        path: 'stats',
        name: 'stats',
        component: () => import('../views/Stats.vue'),
        meta: { title: 'Statistics', roles: ['INSTRUCTOR', 'ADMIN'] }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/home' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

router.beforeEach((to) => {
  const store = useUserStore()
  if (to.meta.public) {
    if (store.token && to.name === 'login') {
      return '/home'
    }
    return true
  }
  if (!store.token) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.roles && !to.meta.roles.includes(store.role)) {
    return '/home'
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · Campus Q&A` : 'Campus Q&A'
})

export default router
