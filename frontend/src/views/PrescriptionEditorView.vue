<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { drugApi, orderApi, prescriptionApi } from '@/services/api'

const route = useRoute()
const orders = ref([]), drugs = ref([]), loading = ref(true), busy = ref(false)
const error = ref(''), notice = ref(''), lookupId = ref('')
const form = reactive({ id: '', prescriptionNo: '', orderId: '', patientId: '', status: 'DRAFT', version: '', diagnosis: '', rejectReason: '', totalAmount: '', items: [] })
const statusLabel = { DRAFT: '草稿', PENDING_REVIEW: '待药师审核', REJECTED: '已驳回', PENDING_DISPENSING: '待发药', DISPENSED: '已核销', CANCELLED: '已作废' }
const editable = computed(() => !form.id || ['DRAFT', 'REJECTED'].includes(form.status))

function addItem() { if (form.items.length < 5) form.items.push({ drugId: '', quantity: 1, dosage: '', days: 1, singleDose: '', doseUnit: 'g', frequencyPerDay: '' }) }
/** 结构化剂量填全时，自动算数量并拼出「用法用量」文本，两者不脱节。 */
function syncItem(item) {
  const dose = Number(item.singleDose)
  const freq = Number(item.frequencyPerDay)
  const days = Number(item.days)
  if (dose > 0 && freq > 0 && days > 0) {
    item.quantity = Math.ceil(dose * freq * days)
    item.dosage = `每次 ${dose}${item.doseUnit || ''}，每日 ${freq} 次，共 ${days} 天`
  }
}
function move(index, offset) { const next = index + offset; if (next < 0 || next >= form.items.length) return; [form.items[index], form.items[next]] = [form.items[next], form.items[index]] }
function payload() { return { diagnosis: form.diagnosis.trim(), items: form.items.map((item) => ({ drugId: String(item.drugId), quantity: Number(item.quantity), dosage: item.dosage.trim(), days: Number(item.days), singleDose: item.singleDose === '' || item.singleDose === null ? null : Number(item.singleDose), doseUnit: item.doseUnit || null, frequencyPerDay: item.frequencyPerDay === '' || item.frequencyPerDay === null ? null : Number(item.frequencyPerDay) })) } }
function validate({ forSubmit = false } = {}) {
  if (!form.id && !form.orderId) return '请选择 IN_CONSULTATION 订单'
  if (form.diagnosis.length > 500) return '诊断最多 500 字'
  if (forSubmit && !form.diagnosis.trim()) return '提交审核前必须填写诊断'
  if (form.items.length < 1 || form.items.length > 5) return '处方明细需要 1–5 条'
  if (new Set(form.items.map((item) => String(item.drugId))).size !== form.items.length) return '同一药品不能重复添加'
  if (form.items.some((item) => !item.drugId || item.quantity < 1 || item.quantity > 999 || !item.dosage.trim() || item.dosage.length > 255 || item.days < 1 || item.days > 30)) return '请完整填写药品、数量 1–999、用法用量和用药天数 1–30'
  return ''
}
function hydrate(data) {
  Object.assign(form, { id: String(data.id), prescriptionNo: data.prescriptionNo, orderId: String(data.orderId), patientId: String(data.patientId), status: data.status, version: data.version, diagnosis: data.diagnosis || '', rejectReason: data.rejectReason || '', totalAmount: String(data.totalAmount || '0.00'), items: (data.items || []).map((item) => ({ drugId: String(item.drugId), quantity: item.quantity, dosage: item.dosage, days: item.days, singleDose: item.singleDose ?? '', doseUnit: item.doseUnit ?? 'g', frequencyPerDay: item.frequencyPerDay ?? '' })) })
  lookupId.value = String(data.id)
}
function newDraft() {
  Object.assign(form, { id: '', prescriptionNo: '', orderId: '', patientId: '', status: 'DRAFT', version: '', diagnosis: '', rejectReason: '', totalAmount: '', items: [] })
  error.value = ''; notice.value = ''; lookupId.value = ''; addItem()
}
async function loadExisting() {
  if (!/^\d+$/.test(lookupId.value.trim())) return (error.value = '请输入数字处方 ID')
  busy.value = true; error.value = ''; notice.value = ''
  try { hydrate(await prescriptionApi.detail(lookupId.value.trim())); notice.value = '处方详情已加载' }
  catch (e) { error.value = e.status === 404 ? '处方不存在或不属于当前医生' : e.message }
  finally { busy.value = false }
}
async function saveDraft() {
  error.value = validate(); notice.value = ''
  if (error.value) return
  busy.value = true
  try {
    const isUpdate = Boolean(form.id)
    const data = isUpdate
      ? await prescriptionApi.updateDraft(form.id, { ...payload(), version: form.version })
      : await prescriptionApi.createDraft(form.orderId, payload())
    hydrate(data); notice.value = isUpdate ? '处方草稿已保存' : '处方草稿已创建'
  } catch (e) { error.value = e.status === 409 ? `处方状态或版本已变化：${e.message}` : e.message }
  finally { busy.value = false }
}
async function submit() {
  error.value = validate({ forSubmit: true }); notice.value = ''
  if (error.value) return
  if (!form.id) { error.value = '请先保存草稿，再提交审核'; return }
  busy.value = true
  try { hydrate(await prescriptionApi.submit(form.id, form.version)); notice.value = '处方已提交药师审核' }
  catch (e) { error.value = e.status === 409 ? `处方状态或版本已变化：${e.message}` : e.message }
  finally { busy.value = false }
}
async function load() {
  loading.value = true; error.value = ''
  try { const data = await orderApi.doctorList({ status: 'IN_CONSULTATION', page: 1, size: 100 }); orders.value = data?.items || [] } catch (e) { error.value = `订单加载失败：${e.message}` }
  try { const data = await drugApi.list({ status: 'ENABLED', page: 1, size: 100 }); drugs.value = data?.items || [] } catch (e) { error.value = `药品加载失败：${e.message}` }
  finally { loading.value = false }
  if (!form.items.length) addItem()
}
onMounted(async () => {
  await load()
  // 从接诊工作台带过来的订单：自动选中，不用再在下拉里找一遍
  const fromWorkbench = route.query.orderId
  if (fromWorkbench && !form.id) form.orderId = String(fromWorkbench)
})
</script>

<template>
  <div>
    <div class="page-heading split"><div><p class="kicker green">真实处方接口</p><h1>处方草稿</h1><p>创建、编辑、查询和提交均使用最新 S2 后端接口，version 原样回传用于乐观锁。</p></div><button class="secondary-button" @click="newDraft">新建草稿</button></div>
    <div class="prescription-lookup"><input v-model="lookupId" inputmode="numeric" placeholder="输入处方 ID 加载已有草稿或查看状态" @keyup.enter="loadExisting" /><button class="secondary-button" :disabled="busy" @click="loadExisting">加载处方</button></div>
    <div v-if="loading" class="loading-state"><i></i><p>正在加载订单和药品…</p></div>
    <section v-else class="prescription-form">
      <div class="form-card"><h2>基本信息</h2><label>进行中订单<select v-model="form.orderId" :disabled="Boolean(form.id)"><option value="">请选择订单</option><option v-for="order in orders" :key="String(order.id)" :value="String(order.id)">{{ order.orderNo }} · 患者 {{ order.patientId }}</option></select></label><div v-if="form.id" class="prescription-meta"><span>处方号 <b>{{ form.prescriptionNo }}</b></span><span>状态 <i class="status-pill" :class="form.status === 'DRAFT' ? 'info' : 'warning'">{{ statusLabel[form.status] || form.status }}</i></span><span>ID {{ form.id }} · version {{ form.version }} · 总额 ¥{{ form.totalAmount }}</span></div><label>诊断<textarea v-model="form.diagnosis" :disabled="!editable" maxlength="500" rows="4" placeholder="草稿可暂留空，提交审核前必须填写"></textarea><small>{{ form.diagnosis.length }}/500</small></label><div v-if="form.status === 'REJECTED'" class="notice error-notice"><b>驳回原因</b><span>{{ form.rejectReason || '后端未返回驳回原因' }}</span></div></div>
      <div class="form-card"><div class="section-heading"><div><h2>处方明细</h2><p class="subtle">1–5 条；名称、规格和价格快照由后端生成</p></div><button class="secondary-button" :disabled="!editable || form.items.length >= 5" @click="addItem">＋ 添加药品</button></div><article v-for="(item, index) in form.items" :key="index" class="prescription-item"><b>{{ index + 1 }}</b><label>药品<select v-model="item.drugId" :disabled="!editable"><option value="">请选择</option><option v-for="drug in drugs" :key="String(drug.id)" :value="String(drug.id)">{{ drug.name }} · {{ drug.specification }} · ¥{{ drug.unitPrice }}</option></select></label><label>数量<input v-model.number="item.quantity" :disabled="!editable" type="number" min="1" max="999" /></label><label>单次剂量<input v-model.number="item.singleDose" :disabled="!editable" type="number" step="0.001" min="0" placeholder="如 0.5" @input="syncItem(item)" /></label><label>单位<input v-model="item.doseUnit" :disabled="!editable" maxlength="10" placeholder="g/mg" @input="syncItem(item)" /></label><label>每日次数<input v-model.number="item.frequencyPerDay" :disabled="!editable" type="number" min="1" max="6" placeholder="如 3" @input="syncItem(item)" /></label><label>用法用量<input v-model="item.dosage" :disabled="!editable" maxlength="255" /></label><label>天数<input v-model.number="item.days" :disabled="!editable" type="number" min="1" max="30" /></label><div><button :disabled="!editable || index === 0" @click="move(index,-1)">↑</button><button :disabled="!editable || index === form.items.length - 1" @click="move(index,1)">↓</button><button :disabled="!editable || form.items.length === 1" @click="form.items.splice(index,1)">删除</button></div></article></div>
      <div v-if="notice" class="toast-success">✓ {{ notice }}</div><p v-if="error" class="form-error">{{ error }}</p><div class="drawer-actions"><button class="secondary-button" :disabled="!editable || busy" @click="saveDraft">{{ busy ? '处理中…' : form.id ? '保存草稿' : '创建草稿' }}</button><button class="primary-button" :disabled="!editable || busy" @click="submit">提交药师审核</button></div>
      <small class="drawer-tip">当前后端只提供按 ID 查询，尚无医生处方列表接口；已驳回处方可保存修改并重新提交审核。</small>
    </section>
  </div>
</template>
