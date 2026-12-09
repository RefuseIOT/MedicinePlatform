<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { adminApi } from '@/services/api'

const filters = reactive({ from: '', to: '', action: '', actorRole: '' })
const stats = ref(null)
const logs = ref([])
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const exporting = ref(false)
const error = ref('')
const selected = ref(null)
const SIZE = 20

const ORDER_LABEL = {
  PENDING_PAYMENT: '待支付', PENDING_ACCEPT: '待接诊', IN_CONSULTATION: '问诊中',
  COMPLETED: '已完成', CANCELLED: '已取消',
}
const RX_LABEL = {
  DRAFT: '草稿', PENDING_REVIEW: '待审核', REJECTED: '已驳回',
  PENDING_DISPENSING: '待核销', DISPENSED: '已核销', CANCELLED: '已作废',
}
const ORDER_COLOR = {
  PENDING_PAYMENT: '#f59e0b', PENDING_ACCEPT: '#f59e0b', IN_CONSULTATION: '#4652dc',
  COMPLETED: '#00a99f', CANCELLED: '#e5484d',
}
const RX_COLOR = {
  DRAFT: '#8c93ad', PENDING_REVIEW: '#f59e0b', REJECTED: '#e5484d',
  PENDING_DISPENSING: '#4652dc', DISPENSED: '#00a99f', CANCELLED: '#8c93ad',
}

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / SIZE)))
const orderBars = computed(() => toBars(stats.value?.orderStatusCounts, ORDER_LABEL, ORDER_COLOR))
const rxBars = computed(() => toBars(stats.value?.prescriptionStatusCounts, RX_LABEL, RX_COLOR))
const rejection = computed(() => Math.round(Number(stats.value?.rejectionRate ?? 0) * 100))
const dispense = computed(() => Math.round(Number(stats.value?.dispenseRate ?? 0) * 100))

function toBars(counts, labels, colors) {
  const entries = Object.entries(counts || {})
  const max = Math.max(1, ...entries.map(([, v]) => Number(v)))
  return entries.map(([key, value]) => ({
    key,
    label: labels[key] || key,
    value: Number(value),
    percent: Math.round((Number(value) / max) * 100),
    color: colors[key] || '#4652dc',
  }))
}

async function load(next = 1) {
  if (busy.value) return
  if (filters.from && filters.to && filters.from > filters.to) {
    error.value = '开始日期不能晚于结束日期'
    return
  }
  busy.value = true
  error.value = ''
  selected.value = null
  try {
    const [overview, data] = await Promise.all([
      adminApi.stats({ from: filters.from || undefined, to: filters.to || undefined }),
      adminApi.auditLogs({ ...filters, from: filters.from || undefined, to: filters.to || undefined, page: next, size: SIZE }),
    ])
    stats.value = overview
    logs.value = data.items || []
    total.value = data.total || 0
    page.value = data.page || next
  } catch (e) { error.value = e.message } finally { busy.value = false }
}

function csvCell(value) {
  const text = String(value ?? '')
  return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
}

/** 导出当前筛选条件下的全部日志（逐页拉取，最多 10 页 / 1000 条）。 */
async function exportCsv() {
  if (exporting.value) return
  exporting.value = true
  error.value = ''
  try {
    const rows = []
    for (let p = 1; p <= 10; p += 1) {
      const data = await adminApi.auditLogs({ ...filters, from: filters.from || undefined, to: filters.to || undefined, page: p, size: 100 })
      rows.push(...(data.items || []))
      if (rows.length >= (data.total || 0)) break
    }
    const header = ['ID', '时间', '动作', '目标类型', '目标ID', '操作人ID', '操作角色', '结果', '客户端IP', '详情']
    const lines = [header.join(',')]
    rows.forEach((row) => {
      lines.push([
        row.id, row.createdAt, row.action, row.targetType, row.targetId,
        row.operatorId, row.actorRole, row.result, row.clientIp,
        JSON.stringify(row.detail ?? {}),
      ].map(csvCell).join(','))
    })
    const blob = new Blob([`\ufeff${lines.join('\r\n')}`], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `操作日志-${new Date().toISOString().slice(0, 10)}.csv`
    link.click()
    URL.revokeObjectURL(url)
  } catch (e) { error.value = `导出失败：${e.message}` } finally { exporting.value = false }
}

function short(value) { return value ? String(value).replace('T', ' ').slice(0, 16) : '—' }
onMounted(() => load())
</script>

<template>
  <div>
    <div class="page-header">
      <div>
        <p class="eyebrow">OPERATIONS</p>
        <h1>统计与审计</h1>
        <p>指标来自后端聚合，日志覆盖所有写操作；筛选条件对导出同样生效。</p>
      </div>
      <div class="actions">
        <button class="btn btn-outline" :disabled="busy" @click="load(page)">刷新</button>
        <button class="btn btn-primary" :disabled="exporting || !logs.length" @click="exportCsv">
          {{ exporting ? '导出中…' : '导出 CSV' }}
        </button>
      </div>
    </div>

    <form class="toolbar" @submit.prevent="load(1)">
      <label class="field">开始日期<input v-model="filters.from" :disabled="busy" type="date" /></label>
      <label class="field">结束日期<input v-model="filters.to" :disabled="busy" type="date" /></label>
      <label class="field">动作<input v-model="filters.action" :disabled="busy" placeholder="如 ORDER_PAY" /></label>
      <label class="field">角色
        <select v-model="filters.actorRole" :disabled="busy">
          <option value="">全部</option><option>PATIENT</option><option>DOCTOR</option>
          <option>PHARMACIST</option><option>ADMIN</option>
        </select>
      </label>
      <span class="grow"></span>
      <button class="btn btn-primary" :disabled="busy">查询</button>
    </form>

    <p v-if="error" class="form-error" role="alert">{{ error }}</p>

    <template v-if="stats">
      <section class="grid grid-4" style="margin-bottom:1rem">
        <article class="card stat-card">
          <span class="label">订单总量</span>
          <b class="value">{{ stats.orderTotal }}</b>
          <span class="hint">含全部状态</span>
        </article>
        <article class="card stat-card">
          <span class="label">处方总量</span>
          <b class="value">{{ stats.prescriptionTotal }}</b>
          <span class="hint">含草稿与被驳回</span>
        </article>
        <article class="card stat-card gauge-card">
          <span class="label">驳回率</span>
          <div class="gauge">
            <svg viewBox="0 0 120 120" aria-hidden="true">
              <circle cx="60" cy="60" r="48" fill="none" stroke="#eef2f9" stroke-width="12" />
              <circle cx="60" cy="60" r="48" fill="none" stroke="#e5484d" stroke-width="12"
                      stroke-linecap="round" :stroke-dasharray="`${rejection * 3.016} 302`"
                      transform="rotate(-90 60 60)" />
            </svg>
            <b>{{ rejection }}<small>%</small></b>
          </div>
          <span class="hint">驳回次数 / 审方总次数</span>
        </article>
        <article class="card stat-card gauge-card">
          <span class="label">核销率</span>
          <div class="gauge">
            <svg viewBox="0 0 120 120" aria-hidden="true">
              <circle cx="60" cy="60" r="48" fill="none" stroke="#eef2f9" stroke-width="12" />
              <circle cx="60" cy="60" r="48" fill="none" stroke="#00a99f" stroke-width="12"
                      stroke-linecap="round" :stroke-dasharray="`${dispense * 3.016} 302`"
                      transform="rotate(-90 60 60)" />
            </svg>
            <b>{{ dispense }}<small>%</small></b>
          </div>
          <span class="hint">已核销 / 审核通过</span>
        </article>
      </section>

      <section class="grid grid-2" style="margin-bottom:1rem">
        <article class="card">
          <div class="card-head"><div><h2>订单状态分布</h2><p>按当前筛选区间统计</p></div></div>
          <div class="card-body bars">
            <div v-for="bar in orderBars" :key="bar.key" class="bar-row">
              <span class="bar-label">{{ bar.label }}</span>
              <div class="bar-track"><i :style="{ width: `${bar.percent}%`, background: bar.color }"></i></div>
              <b class="bar-value">{{ bar.value }}</b>
            </div>
            <p v-if="!orderBars.length" class="rv-empty">暂无数据</p>
          </div>
        </article>
        <article class="card">
          <div class="card-head"><div><h2>处方状态分布</h2><p>草稿、待审核、驳回、核销各占多少</p></div></div>
          <div class="card-body bars">
            <div v-for="bar in rxBars" :key="bar.key" class="bar-row">
              <span class="bar-label">{{ bar.label }}</span>
              <div class="bar-track"><i :style="{ width: `${bar.percent}%`, background: bar.color }"></i></div>
              <b class="bar-value">{{ bar.value }}</b>
            </div>
            <p v-if="!rxBars.length" class="rv-empty">暂无数据</p>
          </div>
        </article>
      </section>

      <section class="card">
        <div class="card-head">
          <div><h2>审计日志</h2><p>共 {{ total }} 条，点击一行看 detail</p></div>
          <span class="badge badge-info">{{ page }} / {{ totalPages }}</span>
        </div>
        <table class="data-table">
          <thead>
            <tr><th>时间</th><th>动作</th><th>角色</th><th>目标</th><th>结果</th><th class="right">操作人</th></tr>
          </thead>
          <tbody>
            <tr v-if="busy"><td colspan="6" class="mono">正在加载…</td></tr>
            <tr v-else-if="!logs.length"><td colspan="6" class="mono">没有符合条件的日志</td></tr>
            <tr v-for="entry in logs" :key="String(entry.id)" @click="selected = entry">
              <td class="mono">{{ short(entry.createdAt) }}</td>
              <td><b>{{ entry.action }}</b></td>
              <td>{{ entry.actorRole }}</td>
              <td class="mono">{{ entry.targetType }}#{{ entry.targetId }}</td>
              <td>
                <span class="badge badge-plain" :class="entry.result === 'SUCCESS' ? 'badge-ok' : 'badge-danger'">{{ entry.result }}</span>
              </td>
              <td class="right mono">{{ entry.operatorId }}</td>
            </tr>
          </tbody>
        </table>
        <div class="card-foot rv-pager">
          <button class="btn btn-outline btn-sm" :disabled="busy || page <= 1" @click="load(page - 1)">上一页</button>
          <span>{{ page }} / {{ totalPages }}</span>
          <button class="btn btn-outline btn-sm" :disabled="busy || page >= totalPages" @click="load(page + 1)">下一页</button>
        </div>
      </section>
    </template>

    <div v-if="selected" class="modal-mask" @click.self="selected = null">
      <div class="modal-card" style="width:min(720px,94vw)">
        <header class="slip-head">
          <div><h2>{{ selected.action }}</h2><p>{{ short(selected.createdAt) }} · {{ selected.actorRole }} · 操作人 {{ selected.operatorId }}</p></div>
          <button class="drawer-close" style="position:static" @click="selected = null">×</button>
        </header>
        <dl class="kv" style="margin-top:1rem">
          <dt>目标</dt><dd class="mono">{{ selected.targetType }}#{{ selected.targetId }}</dd>
          <dt>结果</dt><dd>{{ selected.result }}</dd>
          <dt>客户端 IP</dt><dd class="mono">{{ selected.clientIp || '未记录' }}</dd>
        </dl>
        <h3 class="wb-sub">detail</h3>
        <pre class="log-json">{{ JSON.stringify(selected.detail ?? {}, null, 2) }}</pre>
      </div>
    </div>
  </div>
</template>
