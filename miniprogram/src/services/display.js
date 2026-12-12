export function dateTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

export const statusLabels = {
  PENDING_PAYMENT: '待支付',
  PENDING_ACCEPT: '待接诊',
  IN_CONSULTATION: '问诊中',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}

export function statusClass(status) {
  if (status === 'IN_CONSULTATION') return 'live'
  if (status === 'PENDING_PAYMENT' || status === 'PENDING_ACCEPT') return 'pending'
  return ''
}

export function orderActions(order) {
  const pay = order.status === 'PENDING_PAYMENT'
  const completed = order.status === 'COMPLETED'
  const active = order.status === 'IN_CONSULTATION'
  return {
    pay,
    cancel: pay || order.status === 'PENDING_ACCEPT',
    chat: active || completed,
    prescribe: (active || completed) && !order.noPrescription,
    review: completed,
  }
}
