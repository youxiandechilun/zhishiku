import request from '@/utils/request'

const del = (url, ids) => request.delete(url, { data: { ids } })

export const dashboardApi = {
  overview: () => request.get('/dashboard/overview', { silent: true })
}

export const trackApi = {
  page: (params) => request.get('/tracks/page', { params }),
  all: () => request.get('/tracks/all'),
  add: (data) => request.post('/tracks', data),
  update: (data) => request.put('/tracks', data),
  remove: (ids) => del('/tracks', ids)
}

export const creatorApi = {
  page: (params) => request.get('/creators/page', { params }),
  detail: (id) => request.get(`/creators/${id}`),
  add: (data) => request.post('/creators', data, { timeout: 30000 }),
  update: (data) => request.put('/creators', data),
  remove: (ids) => del('/creators', ids),
  refresh: (ids, fetchCount, popularCount) => request.post('/creators/refresh', { ids }, { params: { fetchCount, popularCount } })
}

export const videoApi = {
  page: (params) => request.get('/videos/page', { params }),
  detail: (id) => request.get(`/videos/${id}`),
  importWork: (data) => request.post('/videos/import', data, { timeout: 120000 }),
  playback: (id, refresh = false) => request.get(`/videos/${id}/playback`, { params: { refresh }, timeout: 120000, silent: true }),
  remove: (ids) => del('/videos', ids),
  analyze: (data) => request.post('/videos/analyze', data)
}

export const skillApi = {
  page: (params) => request.get('/skills/page', { params }),
  tree: () => request.get('/skills/tree'),
  detail: (id) => request.get(`/skills/${id}`),
  update: (data) => request.put('/skills', data),
  remove: (ids) => del('/skills', ids),
  distill: (data) => request.post('/skills/distill', data),
  compose: (data) => request.post('/skills/compose', data),
  composePreview: (data) => request.post('/skills/compose/preview', data, { silent: true }),
  // 生成文案可能要一两分钟
  create: (data) => request.post('/skills/create', data, { timeout: 600000 }),
  exportUrl: (id) => `/api/skills/${id}/export`
}

export const knowledgeApi = {
  search: (q) => request.get('/knowledge/search', { params: { q }, silent: true }),
  snapshot: (silent = false) => request.get('/knowledge', { silent }),
  document: (key) => request.get(`/knowledge/documents/${encodeURIComponent(key)}`),
  createDocument: (data) => request.post('/knowledge/documents', data),
  createFolder: (data) => request.post('/knowledge/folders', data),
  updateDocument: (key, data) => request.put(`/knowledge/documents/${encodeURIComponent(key)}`, data),
  rename: (key, data) => request.put(`/knowledge/entries/${encodeURIComponent(key)}/name`, data),
  move: (key, data) => request.put(`/knowledge/entries/${encodeURIComponent(key)}/parent`, data),
  trashList: () => request.get('/knowledge/trash'),
  trash: (key, data) => request.post(`/knowledge/entries/${encodeURIComponent(key)}/trash`, data),
  restore: (key, data) => request.post(`/knowledge/entries/${encodeURIComponent(key)}/restore`, data),
  sync: () => request.post('/knowledge/sync'),
  exportUrl: '/api/knowledge/export',
  documentExportUrl: (key) => `/api/knowledge/documents/${encodeURIComponent(key)}/export`
}

export const creationApi = {
  page: (params) => request.get('/creations/page', { params }),
  detail: (id) => request.get(`/creations/${id}`),
  remove: (ids) => del('/creations', ids)
}

export const llmApi = {
  providerPage: (params) => request.get('/llm/providers/page', { params }),
  addProvider: (data) => request.post('/llm/providers', data, { timeout: 60000 }),
  updateProvider: (data) => request.put('/llm/providers', data),
  removeProviders: (ids) => del('/llm/providers', ids),
  syncModels: (id) => request.post(`/llm/providers/${id}/sync`, null, { timeout: 60000 }),
  models: (id, keyword) => request.get(`/llm/providers/${id}/models`, { params: { keyword } }),
  updateModel: (data) => request.put('/llm/models', data),
  removeModels: (ids) => del('/llm/models', ids),
  activate: (id) => request.post(`/llm/models/${id}/activate`),
  activateAudio: (id) => request.post(`/llm/models/${id}/activate-audio`),
  deactivateAudio: () => request.delete('/llm/models/active-audio'),
  activeAudio: () => request.get('/llm/models/active-audio'),
  test: (id) => request.post(`/llm/models/${id}/test`, null, { timeout: 300000 }),
  testAudio: (id) => request.post(`/llm/models/${id}/test-audio`, null, { timeout: 300000 }),
  active: () => request.get('/llm/models/active')
}

export const accountApi = {
  page: (params) => request.get('/accounts/page', { params }),
  setEnabled: (ids, enabled) => request.put('/accounts/enabled', { ids }, { params: { enabled } }),
  remove: (ids) => del('/accounts', ids),
  check: (id) => request.post(`/accounts/${id}/check`, null, { timeout: 120000 }),
  startLogin: () => request.post('/accounts/login', null, { silent: true }),
  loginStatus: (sid) => request.get(`/accounts/login/${sid}`, { silent: true, timeout: 5000 }),
  loginFrame: (sid) => request.get(`/accounts/login/${sid}/frame`, { silent: true, timeout: 5000 }),
  loginInput: (sid, input) => request.post(`/accounts/login/${sid}/input`, input, { silent: true, timeout: 5000 }),
  cancelLogin: (sid) => request.delete(`/accounts/login/${sid}`, { silent: true, timeout: 5000 })
}

export const taskApi = {
  page: (params) => request.get('/tasks/page', { params }),
  stats: () => request.get('/tasks/stats'),
  detail: (id) => request.get(`/tasks/${id}`),
  retry: (ids) => request.post('/tasks/retry', { ids }),
  cancel: (ids) => request.post('/tasks/cancel', { ids }),
  remove: (ids) => del('/tasks', ids)
}

export const settingApi = {
  get: () => request.get('/settings'),
  update: (data) => request.put('/settings', data)
}
