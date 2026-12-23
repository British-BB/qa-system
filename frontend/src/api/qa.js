import request from '../utils/request'

export function askQuestion(payload) {
  return request.post('/qa/ask', payload)
}

export function getHistory(params) {
  return request.get('/qa/history', { params })
}

export function getHistoryDetail(logId) {
  return request.get(`/qa/history/${logId}`)
}

export function sendFeedback(logId, helpful) {
  return request.post(`/qa/${logId}/feedback`, { helpful })
}

export function getLowSatisfaction(params) {
  return request.get('/qa/low-satisfaction', { params })
}

export function getChunk(chunkId) {
  return request.get(`/qa/chunks/${chunkId}`)
}
