// 可用性由服务端按整单判定，不从工作台的最近处方列表推断。
export function endDecision(order, completion) {
  if (order?.status !== 'IN_CONSULTATION' || !order.id || order.version == null
    || !Array.isArray(completion?.blockingPrescriptions) || completion.blockingPrescriptions.length) {
    return null
  }
  const usable = completion.usablePrescription
  return {
    id: order.id, version: order.version, noPrescription: !usable,
    prescriptionId: usable?.id, prescriptionStatus: usable?.status,
  }
}

export function sameDecision(target, current) {
  return Boolean(target && current && target.id === current.id && target.version === current.version
    && target.noPrescription === current.noPrescription && target.prescriptionId === current.prescriptionId
    && target.prescriptionStatus === current.prescriptionStatus)
}
