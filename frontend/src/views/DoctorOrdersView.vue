<script setup>
import { computed, onMounted, ref } from 'vue'
import { orderApi } from '@/services/api'

const orders = ref([])
const loading = ref(true)
const error = ref('')
const status = ref('')
const selected = ref(null)
const busy = ref(false)
const actionError = ref('')
const notice = ref('')
const statusLabel = { PENDING_PAYMENT: '待支付', PENDING_ACCEPT: '待接诊', IN_CONSULTATION: '问诊中', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDING: '退款中', REFUNDED: '已退款' }
const filtered = computed(() => orders.value)
const pendingCount = computed(() => orders.value.filter((item) => item.status === 'PENDING_ACCEPT').length)
const consultingCount = computed(() => orders.value.filter((item) => item.status === 'IN_CONSULTATION').length)

async function load() {
  loading.value = true; error.value = ''
  try { const data = await orderApi.doctorList({ status: status.value, page: 1, size: 20 }); orders.value = data?.items || [] }
  catch (e) { error.value = e.message }
  finally { loading.value = false }
}
async function endConsultation(noPrescription) {
  if (busy.value || selected.value?.status !== 'IN_CONSULTATION') return
  const label = noPrescription ? '无处方结束' : '有处方结束'
  if (!window.confirm(`确认${label}本次问诊？`)) return
  await run('end', noPrescription)
}

async function run(action, noPrescription) {
  if (!selected.value || busy.value) return
  actionError.value = ''; notice.value = ''; busy.value = true
  try {
    let result
    if (action === 'accept') result = await orderApi.accept(selected.value.id, { version: selected.value.version })
    if (action === 'refuse') {
      const reason = window.prompt('请输入拒诊理由（5–255 字）')
      if (reason === null) return
      if (reason.trim().length < 5) throw new Error('拒诊理由至少需要 5 个字')
      result = await orderApi.refuse(selected.value.id, { version: selected.value.version, reason: reason.trim() })
    }
    if (action === 'end') result = await orderApi.end(selected.value.id, { version: selected.value.version, noPrescription })
    if (result) { selected.value = result; notice.value = '操作成功，订单状态已由后端更新。'; await load() }
  } catch (e) { actionError.value = e.message }
  finally { busy.value = false }
}
onMounted(load)
</script>

<template>
  <div>
    <div class="page-heading"><p class="kicker green">真实接口联调</p><h1>接诊队列</h1><p>数据来自 GET /api/v1/consultation-orders，后端按当前医生自动过滤。</p></div>
    <div class="live-banner"><b>已连接真实接口</b><span>接诊、拒诊和结束问诊都会写入数据库，并携带 version 防止重复操作。</span></div>
    <section class="metric-strip"><article><b>{{ pendingCount }}</b><span>待接诊</span></article><article><b>{{ consultingCount }}</b><span>问诊中</span></article><article><b>{{ orders.length }}</b><span>当前结果</span></article></section>
    <div class="business-toolbar standalone"><select v-model="status" @change="load"><option value="">全部状态</option><option value="PENDING_ACCEPT">待接诊</option><option value="IN_CONSULTATION">问诊中</option><option value="COMPLETED">已完成</option></select><button class="secondary-button" @click="load">刷新</button></div>
    <div v-if="error" class="notice error-notice"><b>订单接口暂不可用</b><span>{{ error }}</span><button @click="load">重试</button></div>
    <div v-else-if="loading" class="loading-state"><i></i><p>正在读取接诊队列…</p></div>
    <div v-else-if="!filtered.length" class="empty-state"><span>✓</span><h2>当前队列为空</h2><p>没有符合当前筛选条件的订单。</p></div>
    <section v-else class="order-list"><article v-for="order in filtered" :key="String(order.id)" class="clickable" @click="selected = order"><div><span class="status-chip">{{ statusLabel[order.status] || order.status }}</span><h3>订单 {{ order.orderNo }}</h3><p>{{ order.illnessDescription || '暂无病情描述' }}</p><small>患者 ID {{ order.patientId }} · 医生 ID {{ order.doctorId }} · 版本 {{ order.version }}</small></div><div class="order-meta"><small>{{ order.createdAt || '时间待返回' }}</small><b>¥{{ order.consultationFee }}</b></div></article></section>
    <div v-if="selected" class="drawer-mask" @click.self="!busy && (selected = null)"><aside class="detail-drawer"><button class="drawer-close" :disabled="busy" @click="selected = null">×</button><p class="kicker green">订单详情</p><h2>{{ selected.orderNo }}</h2><p class="drawer-id">订单 ID {{ selected.id }}</p><div class="drawer-status"><span>当前状态</span><i class="status-pill warning">{{ statusLabel[selected.status] || selected.status }}</i></div><section><h3>病情描述</h3><p>{{ selected.illnessDescription || '暂无病情描述' }}</p></section><section><h3>订单信息</h3><p>患者 ID：{{ selected.patientId }}<br>问诊费：¥{{ selected.consultationFee }}<br>当前版本：{{ selected.version }}</p></section><p v-if="selected.status === 'IN_CONSULTATION'" class="drawer-tip">有处方结束要求该订单已有待核销或已核销的处方。</p><div v-if="notice" class="toast-success">✓ {{ notice }}</div><p v-if="actionError" class="form-error">{{ actionError }}</p><div class="drawer-actions"><button v-if="selected.status === 'PENDING_ACCEPT'" class="primary-button" :disabled="busy" @click="run('accept')">确认接诊</button><button v-if="selected.status === 'PENDING_ACCEPT'" class="secondary-button" :disabled="busy" @click="run('refuse')">拒绝接诊</button><template v-if="selected.status === 'IN_CONSULTATION'">
      <button class="secondary-button" :disabled="busy" @click="endConsultation(true)">无处方结束问诊</button>
      <button class="primary-button" :disabled="busy" @click="endConsultation(false)">有处方结束问诊</button>
    </template></div></aside></div>
  </div>
</template>
