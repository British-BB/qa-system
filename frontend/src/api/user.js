import request from '../utils/request'

export function pageUsers(params) {
  return request.get('/users', { params })
}

export function createUser(payload) {
  return request.post('/users', payload)
}

export function updateUser(id, payload) {
  return request.put(`/users/${id}`, payload)
}

export function updateUserStatus(id, status) {
  return request.put(`/users/${id}/status`, { status })
}

export function resetUserPassword(id) {
  return request.put(`/users/${id}/reset-password`)
}

export function instructorOptions() {
  return request.get('/users/instructor-options')
}
