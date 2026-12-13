<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  EditOutlined,
  EyeOutlined,
  PlusOutlined,
  ReloadOutlined,
} from '@ant-design/icons-vue'
import { prescriptionForOrder, snapshotItem } from '@/services/prescriptionDetail.js'
import { message } from 'ant-design-vue'
import { drugApi, orderApi, prescriptionApi } from '@/services/api'

const route = useRoute()
const router = useRouter()
const orders = ref([]), drugs = ref([]), loading = ref(true), busy = ref(false), pending = ref('')
const error = ref('')
const detailMode = computed(() => Boolean(route.query.prescriptionId || route.query.orderId || route.query.draft))
const detailReady = ref(false)
let requestId = 0

const form = reactive({
  id: '',
  prescriptionNo: '',
  orderId: '',
  patientId: '',
  patientName: '',
  status: 'DRAFT',
  version: '',
  diagnosis: '',
  rejectReason: '',
  totalAmount: '',
  items: [],
})

const statusLabel = {
  DRAFT: '草稿', PENDING_REVIEW: '待药师审核', REJECTED: '已驳回',
  PENDING_DISPENSING: '待核销', DISPENSED: '已核销', CANCELLED: '已作废',
}
const statusColor = {
  DRAFT: 'default', PENDING_REVIEW: 'processing', REJECTED: 'error',
  PENDING_DISPENSING: 'warning', DISPENSED: 'success', CANCELLED: 'default',
}
const statusOptions = [
  { value: '', label: '全部状态' },
  ...Object.entries(statusLabel).map(([value, label]) => ({ value, label })),
]
const showCancel = ref(false)
const cancelReason = ref('')

function canEdit(status) {
  return ['DRAFT', 'REJECTED'].includes(status)
}

const editable = computed(() => !form.id || canEdit(form.status))

/* ----------------------------- 处方列表（按患者姓名查找） ----------------------------- */

const list = ref([])
const listLoading = ref(false)
const listTotal = ref(0)
const savedList = window.history.state?.prescriptionList
const listPage = ref(savedList?.page || 1)
const listSize = 8
const listKeyword = ref(savedList?.keyword || '')
const listStatus = ref(savedList?.status || '')
const listTotalPages = computed(() => Math.max(1, Math.ceil(listTotal.value / listSize)))

const listColumns = [
  { title: '患者', key: 'patient', width: 140 },
  { title: '状态', key: 'status', width: 130 },
  { title: '诊断', key: 'diagnosis', ellipsis: true },
  { title: '明细', key: 'items', width: 130 },
  { title: '总额', key: 'total', width: 110, align: 'right' },
  { title: '更新时间', key: 'updatedAt', width: 160 },
  { title: '操作', key: 'actions', width: 120, align: 'right' },
]

async function loadList(page = listPage.value) {
  error.value = ''
  listLoading.value = true
  try {
    const data = await prescriptionApi.listMine({
      page,
      size: listSize,
      status: listStatus.value || undefined,
      patientName: listKeyword.value.trim() || undefined,
    })
    list.value = data?.items || []
    listTotal.value = Number(data?.total || 0)
    listPage.value = Number(data?.page || page)
    // 当前页被筛空时自动退回上一页，避免停在空白页
    if (!list.value.length && listPage.value > 1) await loadList(listPage.value - 1)
  } catch (e) {
    error.value = `处方列表加载失败：${e.message}`
  } finally {
    listLoading.value = false
  }
}

function searchList() {
  listPage.value = 1
  loadList(1)
}

function resetSearch() {
  listKeyword.value = ''
  listStatus.value = ''
  searchList()
}

function goPage(delta) {
  const next = listPage.value + delta
  if (next < 1 || next > listTotalPages.value) return
  listPage.value = next
  loadList(next)
}

function listState() {
  return { prescriptionList: { keyword: listKeyword.value, status: listStatus.value, page: listPage.value } }
}

function openPrescription(id) {
  router.push({ path: route.path, state: listState(), query: { prescriptionId: String(id) } })
}

function openNewDraft() {
  router.push({ path: route.path, state: listState(), query: { draft: '1' } })
}

function backToList() {
  router.replace({ path: route.path, state: listState() })
}

/* ----------------------------- 结构化剂量与单位联动 ----------------------------- */

const MASS_FACTOR = { g: 1, mg: 0.001, ug: 0.000001 }
const COUNT_UNITS = new Set(['粒', '片', '袋', '支', '丸', '滴', '贴', '瓶'])
const UNIT_LABEL = {
  g: '克', mg: '毫克', ug: '微克', ml: '毫升',
  粒: '粒', 片: '片', 袋: '袋', 支: '支', 丸: '丸', 滴: '滴', 贴: '贴', 瓶: '瓶',
}

function normalizeUnit(unit) {
  const value = String(unit || '').trim().toLowerCase()
  if (['克', 'g', 'gram'].includes(value)) return 'g'
  if (['毫克', 'mg'].includes(value)) return 'mg'
  if (['微克', 'μg', 'ug', 'mcg'].includes(value)) return 'ug'
  if (['毫升', 'ml'].includes(value)) return 'ml'
  return String(unit || '').trim()
}

function unitLabel(unit) {
  return UNIT_LABEL[normalizeUnit(unit)] || unit || ''
}

function drugById(drugId) {
  return drugs.value.find((drug) => String(drug.id) === String(drugId)) || null
}

/** 从规格（如 0.25g×24粒）里解析最小包装单位，决定“粒/片/袋”这类单位选项。 */
function packagingUnit(drug) {
  const matched = String(drug?.specification || '').match(/[×x*]\s*\d+\s*(粒|片|袋|支|丸|滴|贴|瓶)/)
  return matched ? matched[1] : ''
}

const isMassUnit = (unit) => ['g', 'mg', 'ug'].includes(normalizeUnit(unit))

function unitOptionsFor(record) {
  const options = ['g', 'mg', 'ug']
  const pack = packagingUnit(drugById(record.drugId))
  if (pack && !options.includes(pack)) options.push(pack)
  if (normalizeUnit(drugById(record.drugId)?.doseUnit) === 'ml') options.push('ml')
  const current = normalizeUnit(record.doseUnit)
  if (current && !options.includes(current)) options.push(current)
  return options.map((value) => ({ value, label: UNIT_LABEL[value] || value }))
}

/**
 * 单次剂量 → 药品最小单位数（粒/片/袋）。
 *
 * 与后端 DoseCalculator 同一套规则：质量单位按 drug.strength 折算，
 * 粒/片/袋按最小单位直接计数，无法换算时保留手填数量。
 */
function unitsPerDose(record) {
  const dose = Number(record.singleDose)
  if (!(dose > 0)) return null
  const unit = normalizeUnit(record.doseUnit)
  const drug = drugById(record.drugId)
  if (isMassUnit(unit)) {
    const doseGram = dose * MASS_FACTOR[unit]
    const strength = Number(drug?.strength)
    const strengthUnit = normalizeUnit(drug?.doseUnit)
    if (strength > 0 && isMassUnit(strengthUnit)) {
      return Math.round(doseGram / (strength * MASS_FACTOR[strengthUnit]) * 1e6) / 1e6
    }
    return null
  }
  if (unit === 'ml') {
    const strength = Number(drug?.strength)
    if (strength > 0 && normalizeUnit(drug?.doseUnit) === 'ml') return Math.round(dose / strength * 1e6) / 1e6
  }
  return COUNT_UNITS.has(unit) ? dose : null
}

function structuredComplete(record) {
  return Number(record.singleDose) > 0
    && Number(record.frequencyPerDay) > 0
    && Number(record.days) > 0
    && Boolean(record.doseUnit)
}

function formatNumber(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) return ''
  return String(Number(number.toFixed(3)))
}

function dosageText(record) {
  if (!structuredComplete(record)) return record.dosage || ''
  return `每次 ${formatNumber(record.singleDose)}${unitLabel(record.doseUnit)}，每日 ${record.frequencyPerDay} 次，共 ${record.days} 天`
}

/** 天数/剂量/次数/单位变化 → 自动重算总量与用法用量（向上取整到最小单位）。 */
function recalcFromDose(record) {
  const perDose = unitsPerDose(record)
  const frequency = Number(record.frequencyPerDay)
  const days = Number(record.days)
  if (perDose > 0 && frequency > 0 && days > 0) {
    // 减 1e-9 再向上取整，避免 500mg 折算成 2.0000000001 粒后被进成 3 粒
    const total = Math.ceil(perDose * frequency * days - 1e-9)
    record.quantity = Math.max(1, total)
  }
  record.dosage = dosageText(record)
}

function calculated(record) {
  return structuredComplete(record) && unitsPerDose(record) > 0
}

const estimatedTotal = computed(() => {
  if (form.items.some(item => item.quantity > 999 || !drugById(item.drugId))) return null
  const total = form.items.reduce((sum, item) => {
    const price = Number(drugById(item.drugId)?.unitPrice)
    const quantity = Number(item.quantity)
    if (!Number.isFinite(price) || !Number.isFinite(quantity)) return sum
    return sum + price * quantity
  }, 0)
  return total.toFixed(2)
})

/* ----------------------------- 药品与订单选项 ----------------------------- */

const orderOptions = computed(() => {
  const options = orders.value.map((order) => ({
    value: String(order.id),
    label: `${order.patientName || `患者 ${order.patientId}`} · ${order.orderNo}`,
  }))
  if (form.orderId && !options.some((item) => item.value === String(form.orderId))) {
    options.unshift({
      value: String(form.orderId),
      label: `患者 ${form.patientName || form.patientId || '—'} · 订单 #${form.orderId}`,
    })
  }
  return options
})

const searchResults = ref([])
const drugKeyword = ref('')
const drugPage = ref(0)
const moreDrugs = ref(false)
const searchingDrugs = ref(false)
let drugSearch = 0
function cacheDrugs(rows) {
  const catalog = new Map(drugs.value.map(row => [String(row.id), row]))
  for (const row of rows) catalog.set(String(row.id), row)
  drugs.value = [...catalog.values()]
}

async function searchDrugs(keyword = '', next = 1) {
  const request = ++drugSearch
  drugKeyword.value = keyword
  if (next === 1) searchResults.value = []
  searchingDrugs.value = true
  try {
    const data = await drugApi.list({ status: 'ENABLED', keyword: keyword.trim(), page: next, size: 30 })
    if (request !== drugSearch) return
    cacheDrugs(data.items)
    searchResults.value.push(...data.items)
    drugPage.value = next
    moreDrugs.value = next * data.size < Number(data.total)
  } catch (e) {
    if (request === drugSearch) error.value = e.message
  } finally {
    if (request === drugSearch) searchingDrugs.value = false
  }
}

function scrollDrugs(event) {
  const list = event.target
  if (moreDrugs.value && !searchingDrugs.value && list.scrollTop + list.clientHeight >= list.scrollHeight - 8) {
    searchDrugs(drugKeyword.value, drugPage.value + 1)
  }
}

function drugOptions(record) {
  const rows = searchResults.value
  const options = rows.map(drug => ({
    value: String(drug.id), label: `${drug.name} · ${drug.specification} · ¥${drug.unitPrice}`,
  }))
  if (record.drugId && !options.some(option => option.value === record.drugId)) {
    options.unshift({ value: record.drugId, label: drugById(record.drugId)?.name || record.drugName })
  }
  return options
}

const doseWarnings = computed(() => {
  const warnings = []
  form.items.forEach((item, index) => {
    const name = (editable.value ? drugById(item.drugId)?.name : item.drugName) || `第 ${index + 1} 行`
    const quantity = Number(item.quantity)
    const frequency = item.frequencyPerDay === null || item.frequencyPerDay === ''
      ? null : Number(item.frequencyPerDay)
    const singleDose = item.singleDose === null || item.singleDose === ''
      ? null : Number(item.singleDose)
    if (quantity > 99 && quantity <= 999) warnings.push(`${name}：请核对总量 ${quantity} 和计量单位`)
    if (frequency != null && frequency > 6) warnings.push(`${name}：每日 ${frequency} 次，常规不超过 6 次`)
    if (singleDose != null && singleDose > 100) {
      // 毫克/微克换算成克后再判断，避免 500 毫克被误报成 500 克
      const massUnit = isMassUnit(item.doseUnit) ? normalizeUnit(item.doseUnit) : null
      const doseInGram = massUnit ? singleDose * MASS_FACTOR[massUnit] : null
      if (doseInGram === null || doseInGram > 100) {
        warnings.push(`${name}：单次剂量 ${singleDose}${unitLabel(item.doseUnit)}，请核对单位和剂量`)
      }
    }
  })
  return warnings
})

const columns = [
  { title: '#', key: 'index', width: 48, align: 'center' },
  { title: '药品', key: 'drugId', width: 230 },
  { title: '数量', key: 'quantity', width: 90 },
  { title: '单次剂量', key: 'singleDose', width: 100 },
  { title: '单位', key: 'doseUnit', width: 96 },
  { title: '每日次数', key: 'frequencyPerDay', width: 96 },
  { title: '天数', key: 'days', width: 84 },
  { title: '用法用量', key: 'dosage', width: 240 },
  { title: '操作', key: 'actions', width: 120, fixed: 'right', align: 'center' },
]

/** 只读详情用普通表格展示，不用置灰输入框，避免“看不清”。 */
const readonlyColumns = [
  { title: '#', key: 'index', width: 52, align: 'center' },
  { title: '药品', key: 'drug', width: 210 },
  { title: '单价', key: 'price', width: 90 },
  { title: '小计', key: 'subtotal', width: 90 },
  { title: '数量', key: 'quantity', width: 100 },
  { title: '单次剂量', key: 'dose', width: 140 },
  { title: '每日次数', key: 'frequency', width: 110 },
  { title: '天数', key: 'days', width: 90 },
  { title: '用法用量', key: 'dosage' },
]

function readDose(item) {
  if (item.singleDose === null || item.singleDose === undefined || item.singleDose === '') return '—'
  return `${formatNumber(item.singleDose)}${unitLabel(item.doseUnit)}`
}

let itemSeq = 0
function nextKey() { itemSeq += 1; return itemSeq }

function addItem() {
  if (form.items.length < 5) {
    form.items.push({
      key: nextKey(), drugId: '', quantity: 1, dosage: '', days: 1,
      singleDose: null, doseUnit: 'g', frequencyPerDay: null,
    })
  }
}
function move(index, offset) {
  const next = index + offset
  if (next < 0 || next >= form.items.length) return
  ;[form.items[index], form.items[next]] = [form.items[next], form.items[index]]
}

function payload() {
  return {
    diagnosis: form.diagnosis.trim(),
    items: form.items.map((item) => ({
      drugId: String(item.drugId),
      quantity: Number(item.quantity),
      dosage: (item.dosage || '').trim(),
      days: Number(item.days),
      singleDose: item.singleDose === '' || item.singleDose === null ? null : Number(item.singleDose),
      doseUnit: item.doseUnit || null,
      frequencyPerDay: item.frequencyPerDay === '' || item.frequencyPerDay === null
        ? null : Number(item.frequencyPerDay),
    })),
  }
}

function validate({ forSubmit = false } = {}) {
  if (!form.id && !form.orderId) return '请选择问诊中订单'
  if (!form.id && !orders.value.some((order) => String(order.id) === String(form.orderId))) {
    return '请选择当前问诊中的订单；已结束订单不能再新建处方'
  }
  if (form.diagnosis.length > 500) return '诊断最多 500 字'
  if (forSubmit && !form.diagnosis.trim()) return '提交审核前必须填写诊断'
  if (forSubmit && !form.items.length) return '提交审核前至少需要 1 条处方明细'
  if (form.items.length > 5) return '处方明细最多 5 条'
  if (new Set(form.items.map((item) => String(item.drugId))).size !== form.items.length) {
    return '同一药品不能重复添加'
  }
  if (form.items.some(item => item.quantity > 999)) return '处方明细数量超过 999，请核对后再保存'
  if (form.items.some((item) => !item.drugId || item.quantity < 1 || item.quantity > 999
    || !String(item.dosage || '').trim() || item.dosage.length > 255
    || item.days < 1 || item.days > 30)) {
    return '请完整填写药品、数量 1–999、用法用量和用药天数 1–30'
  }
  if (form.items.some((item) => item.frequencyPerDay !== null && item.frequencyPerDay !== ''
    && (Number(item.frequencyPerDay) < 1 || Number(item.frequencyPerDay) > 6))) {
    return '每日次数需在 1–6 次之间，请核对是否多输了一个 0'
  }
  return ''
}

async function hydrate(data, request = requestId) {
  const missing = new Set((data.items || []).map(item => String(item.drugId)).filter(id => !drugById(id)))
  // A saved prescription can reference a drug outside the currently visible search results.
  for (let page = 1; canEdit(data.status) && missing.size; page++) {
    const result = await drugApi.list({ page, size: 100 })
    if (request !== requestId) return
    cacheDrugs(result.items.filter(row => missing.delete(String(row.id))))
    if (!result.items.length || page * result.size >= Number(result.total)) break
  }
  if (request !== requestId) return
  Object.assign(form, {
    id: String(data.id),
    prescriptionNo: data.prescriptionNo,
    orderId: String(data.orderId),
    patientId: String(data.patientId),
    patientName: data.patientName || '',
    status: data.status,
    version: data.version,
    diagnosis: data.diagnosis || '',
    rejectReason: data.rejectReason || '',
    totalAmount: String(data.totalAmount || '0.00'),
    items: (data.items || []).map((item) => ({
      key: nextKey(),
      drugId: String(item.drugId),
      ...snapshotItem(item),
      quantity: item.quantity,
      dosage: item.dosage ?? '',
      days: item.days,
      singleDose: item.singleDose ?? null,
      doseUnit: normalizeUnit(item.doseUnit ?? 'g') || 'g',
      frequencyPerDay: item.frequencyPerDay ?? null,
    })),
  })
}

function newDraft(orderId = '') {
  Object.assign(form, {
    id: '', prescriptionNo: '', orderId: orderId ? String(orderId) : '', patientId: '',
    patientName: '', status: 'DRAFT', version: '', diagnosis: '', rejectReason: '',
    totalAmount: '', items: [],
  })
  error.value = ''
}

async function saveDraft() {
  error.value = validate()
  if (error.value) return
  const request = requestId
  busy.value = true
  pending.value = 'save'
  try {
    const isUpdate = Boolean(form.id)
    const data = isUpdate
      ? await prescriptionApi.updateDraft(form.id, { ...payload(), version: form.version })
      : await prescriptionApi.createDraft(form.orderId, payload())
    await hydrate(data, request)
    if (request !== requestId) return
    message.success(isUpdate ? '处方草稿已保存，可继续编辑' : '处方草稿已创建，可继续编辑')
    if (!isUpdate) await router.replace({ path: route.path, state: listState(), query: { prescriptionId: form.id } })
  } catch (e) {
    if (request !== requestId) return
    error.value = e.status === 409 ? `处方状态或版本已变化：${e.message}` : e.message
  } finally {
    busy.value = false
    pending.value = ''
  }
}

async function submit() {
  error.value = validate({ forSubmit: true })
  if (error.value) return
  if (!form.id) {
    error.value = '请先保存草稿，再提交审核'
    return
  }
  const request = requestId
  busy.value = true
  pending.value = 'submit'
  try {
    const saved = await prescriptionApi.updateDraft(form.id, { ...payload(), version: form.version })
    await hydrate(saved, request)
    if (request !== requestId) return
    await hydrate(await prescriptionApi.submit(form.id, form.version), request)
    if (request !== requestId) return
    message.success('处方已提交药师审核')
  } catch (e) {
    if (request !== requestId) return
    error.value = e.status === 409 ? `处方状态或版本已变化：${e.message}` : e.message
  } finally {
    busy.value = false
    pending.value = ''
  }
}

async function resolvePrescription(action) {
  const reason = cancelReason.value.trim()
  if (action === 'cancel' && reason.length < 2) {
    return
  }
  const request = requestId
  busy.value = true
  pending.value = action
  error.value = ''
  try {
    const result = action === 'withdraw'
      ? await prescriptionApi.withdraw(form.id, form.version)
      : await prescriptionApi.cancel(form.id, form.version, reason)
    await hydrate(result, request)
    if (request !== requestId) return
    showCancel.value = false
    message.success(action === 'withdraw' ? '已撤回，处方回到草稿' : '处方已作废')
  } catch (e) {
    if (request !== requestId) return
    showCancel.value = false
    error.value = e.message
  } finally {
    busy.value = false
    pending.value = ''
  }
}

async function loadOptions(fetchPage, filters) {
  const rows = []
  let page = 1
  while (true) {
    const data = await fetchPage({ ...filters, page, size: 100 })
    rows.push(...data.items)
    if (!data.items.length || page * data.size >= Number(data.total)) return rows
    page++
  }
}

// 详情由路由驱动。只在编辑时加载目录，历史处方不依赖当前药品是否仍在售。
watch(() => route.query, async ({ prescriptionId, orderId, draft }) => {
  if (route.name !== 'doctor-prescriptions') return
  const request = ++requestId
  detailReady.value = false
  showCancel.value = false
  cancelReason.value = ''
  newDraft()
  loading.value = detailMode.value
  if (!detailMode.value) {
    await loadList()
    return
  }
  window.scrollTo(0, 0)
  try {
    let data
    if (prescriptionId) data = await prescriptionApi.detail(prescriptionId)
    else if (orderId) data = await prescriptionForOrder(orderId, orderApi, prescriptionApi)
    else if (draft !== '1') throw new Error('无效的处方入口')
    if (request !== requestId) return
    if (!data || canEdit(data.status)) {
      await searchDrugs()
      if (!data) {
        const rows = await loadOptions(orderApi.doctorList, { status: 'IN_CONSULTATION' })
        if (request !== requestId) return
        orders.value = rows
        if (orderId && !rows.some(row => String(row.id) === orderId)) throw new Error('该订单已不在问诊中')
      }
    }
    if (request !== requestId) return
    if (data) await hydrate(data, request)
    else newDraft(orderId)
    if (request === requestId) detailReady.value = true
  } catch (e) {
    if (request === requestId) error.value = e.status === 403 ? '无权访问该订单或处方' : e.message
  } finally {
    if (request === requestId) loading.value = false
  }
}, { immediate: true })
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">
          {{ detailMode ? (!detailReady || form.id ? '处方详情' : '新建处方') : '处方管理' }}
        </h1>
      </div>
      <div class="page-actions">
        <template v-if="detailMode">
          <a-button :disabled="busy" @click="backToList">返回处方列表</a-button>
        </template>
        <template v-else>
          <a-button :loading="listLoading" :disabled="listLoading || busy" @click="loadList()">
            <template #icon><ReloadOutlined /></template>
            刷新数据
          </a-button>
          <a-button type="primary" @click="openNewDraft">
            <template #icon><PlusOutlined /></template>
            新建草稿
          </a-button>
        </template>
      </div>
    </div>

    <a-alert v-if="error" type="error" show-icon :message="error" class="page-alert" />

    <!-- 我的处方：用患者姓名 / 状态查找，不再要求医生记住处方 ID -->
    <a-card v-if="!detailMode" :bordered="false" class="list-card">
      <template #title>
        <a-space :size="12" wrap>
          <span>我的处方</span>
          <a-typography-text type="secondary" class="section-hint">
            共 {{ listTotal }} 张，按更新时间倒序
          </a-typography-text>
        </a-space>
      </template>

      <div class="toolbar list-toolbar">
        <a-input-search
          v-model:value="listKeyword"
          class="lookup"
          placeholder="输入患者姓名查找处方，如：张"
          enter-button="查询"
          allow-clear
          :loading="listLoading"
          @search="searchList"
        />
        <a-select
          v-model:value="listStatus"
          class="status-select"
          :options="statusOptions"
          @change="searchList"
        />
        <a-button :disabled="listLoading" @click="resetSearch">重置</a-button>
      </div>

      <a-table
        :columns="listColumns"
        :data-source="list"
        :loading="listLoading"
        row-key="id"
        size="small"
        :pagination="false"
        :scroll="{ x: 900 }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'patient'">
            <a-typography-text strong>{{ record.patientName || `患者 ${record.patientId}` }}</a-typography-text>
            <div class="mono list-rx-no">{{ record.prescriptionNo }}</div>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="statusColor[record.status] || 'default'">
              {{ statusLabel[record.status] || record.status }}
            </a-tag>
            <div v-if="record.status === 'REJECTED'" class="list-reason" :title="record.rejectReason">
              {{ record.rejectReason || '未填写驳回原因' }}
            </div>
          </template>
          <template v-else-if="column.key === 'diagnosis'">
            {{ record.diagnosis || '未填写诊断' }}
          </template>
          <template v-else-if="column.key === 'items'">
            {{ (record.items || []).length }} 种药品
          </template>
          <template v-else-if="column.key === 'total'">¥{{ record.totalAmount }}</template>
          <template v-else-if="column.key === 'updatedAt'">
            <span class="mono">{{ String(record.updatedAt || '').replace('T', ' ').slice(0, 16) }}</span>
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-button
              type="link"
              size="small"
              :disabled="busy"
              @click="openPrescription(record.id)"
            >
              <template #icon>
                <EditOutlined v-if="canEdit(record.status)" />
                <EyeOutlined v-else />
              </template>
              {{ canEdit(record.status) ? '继续编辑' : '查看' }}
            </a-button>
          </template>
        </template>
        <template #emptyText>
          <a-empty :description="listKeyword || listStatus ? '没有符合条件的处方' : '还没有处方，先新建一张草稿'" />
        </template>
      </a-table>

      <div class="list-pager">
        <a-typography-text type="secondary">
          第 {{ listPage }} / {{ listTotalPages }} 页
        </a-typography-text>
        <a-space>
          <a-button size="small" :disabled="listPage <= 1 || listLoading" @click="goPage(-1)">上一页</a-button>
          <a-button size="small" :disabled="listPage >= listTotalPages || listLoading" @click="goPage(1)">下一页</a-button>
        </a-space>
      </div>
    </a-card>

    <div v-if="loading" class="loading-block">
      <a-typography-text type="secondary">正在加载处方…</a-typography-text>
      <a-skeleton active :paragraph="{ rows: 8 }" />
    </div>

    <template v-else-if="detailMode && detailReady">

      <a-alert
        v-if="form.status === 'REJECTED'"
        type="error"
        show-icon
        class="page-alert"
      >
        <template #message>处方已被药师驳回</template>
        <template #description>
          <p class="reject-reason">{{ form.rejectReason || '未填写驳回原因' }}</p>
          <span>可修改诊断与明细后保存草稿，再重新提交审核。</span>
        </template>
      </a-alert>

      <a-alert
        v-if="doseWarnings.length"
        type="warning"
        show-icon
        message="检测到疑似异常用药参数，请核对"
        :description="doseWarnings.join('；')"
        class="page-alert"
      />

      <!-- 基本信息与处方明细合并为同一张处方卡片 -->
      <a-card :bordered="false" class="rx-card">
        <template #title>
          <a-space :size="12" wrap>
            <span>{{ editable ? (form.id ? '处方信息' : '新建处方') : '处方详情' }}</span>
            <a-tag :color="statusColor[form.status] || 'default'">
              {{ statusLabel[form.status] || form.status }}
            </a-tag>
          </a-space>
        </template>
        <template #extra>
          <a-typography-text type="secondary" class="rx-total">
            总额 <strong>¥{{ form.totalAmount || '0.00' }}</strong>
          </a-typography-text>
        </template>

        <a-descriptions
          v-if="form.id"
          :column="{ xs: 1, sm: 2, lg: 4 }"
          size="small"
          bordered
          class="meta"
        >
          <a-descriptions-item label="处方号">
            <span class="mono">{{ form.prescriptionNo }}</span>
          </a-descriptions-item>
          <a-descriptions-item label="患者">
            {{ form.patientName || `ID ${form.patientId}` }}
          </a-descriptions-item>
          <a-descriptions-item label="所属订单">
            <span class="mono">#{{ form.orderId }}</span>
          </a-descriptions-item>
          <a-descriptions-item label="状态版本">
            <span class="mono">v{{ form.version }}</span>
          </a-descriptions-item>
        </a-descriptions>

        <template v-if="editable">
          <a-form layout="vertical" :model="form" @submit.prevent>
            <a-form-item v-if="!form.id" label="进行中订单">
              <a-select
                v-model:value="form.orderId"
                :options="orderOptions"
                placeholder="请选择问诊中的订单"
                show-search
                option-filter-prop="label"
                allow-clear
              />
            </a-form-item>

            <a-form-item label="诊断">
              <a-textarea
                v-model:value="form.diagnosis"
                :rows="3"
                :maxlength="500"
                show-count
                placeholder="草稿可暂留空，提交审核前必须填写"
              />
            </a-form-item>
          </a-form>
        </template>
        <div v-else class="rx-diagnosis">
          <span class="rx-label">诊断</span>
          <p>{{ form.diagnosis || '未填写诊断' }}</p>
        </div>

      <!-- 处方明细：1–5 条，行内可编辑；天数放在用法用量前，所有剂量字段联动 -->
        <div class="items-head">
          <a-space :size="12" wrap>
            <strong>处方明细</strong>
            <a-typography-text type="secondary" class="section-hint">
              {{ editable ? '1–5 条；数量按最小单位自动折算，金额按单价 × 数量计算' : `${form.items.length} 种药品` }}
            </a-typography-text>
          </a-space>
          <a-space v-if="editable">
            <a-typography-text type="secondary" class="estimate">
              预计总额 <strong>{{ estimatedTotal == null ? '—' : `¥${estimatedTotal}` }}</strong>
            </a-typography-text>
            <a-button :disabled="form.items.length >= 5" @click="addItem">
              <template #icon><PlusOutlined /></template>
              添加药品
            </a-button>
          </a-space>
        </div>

        <a-table
          v-if="editable"
          :columns="columns"
          :data-source="form.items"
          row-key="key"
          :pagination="false"
          :scroll="{ x: 1100 }"
          size="small"
          bordered
        >
          <template #bodyCell="{ column, record, index }">
            <template v-if="column.key === 'index'">{{ index + 1 }}</template>

            <template v-else-if="column.key === 'drugId'">
              <a-select
                v-model:value="record.drugId"
                class="w-full"
                :options="drugOptions(record)"
                :loading="searchingDrugs"
                @popup-scroll="scrollDrugs"
                show-search
                :filter-option="false"
                @search="searchDrugs"
                @dropdown-visible-change="open => open && drugKeyword && searchDrugs()"
                placeholder="按药名或编码搜索"
                :disabled="!editable"
                @change="recalcFromDose(record)"
              />
            </template>

            <template v-else-if="column.key === 'quantity'">
              <template v-if="calculated(record)">
                <span>{{ record.quantity }}</span>
                <a-typography-text v-if="record.quantity > 999" type="danger" role="alert">
                  超过 999，请调整剂量、次数或天数
                </a-typography-text>
              </template>
              <a-input-number
                v-else
                v-model:value="record.quantity"
                class="w-full"
                :min="1"
                :max="999"
                :disabled="!editable"
              />
            </template>

            <template v-else-if="column.key === 'singleDose'">
              <a-input-number
                v-model:value="record.singleDose"
                class="w-full"
                :min="0"
                :step="0.001"
                placeholder="如 0.5"
                :disabled="!editable"
                @change="recalcFromDose(record)"
              />
            </template>

            <template v-else-if="column.key === 'doseUnit'">
              <a-select
                v-model:value="record.doseUnit"
                class="w-full"
                :options="unitOptionsFor(record)"
                :disabled="!editable"
                @change="recalcFromDose(record)"
              />
            </template>

            <template v-else-if="column.key === 'frequencyPerDay'">
              <a-input-number
                v-model:value="record.frequencyPerDay"
                class="w-full"
                :min="1"
                :max="6"
                placeholder="如 3"
                :disabled="!editable"
                @change="recalcFromDose(record)"
              />
            </template>

            <template v-else-if="column.key === 'days'">
              <a-input-number
                v-model:value="record.days"
                class="w-full"
                :min="1"
                :max="30"
                :disabled="!editable"
                @change="recalcFromDose(record)"
              />
            </template>

            <template v-else-if="column.key === 'dosage'">
              <span v-if="structuredComplete(record)" class="dosage-preview">
                {{ dosageText(record) }}
              </span>
              <a-input
                v-else
                v-model:value="record.dosage"
                :maxlength="255"
                placeholder="如：口服，一次 1 粒，每日 3 次"
                :disabled="!editable"
              />
            </template>

            <template v-else-if="column.key === 'actions'">
              <a-space :size="0">
                <a-button
                  type="text"
                  size="small"
                  aria-label="上移"
                  :disabled="!editable || index === 0"
                  @click="move(index, -1)"
                >
                  <template #icon><ArrowUpOutlined /></template>
                </a-button>
                <a-button
                  type="text"
                  size="small"
                  aria-label="下移"
                  :disabled="!editable || index === form.items.length - 1"
                  @click="move(index, 1)"
                >
                  <template #icon><ArrowDownOutlined /></template>
                </a-button>
                <a-button
                  type="text"
                  size="small"
                  danger
                  aria-label="删除"
                  :disabled="!editable"
                  @click="form.items.splice(index, 1)"
                >
                  <template #icon><DeleteOutlined /></template>
                </a-button>
              </a-space>
            </template>
          </template>

          <template #emptyText>
            <a-empty description="还没有明细，先添加一条药品" />
          </template>
        </a-table>

        <a-table
          v-else
          :columns="readonlyColumns"
          :data-source="form.items"
          row-key="key"
          :pagination="false"
          :scroll="{ x: 1060 }"
          size="middle"
          bordered
        >
          <template #bodyCell="{ column, record, index }">
            <template v-if="column.key === 'index'">{{ index + 1 }}</template>
            <template v-else-if="column.key === 'drug'">
              <strong>{{ record.drugName }}</strong>
              <div class="read-spec">{{ record.specification }}</div>
            </template>
            <template v-else-if="column.key === 'price'">¥{{ record.unitPrice }}</template>
            <template v-else-if="column.key === 'subtotal'">¥{{ record.subtotal }}</template>
            <template v-else-if="column.key === 'quantity'">{{ record.quantity }} 最小单位</template>
            <template v-else-if="column.key === 'dose'">{{ readDose(record) }}</template>
            <template v-else-if="column.key === 'frequency'">
              {{ record.frequencyPerDay ? `每日 ${record.frequencyPerDay} 次` : '—' }}
            </template>
            <template v-else-if="column.key === 'days'">{{ record.days }} 天</template>
            <template v-else-if="column.key === 'dosage'">{{ record.dosage || '—' }}</template>
          </template>
        </a-table>

        <a-typography-paragraph v-if="editable" type="secondary" class="form-tip">
          有可换算的药品含量时自动计算最小单位数量；缺少含量或单位不兼容时，请手工核对数量。
        </a-typography-paragraph>

        <div v-if="editable || form.status === 'PENDING_REVIEW'" class="form-actions">
          <template v-if="editable">
            <a-button
              :disabled="busy"
              :loading="pending === 'save'"
              @click="saveDraft"
            >
              {{ form.id ? '保存草稿' : '创建草稿' }}
            </a-button>
            <a-button
              type="primary"
              :disabled="busy"
              :loading="pending === 'submit'"
              @click="submit"
            >
              保存并提交药师审核
            </a-button>
            <a-button
              v-if="form.id"
              danger
              :disabled="busy"
              @click="cancelReason = ''; showCancel = true"
            >
              {{ form.status === 'REJECTED' ? '废弃驳回处方' : '作废草稿' }}
            </a-button>
          </template>
          <a-button
            v-else
            :disabled="busy"
            :loading="pending === 'withdraw'"
            @click="resolvePrescription('withdraw')"
          >
            撤回审核
          </a-button>
        </div>
      </a-card>
      <a-modal
        v-model:open="showCancel"
        title="作废处方"
        ok-text="确认作废"
        cancel-text="取消"
        :ok-button-props="{ danger: true, disabled: cancelReason.trim().length < 2 }"
        :confirm-loading="pending === 'cancel'"
        @ok="resolvePrescription('cancel')"
      >
        <a-textarea v-model:value="cancelReason" :maxlength="255" aria-label="作废原因" placeholder="请输入 2–255 字作废原因" />
      </a-modal>
    </template>
  </div>
</template>

<style scoped>
.lookup {
  width: 100%;
  max-width: 360px;
}

.status-select {
  width: 150px;
}

.list-card {
  margin-bottom: 4px;
}

.list-toolbar {
  margin-bottom: 12px;
}

.list-rx-no {
  margin-top: 2px;
  color: rgba(0, 0, 0, 0.45);
  font-size: 12px;
}

.list-reason {
  margin-top: 2px;
  overflow: hidden;
  max-width: 160px;
  color: #cf1322;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.list-pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
}


.page-alert {
  margin-bottom: 0;
}

.reject-reason {
  font-size: 14px;
  margin: 0 0 4px;
  white-space: pre-wrap;
}

.rx-card {
  margin-bottom: 4px;
}

.rx-total strong {
  color: #cf1322;
}

.meta {
  margin-bottom: 20px;
}

.rx-diagnosis {
  margin-bottom: 20px;
}

.rx-label {
  display: block;
  margin-bottom: 4px;
  color: rgba(0, 0, 0, 0.65);
  font-size: 14px;
}

.rx-diagnosis p {
  margin: 0;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f7f8fc;
  color: rgba(0, 0, 0, 0.85);
  line-height: 1.7;
  white-space: pre-wrap;
}

.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 4px 0 12px;
  flex-wrap: wrap;
}

.read-spec {
  margin-top: 2px;
  color: rgba(0, 0, 0, 0.45);
  font-size: 12px;
}

.section-hint {
  font-size: 12px;
}

.estimate {
  font-size: 12px;
}

.estimate strong {
  color: #cf1322;
}

.dosage-preview {
  display: inline-block;
  color: rgba(0, 0, 0, 0.75);
}

.w-full {
  width: 100%;
}

.loading-block {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

.form-tip {
  margin: 12px 0 0;
  font-size: 14px;
}
</style>
