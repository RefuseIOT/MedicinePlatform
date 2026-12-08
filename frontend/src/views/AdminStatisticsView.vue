<script setup>
import { onMounted, reactive, ref } from 'vue'
import { adminApi } from '@/services/api'

const filters = reactive({ from: '', to: '', action: '', actorRole: '' })
const stats = ref(null)
const logs = ref([])
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const error = ref('')
const selected = ref(null)
async function load(next = 1) {
  if (busy.value) return
  if (filters.from && filters.to && filters.from > filters.to) {
    error.value = '开始日期不能晚于结束日期'
    return
  }
  busy.value = true
  error.value = ''
  selected.value = null
  stats.value = null
  logs.value = []
  try {
    const [overview, data] = await Promise.all([
      adminApi.stats({ from: filters.from, to: filters.to }),
      adminApi.auditLogs({ ...filters, page: next, size: 20 }),
    ])
    stats.value = overview
    logs.value = data.items
    total.value = data.total
    page.value = data.page
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
onMounted(() => load())
</script>

<template>
  <div>
    <div class="page-heading"><h1>统计与审计日志</h1><p>默认统计最近 30 天及今天的数据。</p></div>
    <form class="business-toolbar standalone" @submit.prevent="load()">
      <label>开始日期<input v-model="filters.from" :disabled="busy" type="date" /></label>
      <label>结束日期<input v-model="filters.to" :disabled="busy" type="date" /></label>
      <label>日志动作<input v-model="filters.action" :disabled="busy" placeholder="动作代码" /></label>
      <label>操作角色<select v-model="filters.actorRole" :disabled="busy"><option value="">全部</option><option>PATIENT</option><option>DOCTOR</option><option>PHARMACIST</option><option>ADMIN</option></select></label>
      <button class="primary-button" :disabled="busy">查询</button>
    </form>
    <p v-if="busy" role="status">正在加载统计与日志…</p>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <template v-if="stats">
      <section class="metric-strip">
        <article><b>{{ stats.orderTotal }}</b><span>订单总量</span></article>
        <article><b>{{ stats.prescriptionTotal }}</b><span>处方总量</span></article>
        <article><b>{{ (Number(stats.rejectionRate) * 100).toFixed(2) }}%</b><span>驳回率</span></article>
        <article><b>{{ (Number(stats.dispenseRate) * 100).toFixed(2) }}%</b><span>核销率</span></article>
      </section>
      <section class="form-card"><h2>状态分布</h2><h3>订单</h3><p v-for="(count, status) in stats.orderStatusCounts" :key="status">{{ status }} · {{ count }}</p><h3>处方</h3><p v-for="(count, status) in stats.prescriptionStatusCounts" :key="status">{{ status }} · {{ count }}</p></section>
      <section class="order-list">
        <h2>审计日志</h2>
        <p v-if="!logs.length" class="empty-state">没有符合条件的日志</p>
        <article v-for="entry in logs" :key="String(entry.id)">
          <div><h3>{{ entry.action }} · {{ entry.result }}</h3><p>{{ entry.createdAt }} · {{ entry.actorRole }} · 操作人 {{ entry.operatorId }}</p><small>{{ entry.targetType }} · {{ entry.targetId }}</small></div>
          <button class="secondary-button" @click="selected = entry">详情</button>
        </article>
      </section>
      <div class="drawer-actions"><button :disabled="busy || page <= 1" @click="load(page - 1)">上一页</button><span>第 {{ page }} 页</span><button :disabled="busy || page * 20 >= total" @click="load(page + 1)">下一页</button></div>
      <section v-if="selected" class="form-card"><h2>日志 {{ selected.id }}</h2><p>客户端 IP {{ selected.clientIp || '未记录' }}</p><pre>{{ JSON.stringify(selected.detail, null, 2) }}</pre><button class="secondary-button" @click="selected = null">关闭详情</button></section>
    </template>
  </div>
</template>
