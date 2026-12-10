/**
 * 电子处方笺：用 SVG 直接画出「可打印的一张纸」，同一份数据既能显示也能导出 PNG。
 *
 * 为什么不用第三方截图库：SVG 是矢量且自带布局信息，直接 <img> → canvas → PNG 即可，
 * 不引依赖、不改构建配置；字体用系统中文字体，保证离线可用。
 */

const W = 760
const PAD = 40

const STATUS_LABEL = {
  DRAFT: '草稿', PENDING_REVIEW: '待药师审核', REJECTED: '已驳回',
  PENDING_DISPENSING: '待发药', DISPENSED: '已核销', CANCELLED: '已作废',
}

function esc(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

/** 按字符数截断，避免长文本溢出列宽。 */
function clip(value, max) {
  const text = String(value ?? '')
  return text.length > max ? `${text.slice(0, max - 1)}…` : text
}

function dateOf(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

/**
 * 生成处方笺 SVG 字符串。
 * @param {object} prescription 处方详情（items 含快照字段）
 * @param {object} meta { patientName, orderNo, hospital, doctorName }
 */
export function buildPrescriptionSlip(prescription, meta = {}) {
  const items = prescription?.items || []
  const rowsHeight = Math.max(items.length, 1) * 34
  const height = 380 + rowsHeight + (items.length ? 0 : 20)
  const parts = []

  const text = (x, y, content, opts = {}) => {
    const { size = 13, color = '#0a0f2e', weight = 400, anchor = 'start', mono = false } = opts
    parts.push(
      `<text x="${x}" y="${y}" font-size="${size}" font-weight="${weight}" fill="${color}"`
      + ` text-anchor="${anchor}" font-family="${mono ? 'Consolas, monospace' : 'Microsoft YaHei, PingFang SC, sans-serif'}">`
      + `${esc(content)}</text>`,
    )
  }
  const line = (x1, y1, x2, y2, color = '#e1e6f1') =>
    parts.push(`<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${color}" stroke-width="1"/>`)

  parts.push(`<rect width="${W}" height="${height}" fill="#ffffff"/>`)
  parts.push(`<rect x="8" y="8" width="${W - 16}" height="${height - 16}" fill="none" stroke="#e1e6f1" stroke-width="1"/>`)

  // 抬头
  text(W / 2, 62, meta.hospital || '云诊方互联网医院', { size: 15, color: '#2e37a4', weight: 700, anchor: 'middle' })
  text(W / 2, 96, '电 子 处 方 笺', { size: 26, weight: 800, anchor: 'middle' })
  text(W / 2, 118, 'PRESCRIPTION', { size: 9, color: '#8c93ad', anchor: 'middle' })

  line(PAD, 136, W - PAD, 136)

  // 基本信息
  text(PAD, 162, `处方编号：${clip(prescription?.prescriptionNo, 28)}`, { size: 12 })
  text(W - PAD, 162, `开方日期：${dateOf(prescription?.submittedAt || prescription?.createdAt)}`, { size: 12, anchor: 'end' })
  text(PAD, 184, `患 者：${clip(meta.patientName || `ID ${prescription?.patientId ?? ''}`, 18)}`, { size: 12 })
  text(W - PAD, 184, `订单号：${clip(meta.orderNo, 26)}`, { size: 12, anchor: 'end' })
  text(PAD, 206, `状态：${STATUS_LABEL[prescription?.status] || prescription?.status || '—'}`, { size: 12, color: '#59617f' })

  // 诊断
  parts.push(`<rect x="${PAD}" y="222" width="${W - PAD * 2}" height="34" rx="6" fill="#f7f9fd"/>`)
  text(PAD + 12, 244, `临床诊断：${clip(prescription?.diagnosis || '未填写', 38)}`, { size: 12.5 })

  // 药品表
  const tableTop = 274
  parts.push(`<rect x="${PAD}" y="${tableTop}" width="${W - PAD * 2}" height="30" fill="#eef0ff"/>`)
  text(PAD + 10, tableTop + 20, 'Rp 药品名称', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(320, tableTop + 20, '规格', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(450, tableTop + 20, '数量', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(510, tableTop + 20, '用法用量', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(660, tableTop + 20, '天数', { size: 11.5, weight: 700, color: '#2e37a4' })

  if (!items.length) {
    text(W / 2, tableTop + 56, '本次问诊未开具药品', { size: 12, color: '#8c93ad', anchor: 'middle' })
  }
  items.forEach((item, index) => {
    const top = tableTop + 30 + index * 34
    if (index % 2 === 1) parts.push(`<rect x="${PAD}" y="${top}" width="${W - PAD * 2}" height="34" fill="#fbfcff"/>`)
    text(PAD + 10, top + 22, clip(item.drugNameSnapshot, 14), { size: 12 })
    text(320, top + 22, clip(item.specificationSnapshot, 9), { size: 11.5, color: '#59617f' })
    text(450, top + 22, `${item.quantity}`, { size: 12 })
    text(510, top + 22, clip(item.dosage, 12), { size: 11.5 })
    text(660, top + 22, `${item.days}`, { size: 12 })
    line(PAD, top + 34, W - PAD, top + 34, '#eef2f9')
  })

  const totalY = tableTop + 30 + rowsHeight + 34
  line(PAD, totalY - 18, W - PAD, totalY - 18)
  text(PAD, totalY + 4, '合计金额', { size: 12, color: '#59617f' })
  text(W - PAD, totalY + 4, `¥ ${prescription?.totalAmount ?? '0.00'}`, { size: 18, weight: 800, anchor: 'end' })

  // 签章区
  const signY = totalY + 62
  text(PAD, signY, `开方医师：${clip(meta.doctorName || `ID ${prescription?.doctorId ?? ''}`, 12)}`, { size: 12 })
  text(PAD + 220, signY, '审核药师：______________', { size: 12 })
  text(W - PAD, signY, '（电子签章）', { size: 11, color: '#8c93ad', anchor: 'end' })

  text(PAD, signY + 30, `有效期至：${dateOf(prescription?.validUntil)}`, { size: 11.5, color: '#59617f' })
  text(PAD, signY + 52, '本处方由云诊方平台生成，仅用于本次问诊，请遵医嘱用药。', { size: 10.5, color: '#8c93ad' })
  text(W - PAD, signY + 52, `RX-${prescription?.id ?? ''}`, { size: 10.5, color: '#8c93ad', anchor: 'end', mono: true })

  return `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${height}" viewBox="0 0 ${W} ${height}">${parts.join('')}</svg>`
}

/**
 * 把处方笺 SVG 转成 PNG 并触发下载。
 */export async function downloadPrescriptionPng(svg, filename = '电子处方.png') {
  const blob = new Blob([svg], { type: 'image/svg+xml;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  try {
    const image = await new Promise((resolve, reject) => {
      const img = new Image()
      img.onload = () => resolve(img)
      img.onerror = () => reject(new Error('处方图片生成失败'))
      img.src = url
    })
    const scale = 2
    const canvas = document.createElement('canvas')
    canvas.width = image.width * scale
    canvas.height = image.height * scale
    const ctx = canvas.getContext('2d')
    ctx.fillStyle = '#ffffff'
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    ctx.scale(scale, scale)
    ctx.drawImage(image, 0, 0)

    const link = document.createElement('a')
    link.download = filename
    link.href = canvas.toDataURL('image/png')
    link.click()
  } finally {
    URL.revokeObjectURL(url)
  }
}

/** 姓名脱敏：张患者 → 张**（处方流转单对外，只给最小必要信息）。 */
export function maskName(name) {
  const text = String(name ?? '').trim()
  if (text.length <= 1) return text || '**'
  return text[0] + '*'.repeat(Math.min(text.length - 1, 2))
}

/**
 * 处方流转单：处方审核通过后出站给药房的凭证，药房凭单发药，药师事后代录核销。
 *
 * @param {object} prescription 处方详情
 * @param {object} meta { patientName, doctorName, pharmacy }
 */
export function buildTransferSlip(prescription, meta = {}) {
  const W = 720
  const PAD = 40
  const items = prescription?.items || []
  const rowsHeight = Math.max(items.length, 1) * 34
  const height = 400 + rowsHeight
  const parts = []

  const text = (x, y, content, opts = {}) => {
    const { size = 13, color = '#0a0f2e', weight = 400, anchor = 'start' } = opts
    parts.push(
      `<text x="${x}" y="${y}" font-size="${size}" font-weight="${weight}" fill="${color}"`
      + ` text-anchor="${anchor}" font-family="Microsoft YaHei, PingFang SC, sans-serif">${esc(content)}</text>`,
    )
  }
  const line = (x1, y1, x2, y2, color = '#e1e6f1') =>
    parts.push(`<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${color}" stroke-width="1"/>`)

  parts.push(`<rect width="${W}" height="${height}" fill="#ffffff"/>`)
  parts.push(`<rect x="8" y="8" width="${W - 16}" height="${height - 16}" fill="none" stroke="#e1e6f1"/>`)

  text(W / 2, 58, meta.hospital || '云诊方互联网医院', { size: 14, color: '#2e37a4', weight: 700, anchor: 'middle' })
  text(W / 2, 90, '处 方 流 转 单', { size: 24, weight: 800, anchor: 'middle' })
  text(W / 2, 110, 'PRESCRIPTION TRANSFER NOTE', { size: 9, color: '#8c93ad', anchor: 'middle' })
  line(PAD, 126, W - PAD, 126)

  text(PAD, 152, `流转单号：TF-${clip(prescription?.prescriptionNo, 24)}`, { size: 12 })
  text(W - PAD, 152, `生成时间：${dateOf(prescription?.dispensedAt || prescription?.validUntil)}`, { size: 12, anchor: 'end' })
  text(PAD, 176, `处方号：${clip(prescription?.prescriptionNo, 26)}`, { size: 12 })
  text(W - PAD, 176, `有效期至：${dateOf(prescription?.validUntil)}`, { size: 12, anchor: 'end' })
  text(PAD, 200, `患 者：${meta.patientName ? maskName(meta.patientName) : `ID ${prescription?.patientId ?? ''}`}`, { size: 12 })
  text(W - PAD, 200, `开方医师：${clip(meta.doctorName || `ID ${prescription?.doctorId ?? ''}`, 14)}`, { size: 12, anchor: 'end' })
  text(PAD, 224, `临床诊断：${clip(prescription?.diagnosis || '未填写', 34)}`, { size: 12 })

  const tableTop = 248
  parts.push(`<rect x="${PAD}" y="${tableTop}" width="${W - PAD * 2}" height="30" fill="#eef0ff"/>`)
  text(PAD + 10, tableTop + 20, '药品名称', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(300, tableTop + 20, '规格', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(430, tableTop + 20, '数量', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(480, tableTop + 20, '用法用量', { size: 11.5, weight: 700, color: '#2e37a4' })
  text(620, tableTop + 20, '天数', { size: 11.5, weight: 700, color: '#2e37a4' })

  if (!items.length) {
    text(W / 2, tableTop + 56, '无药品明细', { size: 12, color: '#8c93ad', anchor: 'middle' })
  }
  items.forEach((item, index) => {
    const top = tableTop + 30 + index * 34
    if (index % 2 === 1) parts.push(`<rect x="${PAD}" y="${top}" width="${W - PAD * 2}" height="34" fill="#fbfcff"/>`)
    text(PAD + 10, top + 22, clip(item.drugNameSnapshot, 13), { size: 12 })
    text(300, top + 22, clip(item.specificationSnapshot, 9), { size: 11.5, color: '#59617f' })
    text(430, top + 22, `${item.quantity}`, { size: 12 })
    text(480, top + 22, clip(item.dosage, 11), { size: 11.5 })
    text(620, top + 22, `${item.days}`, { size: 12 })
    line(PAD, top + 34, W - PAD, top + 34, '#eef2f9')
  })

  const afterTable = tableTop + 30 + rowsHeight + 34
  line(PAD, afterTable, W - PAD, afterTable)
  text(PAD, afterTable + 26, `去向：${clip(meta.pharmacy || '合作药房（线下）', 30)}`, { size: 12 })
  text(W - PAD, afterTable + 26, `共 ${items.length} 种`, { size: 11, color: '#59617f', anchor: 'end' })

  const signY = afterTable + 74
  text(PAD, signY, '药房签收人：______________', { size: 12 })
  text(PAD + 250, signY, '签收日期：______________', { size: 12 })
  text(W - PAD, signY, '（药房盖章）', { size: 11, color: '#8c93ad', anchor: 'end' })
  text(PAD, signY + 30, '药房凭本单发药，实际发药后由药师在平台代录核销，完成处方闭环。', { size: 10.5, color: '#8c93ad' })

  return `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${height}" viewBox="0 0 ${W} ${height}">${parts.join('')}</svg>`
}
