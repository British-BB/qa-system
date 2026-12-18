import request from '../utils/request'

export function uploadDocument(formData, onUploadProgress) {
  return request.post('/documents/upload', formData, {
    timeout: 120000,
    onUploadProgress
  })
}

export function pageDocuments(params) {
  return request.get('/documents', { params })
}

export function getDocument(id) {
  return request.get(`/documents/${id}`)
}

export function updateDocumentVisibility(id, visibility) {
  return request.put(`/documents/${id}/visibility`, { visibility })
}

export function reindexDocument(id) {
  return request.post(`/documents/${id}/reindex`)
}

export function deleteDocument(id) {
  return request.delete(`/documents/${id}`)
}

export function documentChunks(id, params) {
  return request.get(`/documents/${id}/chunks`, { params })
}

/**
 * The file endpoint is opened in a new browser tab, which cannot send an Authorization
 * header; it therefore accepts the JWT as a query parameter (the backend only allows
 * this for GET /api/documents/{id}/file and still runs assertCanRead).
 */
export function documentFileUrl(id, options = {}) {
  const token = localStorage.getItem('qa_token') || ''
  const params = new URLSearchParams()
  params.set('token', token)
  if (options.download) {
    params.set('download', 'true')
  }
  let url = `/api/documents/${id}/file?${params.toString()}`
  if (options.page) {
    url += `#page=${options.page}`
  }
  return url
}
