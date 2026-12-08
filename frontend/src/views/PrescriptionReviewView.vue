<script setup>
import { onMounted, ref } from 'vue'
import { prescriptionApi } from '@/services/api'

const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const busy = ref(false)
const selected = ref(null)
const timeline = ref([])
const reason = ref('')
const error = ref('')
const detailError = ref('')
const notice = ref('')
let selectionVersion = 0

async function load(nextPage = page.value) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    const data = await prescriptionApi.pharmacyQueue({ status: 'PENDING_REVIEW', page: nextPage, size: 20 })
    items.value = data.items
    total.value = data.total
    page.value = data.page
  } catch (e) { error.value = e.message }
  finally { loading.value = false }
}
async function open(item) {
  const version = ++selectionVersion
  selected.value = null
  timeline.value = []
  reason.value = ''
  detailError.value = ''
  notice.value = ''
  busy.value = true
  try {
    const detail = await prescriptionApi.detail(item.id)
    if (version !== selectionVersion) return
    selected.value = detail
    timeline.value = await prescriptionApi.timeline(item.id)
  } catch (e) { detailError.value = e.message }
  finally { if (version === selectionVersion) busy.value = false }
}
async function review(approve) {
  if (busy.value || selected.value?.status !== 'PENDING_REVIEW') return
  if (!approve && reason.value.trim().length < 10) {
    detailError.value = '驳回理由至少需要 10 个字'
    return
  }
  if (!window.confirm(approve ? '确认审核通过该处方？' : '确认驳回该处方？')) return
  busy.value = true
  detailError.value = ''
  notice.value = ''
  try {
    const current = selected.value
    selected.value = approve
      ? await prescriptionApi.approve(current.id, current.version)
      : await prescriptionApi.reject(current.id, current.version, reason.value.trim())
    notice.value = approve ? '审核通过' : '已驳回，医生可修改后重新提交'
    await load()
  } catch (e) {
    detailError.value = e.status === 409 ? '处方状态或版本已变化，请重新加载详情后操作' : e.message
  } finally { busy.value = false }
}
onMounted(() => load())
</script>

<template>
  <div>
    <div class="page-heading"><h1>审方队列</h1><p>按提交时间查看待审核处方</p></div>
    <button class="secondary-button" :disabled="loading || busy" @click="load()">刷新队列</button>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <p v-if="loading">正在加载处方…</p>
    <section v-else class="order-list">
      <p v-if="!items.length" class="empty-state">暂无待审核处方</p>
      <article v-for="item in items" :key="String(item.id)">
        <div><h3>{{ item.prescriptionNo }}</h3><p>{{ item.diagnosis }}</p><small>患者 {{ item.patientId }} · 医生 {{ item.doctorId }} · {{ item.submittedAt }}</small></div>
        <button class="primary-button" :disabled="busy" @click="open(item)">查看处方</button>
      </article>
    </section>
    <div class="drawer-actions">
      <button :disabled="page <= 1 || loading || busy" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} 页</span>
      <button :disabled="page * 20 >= total || loading || busy" @click="load(page + 1)">下一页</button>
    </div>
    <p v-if="detailError" class="form-error" role="alert">{{ detailError }}</p>
    <section v-if="selected" class="form-card">
      <h2>{{ selected.prescriptionNo }}</h2>
      <p>{{ selected.status }} · version {{ selected.version }} · 订单 {{ selected.orderId }}</p>
      <p>诊断 {{ selected.diagnosis }}</p>
      <article v-for="(item, index) in selected.items" :key="index">
        <h3>{{ item.drugNameSnapshot }} · {{ item.specificationSnapshot }}</h3>
        <p>数量 {{ item.quantity }} · {{ item.dosage }} · {{ item.days }} 天</p>
        <p>单价 ¥{{ item.unitPriceSnapshot }} · 小计 ¥{{ item.subtotal }}</p>
      </article>
      <p>总额 ¥{{ selected.totalAmount }}</p>
      <p v-if="selected.rejectReason">驳回原因 {{ selected.rejectReason }}</p>
      <label v-if="selected.status === 'PENDING_REVIEW'">驳回理由<textarea v-model="reason" :disabled="busy" rows="3"></textarea></label>
      <div class="drawer-actions" v-if="selected.status === 'PENDING_REVIEW'">
        <button class="primary-button" :disabled="busy" @click="review(true)">审核通过</button>
        <button class="secondary-button" :disabled="busy" @click="review(false)">驳回</button>
      </div>
      <button class="secondary-button" :disabled="busy" @click="open(selected)">重新加载详情和历史</button>
      <p v-if="notice" class="toast-success" role="status">{{ notice }}</p>
      <h3>流转历史</h3>
      <p v-for="(entry, index) in timeline" :key="index">{{ entry.createdAt }} · {{ entry.action }} · {{ entry.fromStatus }} → {{ entry.toStatus }} · {{ entry.reason }}</p>
    </section>
  </div>
</template>
