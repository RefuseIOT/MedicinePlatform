<script setup>
import { onMounted, ref } from 'vue'
import { prescriptionApi } from '@/services/api'

const items = ref([])
const selected = ref(null)
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const confirmed = ref(false)

async function load(next = page.value) {
  busy.value = true
  error.value = ''
  try {
    const data = await prescriptionApi.pharmacyQueue({ status: 'PENDING_DISPENSING', page: next, size: 20 })
    items.value = data.items
    page.value = data.page
    total.value = data.total
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
async function open(item) {
  busy.value = true
  error.value = ''
  notice.value = ''
  confirmed.value = false
  selected.value = null
  try { selected.value = await prescriptionApi.detail(item.id) }
  catch (e) { error.value = e.message }
  finally { busy.value = false }
}
async function dispense() {
  if (busy.value || !confirmed.value || selected.value?.status !== 'PENDING_DISPENSING') return
  if (!window.confirm('确认已核对患者身份及药品并完成发药？')) return
  busy.value = true
  error.value = ''
  try {
    selected.value = await prescriptionApi.dispense(selected.value.id, selected.value.version)
    notice.value = '核销成功'
    confirmed.value = false
    await load()
  } catch (e) {
    error.value = e.status === 409 ? `核销失败，请重新加载处方：${e.message}` : e.message
  } finally { busy.value = false }
}
onMounted(() => load())
</script>

<template>
  <div>
    <div class="page-heading"><h1>处方核销</h1><p>核对患者和药品后确认发药，有效期由服务器校验。</p></div>
    <button class="secondary-button" :disabled="busy" @click="load()">刷新队列</button>
    <p v-if="busy" role="status">正在加载…</p>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <section class="order-list">
      <p v-if="!busy && !items.length" class="empty-state">暂无待核销处方</p>
      <article v-for="item in items" :key="String(item.id)">
        <div><h3>{{ item.prescriptionNo }}</h3><p>患者 {{ item.patientId }} · 有效期至 {{ item.validUntil }}</p></div>
        <button class="primary-button" :disabled="busy" @click="open(item)">查看并核销</button>
      </article>
    </section>
    <div class="drawer-actions">
      <button :disabled="busy || page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} 页</span>
      <button :disabled="busy || page * 20 >= total" @click="load(page + 1)">下一页</button>
    </div>
    <section v-if="selected" class="form-card">
      <h2>{{ selected.prescriptionNo }}</h2>
      <p>{{ selected.status }} · 患者 {{ selected.patientId }} · 医生 {{ selected.doctorId }}</p>
      <p>诊断 {{ selected.diagnosis }}</p>
      <p>有效期至 {{ selected.validUntil }} · 核销时间 {{ selected.dispensedAt || '尚未核销' }}</p>
      <article v-for="(item, index) in selected.items" :key="index">
        <h3>{{ item.drugNameSnapshot }} · {{ item.specificationSnapshot }}</h3>
        <p>数量 {{ item.quantity }} · {{ item.dosage }} · {{ item.days }} 天 · 小计 ¥{{ item.subtotal }}</p>
      </article>
      <p>总额 ¥{{ selected.totalAmount }}</p>
      <label v-if="selected.status === 'PENDING_DISPENSING'"><input v-model="confirmed" :disabled="busy" type="checkbox" />已核对患者身份、处方及实发药品</label>
      <div class="drawer-actions">
        <button class="secondary-button" :disabled="busy" @click="open(selected)">重新加载详情</button>
        <button v-if="selected.status === 'PENDING_DISPENSING'" class="primary-button" :disabled="busy || !confirmed" @click="dispense">确认核销</button>
      </div>
      <p v-if="notice" class="toast-success" role="status">{{ notice }}</p>
    </section>
  </div>
</template>
