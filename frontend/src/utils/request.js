import axios from 'axios'
import { ElMessage } from 'element-plus'

const service = axios.create({
  baseURL: '/api',
  timeout: 30000
})

service.interceptors.request.use((config) => {
  const token = localStorage.getItem('qa_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

service.interceptors.response.use(
  (response) => {
    // Blob downloads (Excel export) are returned untouched so the caller can save them.
    if (response.config && response.config.responseType === 'blob') {
      return response
    }
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 200) {
        return body.data
      }
      ElMessage.error(body.msg || 'Request failed')
      return Promise.reject(new Error(body.msg || 'Request failed'))
    }
    return body
  },
  async (error) => {
    const status = error.response ? error.response.status : 0
    let message = 'Network error. Please check that the backend is running.'
    if (error.response) {
      const data = error.response.data
      if (data && typeof data === 'object' && typeof data.text === 'function') {
        try {
          const parsed = JSON.parse(await data.text())
          message = parsed.msg || message
        } catch (e) {
          message = 'The request failed.'
        }
      } else if (data && data.msg) {
        message = data.msg
      } else if (status >= 500) {
        message = 'The server could not process the request. Please try again.'
      }
    } else if (error.code === 'ECONNABORTED') {
      message = 'The request timed out. Please try again.'
    }
    if (status === 401) {
      localStorage.removeItem('qa_token')
      localStorage.removeItem('qa_user')
      if (!window.location.hash.startsWith('#/login')) {
        window.location.hash = '#/login'
      }
    }
    if (!error.config || !error.config.silent) {
      ElMessage.error(message)
    }
    return Promise.reject(new Error(message))
  }
)

export default service
