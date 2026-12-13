/** 审计日志的存储值是稳定英文码，页面展示统一转中文。 */
export const ACTION_OPTIONS = [
  { value: 'LOGIN', label: '登录' },
  { value: 'PASSWORD_RESET', label: '找回密码' },
  { value: 'ORDER_CREATE', label: '创建订单' },
  { value: 'ORDER_PAY', label: '订单支付' },
  { value: 'ORDER_ACCEPT', label: '医生接诊' },
  { value: 'ORDER_REJECT', label: '医生拒诊' },
  { value: 'ORDER_END', label: '结束问诊' },
  { value: 'ORDER_CANCEL', label: '取消订单' },
  { value: 'ORDER_REFUND', label: '确认退款' },
  { value: 'PRESCRIPTION_SUBMIT', label: '提交处方' },
  { value: 'PRESCRIPTION_APPROVE', label: '审方通过' },
  { value: 'PRESCRIPTION_REJECT', label: '审方驳回' },
  { value: 'PRESCRIPTION_DISPENSE', label: '处方核销' },
  { value: 'PRESCRIPTION_WITHDRAW', label: '撤回处方' },
  { value: 'PRESCRIPTION_CANCEL', label: '处方作废' },
  { value: 'PRESCRIPTION_EXPIRE', label: '处方过期' },
  { value: 'REVIEW_CREATE', label: '提交评价' },
  { value: 'REVIEW_MODERATE', label: '评价审核' },
  { value: 'USER_CREATE', label: '创建账号' },
  { value: 'USER_STATUS_CHANGE', label: '启停账号' },
  { value: 'USER_RESET_PASSWORD', label: '重置密码' },
]

const ACTION_LABELS = Object.fromEntries(ACTION_OPTIONS.map((item) => [item.value, item.label]))
const ROLE_LABELS = { PATIENT: '患者', DOCTOR: '医生', PHARMACIST: '药师', ADMIN: '管理员', SYSTEM: '系统' }
const TARGET_LABELS = { ORDER: '订单', PRESCRIPTION: '处方', USER: '用户', DRUG: '药品' }
const RESULT_LABELS = { SUCCESS: '成功', FAILURE: '失败' }

export function actionLabel(value) {
  return Object.hasOwn(ACTION_LABELS, value) ? ACTION_LABELS[value] : value || '—'
}

export function roleLabel(value) {
  return ROLE_LABELS[value] || value || '—'
}

export function targetLabel(value) {
  return TARGET_LABELS[value] || value || '—'
}

export function resultLabel(value) {
  return RESULT_LABELS[value] || value || '—'
}

export function targetText(record) {
  if (!record?.targetType) return '—'
  return record.targetId == null
    ? targetLabel(record.targetType)
    : `${targetLabel(record.targetType)} #${record.targetId}`
}

export function operatorLabel({ actorRole, operatorId, operatorName }) {
  if (actorRole === 'SYSTEM' && operatorId == null) return '系统'
  if (operatorId == null) return '—'
  return `${operatorName || '用户'} #${operatorId}`
}

function csvCell(value) {
  let text = String(value ?? '')
  // 电子表格可能把姓名等文本识别成公式，即使单元格已用双引号包裹。
  if (/^\s*[=+@-]|^[\t\r\n]/.test(text)) text = "'" + text
  return /[",\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
}

export function auditCsv(rows) {
  const header = ['ID', '时间', '动作', '目标类型', '目标ID', '操作人ID', '操作角色', '结果', '客户端IP', '详情',
    '动作说明', '目标说明', '操作人姓名', '角色说明', '结果说明']
  const lines = rows.map(row => [
    row.id, row.createdAt, row.action, row.targetType, row.targetId, row.operatorId,
    row.actorRole, row.result, row.clientIp, JSON.stringify(row.detail ?? {}),
    actionLabel(row.action), targetLabel(row.targetType),
    row.actorRole === 'SYSTEM' && row.operatorId == null ? '系统' : row.operatorName,
    roleLabel(row.actorRole), resultLabel(row.result),
  ].map(csvCell).join(','))
  return [header.join(','), ...lines].join('\r\n')
}
