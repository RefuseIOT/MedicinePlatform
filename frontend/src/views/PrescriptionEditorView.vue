<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { drugApi, orderApi } from '@/services/api'

const orders = ref([]), drugs = ref([]), loading = ref(true), drugError = ref(''), validation = ref('')
const form = reactive({ orderId: '', status: 'DRAFT', version: '', diagnosis: '', rejectReason: '', items: [] })
const statusLabel = { DRAFT: '草稿', PENDING_REVIEW: '待药师审核', REJECTED: '已驳回', PENDING_DISPENSING: '待发药', DISPENSED: '已核销', CANCELLED: '已作废' }
const editable = computed(() => ['DRAFT', 'REJECTED'].includes(form.status))
function addItem() { if (form.items.length < 5) form.items.push({ drugId: '', quantity: 1, dosage: '', days: 1 }) }
function move(index, offset) { const next = index + offset; if (next < 0 || next >= form.items.length) return; [form.items[index], form.items[next]] = [form.items[next], form.items[index]] }
function validate() {
  if (!form.orderId) return '请选择 IN_CONSULTATION 订单'
  if (!form.diagnosis.trim() || form.diagnosis.length > 500) return '诊断需要 1–500 字'
  if (form.items.length < 1 || form.items.length > 5) return '处方明细需要 1–5 条'
  if (new Set(form.items.map((item) => item.drugId)).size !== form.items.length) return '同一药品不能重复添加'
  if (form.items.some((item) => !item.drugId || item.quantity < 1 || item.quantity > 999 || !item.dosage.trim() || item.dosage.length > 255 || item.days < 1 || item.days > 30)) return '请完整填写药品、数量 1–999、用法用量和用药天数 1–30'
  return ''
}
function unavailable(action) { validation.value = validate() || `${action}未发送：处方后端创建、编辑和提交接口尚未实现。页面不会伪造成功结果。` }
async function load() {
  loading.value = true
  try { const data = await orderApi.doctorList({ status: 'IN_CONSULTATION', page: 1, size: 100 }); orders.value = data?.items || [] } catch { orders.value = [] }
  try { const data = await drugApi.list({ status: 'ENABLED', page: 1, size: 100 }); drugs.value = data?.items || [] } catch (e) { drugError.value = `ENABLED 药品接口暂不可用：${e.message}` }
  finally { loading.value = false }
  if (!form.items.length) addItem()
}
onMounted(load)
</script>

<template>
  <div>
    <div class="page-heading"><p class="kicker green">医生处方</p><h1>处方草稿</h1><p>页面、校验和真实 API 接口层已准备；后端接口完成前不保存模拟数据。</p></div>
    <div class="notice error-notice"><b>处方接口待后端完成</b><span>当前分支没有处方 Controller。保存草稿和提交审核按钮只执行表单校验，不显示虚假成功。</span></div>
    <div v-if="loading" class="loading-state"><i></i><p>正在加载订单和药品…</p></div>
    <section v-else class="prescription-form">
      <div class="form-card"><h2>基本信息</h2><label>进行中订单<select v-model="form.orderId"><option value="">请选择订单</option><option v-for="order in orders" :key="String(order.id)" :value="String(order.id)">{{ order.orderNo }} · 患者 {{ order.patientId }}</option></select></label><label>处方状态<select v-model="form.status"><option v-for="(label, key) in statusLabel" :key="key" :value="key">{{ label }}（{{ key }}）</option></select></label><label>version（后端返回后原样回传）<input v-model="form.version" disabled placeholder="待处方接口返回" /></label><label>诊断<textarea v-model="form.diagnosis" :disabled="!editable" maxlength="500" rows="4"></textarea><small>{{ form.diagnosis.length }}/500</small></label><div v-if="form.status === 'REJECTED'" class="notice error-notice"><b>驳回原因</b><span>{{ form.rejectReason || '待真实处方详情接口返回 rejectReason' }}</span></div></div>
      <div class="form-card"><div class="section-heading"><div><h2>处方明细</h2><p class="subtle">1–5 条，仅可选择 ENABLED 药品</p></div><button class="secondary-button" :disabled="!editable || form.items.length >= 5" @click="addItem">＋ 添加药品</button></div><p v-if="drugError" class="form-error">{{ drugError }}</p><article v-for="(item, index) in form.items" :key="index" class="prescription-item"><b>{{ index + 1 }}</b><label>药品<select v-model="item.drugId" :disabled="!editable"><option value="">请选择</option><option v-for="drug in drugs" :key="String(drug.id)" :value="String(drug.id)">{{ drug.name }} · {{ drug.specification }} · ¥{{ drug.unitPrice }}</option></select></label><label>数量<input v-model.number="item.quantity" :disabled="!editable" type="number" min="1" max="999" /></label><label>用法用量<input v-model="item.dosage" :disabled="!editable" maxlength="255" /></label><label>天数<input v-model.number="item.days" :disabled="!editable" type="number" min="1" max="30" /></label><div><button :disabled="!editable || index === 0" @click="move(index,-1)">↑</button><button :disabled="!editable || index === form.items.length - 1" @click="move(index,1)">↓</button><button :disabled="!editable || form.items.length === 1" @click="form.items.splice(index,1)">删除</button></div></article></div>
      <p v-if="validation" class="form-error">{{ validation }}</p><div class="drawer-actions"><button class="secondary-button" :disabled="!editable" @click="unavailable('保存草稿')">保存草稿</button><button class="primary-button" :disabled="!editable" @click="unavailable('提交审核')">提交药师审核</button></div>
    </section>
  </div>
</template>
