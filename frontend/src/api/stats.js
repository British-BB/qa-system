import request from '../utils/request'

export function getStatsOverview(params) {
  return request.get('/stats/overview', { params })
}

export function getStatsQueryDetail(logId) {
  return request.get(`/stats/queries/${logId}`)
}

export function exportStatsQueries(params) {
  return request.get('/stats/queries/export', { params, responseType: 'blob', timeout: 120000 })
}
