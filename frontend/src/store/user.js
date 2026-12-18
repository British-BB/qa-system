import { defineStore } from 'pinia'
import { login as loginApi, getMe } from '../api/auth'

function readStoredUser() {
  try {
    return JSON.parse(localStorage.getItem('qa_user') || 'null')
  } catch (e) {
    return null
  }
}

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('qa_token') || '',
    user: readStoredUser()
  }),
  getters: {
    role: (state) => (state.user ? state.user.role : ''),
    isAdmin: (state) => !!state.user && state.user.role === 'ADMIN',
    isInstructor: (state) => !!state.user && state.user.role === 'INSTRUCTOR',
    displayName: (state) => (state.user ? state.user.realName || state.user.username : '')
  },
  actions: {
    async login(form) {
      const data = await loginApi(form)
      this.token = data.token
      this.user = data.user
      localStorage.setItem('qa_token', data.token)
      localStorage.setItem('qa_user', JSON.stringify(data.user))
      return data
    },
    async fetchMe() {
      const user = await getMe()
      this.user = user
      localStorage.setItem('qa_user', JSON.stringify(user))
      return user
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('qa_token')
      localStorage.removeItem('qa_user')
    }
  }
})
