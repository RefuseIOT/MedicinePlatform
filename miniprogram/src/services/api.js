import { useSession } from '../stores/session.js'
import { createClient, queryString } from './client.js'

const base = (import.meta.env.VITE_API_BASE_URL || 'http://127.0.0.1:8080/api/v1').replace(/\/+$/, '')

export function useApi() {
  const request = createClient(base, uni, useSession())
  const post = (path, data, anonymous = false) => request(path, { method: 'POST', data, anonymous })
  const orders = '/consultation-orders'
  const order = id => orders + '/' + id
  const messages = id => order(id) + '/messages'
  return {
    login: (phone, password) => post('/auth/login', { phone, password }, true),
    register: data => post('/auth/register', data, true),
    forgotPasswordEnabled: () => request('/auth/forgot-password', { anonymous: true }),
    forgotPassword: data => post('/auth/forgot-password', data, true),
    me: () => request('/auth/me'),
    logout: () => post('/auth/logout'),
    departments: () => request('/departments'),
    doctors: params => request('/doctors' + queryString(params)),
    doctor: id => request('/doctors/' + id),
    reviews: (id, params) => request('/doctors/' + id + '/reviews' + queryString(params)),
    orders: params => request(orders + queryString(params)),
    order: id => request(order(id)),
    create: (doctorId, illnessDescription) => post(orders, { doctorId, illnessDescription }),
    pay: (id, version, password) => post(order(id) + '/pay', { version, password }),
    cancel: (id, version, reason) => post(order(id) + '/cancel', { version, reason }),
    prescription: id => request(order(id) + '/prescriptions'),
    review: id => request(order(id) + '/review'),
    submitReview: (id, data) => post(order(id) + '/review', data),
    messages: (id, params) => request(messages(id) + '/window' + queryString(params)),
    sendText: (id, content) => post(messages(id), { messageType: 'TEXT', content }),
    upload: (id, filePath) => request(messages(id) + '/images', { filePath }),
    sendImage: (id, imagePath) => post(messages(id), { messageType: 'IMAGE', imagePath }),
    image: (id, name) => request(messages(id) + '/images/' + encodeURIComponent(name), { download: true }),
  }
}
