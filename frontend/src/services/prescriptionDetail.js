export function snapshotItem(item) {
  return {
    drugName: item.drugNameSnapshot,
    specification: item.specificationSnapshot,
    unitPrice: item.unitPriceSnapshot,
    subtotal: item.subtotal,
  }
}

// 按订单查询的 403 同时表示未开方或无权查看。仅在确认归属、状态及处方数后允许新建。
export async function prescriptionForOrder(orderId, orders, prescriptions) {
  try {
    return await prescriptions.byOrder(orderId)
  } catch (error) {
    if (![403, 404].includes(error.status)) throw error
    const order = await orders.detail(orderId)
    if (order.status !== 'IN_CONSULTATION') throw new Error('该订单已不在问诊中', { cause: error })
    const page = await prescriptions.listMine({ orderId, page: 1, size: 1 })
    if (Number(page.total) !== 0) throw error
    return null
  }
}
