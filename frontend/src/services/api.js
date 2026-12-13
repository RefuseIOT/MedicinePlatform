import { request } from './http'

export const authApi = {
  register: (body) => request('/auth/register', { method: 'POST', body }),
  login: (body) => request('/auth/login', { method: 'POST', body }),
  forgotPasswordEnabled: () => request('/auth/forgot-password'),
  forgotPassword: (body) => request('/auth/forgot-password', { method: 'POST', body }),
  me: () => request('/auth/me'),
  logout: () => request('/auth/logout', { method: 'POST' }),
}
export const catalogApi = {
  departments: () => request('/departments'),
  doctors: (query) => request('/doctors', { query }),
  doctorDetail: (id) => request(`/doctors/${id}`),
}
export const drugApi = {
  list: (query) => request('/drugs', { query }),
  create: (body) => request('/drugs', { method: 'POST', body }),
  update: (id, body) => request(`/drugs/${id}`, { method: 'PUT', body }),
  changeStatus: (id, body) => request(`/drugs/${id}/status`, { method: 'PATCH', body }),
  changePrice: (id, body) => request(`/drugs/${id}/price`, { method: 'PATCH', body }),
  safety: (id) => request(`/drugs/${id}/safety`),
  updateSafety: (id, body) => request(`/drugs/${id}/safety`, { method: 'PATCH', body }),
}
export const orderApi = {
  listMine: (query) => request('/consultation-orders', { query }),
  detail: (id) => request(`/consultation-orders/${id}`),
  create: (body) => request('/consultation-orders', { method: 'POST', body }),
  pay: (id, body) => request(`/consultation-orders/${id}/pay`, { method: 'POST', body }),
  cancel: (id, body) => request(`/consultation-orders/${id}/cancel`, { method: 'POST', body }),
  doctorList: (query) => request('/consultation-orders', { query }),
  accept: (id, body) => request(`/consultation-orders/${id}/accept`, { method: 'POST', body }),
  refuse: (id, body) => request(`/consultation-orders/${id}/refuse`, { method: 'POST', body }),
  prescriptionCompletionStatus: (id) => request(`/consultation-orders/${id}/prescription-completion-status`),
  end: (id, body) => request(`/consultation-orders/${id}/end`, { method: 'POST', body }),
}
export const messageApi = {
  window: (id, query) => request(`/consultation-orders/${id}/messages/window`, { query }),
  list: (orderId, query) => request(`/consultation-orders/${orderId}/messages`, { query }),
  sendText: (orderId, content) => request(`/consultation-orders/${orderId}/messages`, {
    method: 'POST', body: { messageType: 'TEXT', content, imagePath: null },
  }),
  sendImage: (orderId, imagePath) => request(`/consultation-orders/${orderId}/messages`, {
    method: 'POST', body: { messageType: 'IMAGE', content: null, imagePath },
  }),
  uploadImage: (orderId, file) => {
    const form = new FormData()
    form.append('file', file)
    return request(`/consultation-orders/${orderId}/messages/images`, { method: 'POST', body: form })
  },
}
export const adminApi = {
  stats: (query) => request('/admin/stats/overview', { query }),
  auditLogs: (query) => request('/admin/audit-logs', { query }),
  orders: (query) => request('/consultation-orders', { query }),
  refunds: query => request('/consultation-orders/refunds', { query }),
  refundSummary: () => request('/consultation-orders/refunds/summary'),
  refundOrder: (id, body) => request(`/consultation-orders/${id}/refund`, { method: 'POST', body }),
  users: (query) => request('/admin/users', { query }),
  createUser: (body) => request('/admin/users', { method: 'POST', body }),
  updateUserStatus: (id, status) => request(`/admin/users/${id}/status`, { method: 'PATCH', body: { status } }),
  resetPassword: (id, newPassword) => request(`/admin/users/${id}/reset-password`, { method: 'POST', body: { newPassword } }),
}
export const reviewApi = {
  submit: (orderId, body) => request(`/consultation-orders/${orderId}/review`, { method: 'POST', body }),
  byOrder: (orderId) => request(`/consultation-orders/${orderId}/review`),
  byDoctor: (doctorId, query) => request(`/doctors/${doctorId}/reviews`, { query }),
  rating: (doctorId) => request(`/doctors/${doctorId}/rating`),
  moderate: (id, status) => request(`/admin/reviews/${id}/status`, { method: 'PATCH', body: { status } }),
}
export const prescriptionApi = {
  dispense: (id, version, voucherNo) => request(`/prescriptions/${id}/dispense`, { method: 'POST', body: { version, voucherNo } }),
  approve: (id, version, comment) => request(`/prescriptions/${id}/approve`, { method: 'POST', body: { version, comment } }),
  risks: (id) => request(`/prescriptions/${id}/risks`),
  reject: (id, version, reason) => request(`/prescriptions/${id}/reject`, { method: 'POST', body: { version, reason } }),
  createDraft: (orderId, body) => request(`/consultation-orders/${orderId}/prescriptions`, { method: 'POST', body }),
  updateDraft: (id, body) => request(`/prescriptions/${id}`, { method: 'PUT', body }),
  submit: (id, version) => request(`/prescriptions/${id}/submit`, { method: 'POST', body: { version } }),
  withdraw: (id, version) => request(`/prescriptions/${id}/withdraw`, { method: 'POST', body: { version } }),
  cancel: (id, version, reason) => request(`/prescriptions/${id}/cancel`, { method: 'POST', body: { version, reason } }),
  detail: (id) => request(`/prescriptions/${id}`),
  listMine: (query) => request('/prescriptions', { query }),
  byOrder: (orderId) => request(`/consultation-orders/${orderId}/prescriptions`),
  timeline: (id) => request(`/prescriptions/${id}/timeline`),
  pharmacyQueue: (query) => request('/pharmacy/prescriptions', { query }),
}
