import request from '../utils/request'

export function login(payload) {
  return request.post('/auth/login', payload)
}

export function getMe() {
  return request.get('/auth/me')
}

export function changePassword(payload) {
  return request.put('/auth/password', payload)
}
