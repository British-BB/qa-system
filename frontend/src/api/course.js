import request from '../utils/request'

export function listCourses(keyword) {
  return request.get('/courses', { params: keyword ? { keyword } : {} })
}

export function courseOptions() {
  return request.get('/courses/options')
}

export function myCourses() {
  return request.get('/courses/mine')
}

export function adminCourses(params) {
  return request.get('/courses/admin', { params })
}

export function createCourse(payload) {
  return request.post('/courses', payload)
}

export function updateCourse(id, payload) {
  return request.put(`/courses/${id}`, payload)
}

export function deleteCourse(id) {
  return request.delete(`/courses/${id}`)
}
