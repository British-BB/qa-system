import request from '../utils/request'

export function pageFaqs(params) {
  return request.get('/faqs', { params })
}

export function createFaq(payload) {
  return request.post('/faqs', payload)
}

export function updateFaq(id, payload) {
  return request.put(`/faqs/${id}`, payload)
}

export function deleteFaq(id) {
  return request.delete(`/faqs/${id}`)
}
