// 绑定本次确认的订单，提交时不再读取可能已切换的详情抽屉。
export function cancellationTarget(order) {
  if (!order?.id || order.version == null || !['PENDING_PAYMENT', 'PENDING_ACCEPT'].includes(order.status)) return null
  return {
    id: order.id,
    orderNo: order.orderNo,
    doctorName: order.doctorName,
    version: order.version,
    paid: order.status === 'PENDING_ACCEPT',
  }
}

export function cancellationNotice(order) {
  return order.refundStatus === 'PENDING' ? '订单已取消，已支付金额进入待退款' : '订单已取消'
}
