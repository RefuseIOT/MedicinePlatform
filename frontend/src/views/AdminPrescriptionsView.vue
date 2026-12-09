<script setup>
import { computed, onMounted, ref } from 'vue'
import { prescriptionApi } from '@/services/api'

const TABS = [
  { value: 'PENDING_REVIEW', label: '待审核' },
  { value: 'PENDING_DISPENSING', label: '待核销' },
  { value: 'REJECTED', label: '已驳回' },
  { value: 'DISPENSED', label: '已核销' },
  { value: 'CANCELLED', label: '已作废' },
  { value: 'DRAFT', label: '草稿' },
]
const STATUS_LABEL = Object.fromEntries(TABS.map((t) => [t.value, t.label]))
const STATUS_TONE = {
  PENDING_REVIEW: 'badge-warn', PENDING_DISPENSING: 'badge-info', REJECTED: 'badge-danger',
  DISPENSED: 'badge-ok', CANCELLED: 'badge-danger', DRAFT: 'badge',
}

const status = ref('PENDING_REVIEW')
const items = ref([])
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const error = ref('')
const selected = ref(null)
const timeline = ref([])
const detailBusy = ref(false)

const SIZE = 20
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / SIZE)))

async function load(next = 1) {
  busy.value = true
  error.value = ''
  try {
    const data = await prescriptionApi.pharmacyQueue({ status: status.value, page: next, size: SIZE })
    items.value = data.items || []
    total.value = data.total || 0
    page.value = data.page || next
    selected.value = null
  } catch (e) { error.value = e.message } finally { busy.value = false }
}

async function open(row) {
  detailBusy.value = true
  error.value = ''
  document.getElementById('rx-drawer')?.scrollIntoView({ behavior: 'smooth' })
  try {
    selected.value = await prescriptionApi.detail(row.id)
    timeline.value = await prescriptionApi.timeline(row.id)
  } catch (e) { error.value = e.message } finally { detailBusy.value = false }
}

function pick(value) {
  status.value = value
  load(1)
}
function shortTime(value) { return value ? String(value).replace('T', ' ').slice(5, 16) : '—' }
onMounted(() => load())
</script>

<template>
  <div>
    <div class="page-header">
      <div>
        <p class="eyebrow">PRESCRIPTION SUPERVISION</p>
        <h1>处方监管</h1>
        <p>按状态检索全量处方，点开看药品明细与完整流转轨迹（谁、何时、从哪到哪）。</p>
      </div>
      <div class="actions">
        <button class="btn btn-outline" :disabled="busy" @click="load(page)">刷新</button>
      </div>
    </div>

    <div class="toolbar">
      <div class="segmented">
        <button v-for="tab in TABS" :key="tab.value" :class="{ active: status === tab.value }" @click="pick(tab.value)">
          {{ tab.label }}
        </button>
      </div>
      <span class="grow"></span>
      <span class="mono">共 {{ total }} 张</span>
    </div>

    <p v-if="error" class="form-error" role="alert">{{ error }}</p>

    <section class="card">
      <table class="data-table">
        <thead>
          <tr><th>处方号</th><th>患者</th><th>医生</th><th>诊断</th><th class="right">金额</th><th>状态</th><th>提交时间</th></tr>
        </thead>
        <tbody>
          <tr v-if="busy"><td colspan="7" class="mono">正在加载…</td></tr>
          <tr v-else-if="!items.length"><td colspan="7" class="mono">这个状态下没有处方</td></tr>
          <tr v-for="row in items" :key="String(row.id)" @click="open(row)">
            <td><b>{{ row.prescriptionNo }}</b></td>
            <td class="mono">{{ row.patientId }}</td>
            <td class="mono">{{ row.doctorId }}</td>
            <td style="max-width:260px">{{ row.diagnosis || '—' }}</td>
            <td class="right num">¥{{ row.totalAmount }}</td>
            <td><span class="badge badge-plain" :class="STATUS_TONE[row.status]">{{ STATUS_LABEL[row.status] || row.status }}</span></td>
            <td class="mono">{{ shortTime(row.submittedAt || row.createdAt) }}</td>
          </tr>
        </tbody>
      </table>
      <div class="card-foot rv-pager">
        <button class="btn btn-outline btn-sm" :disabled="busy || page <= 1" @click="load(page - 1)">上一页</button>
        <span>{{ page }} / {{ totalPages }}</span>
        <button class="btn btn-outline btn-sm" :disabled="busy || page >= totalPages" @click="load(page + 1)">下一页</button>
      </div>
    </section>

    <section v-if="selected" id="rx-drawer" class="card" style="margin-top:1rem">
      <div class="card-head">
        <div>
          <h2>{{ selected.prescriptionNo }}</h2>
          <p>患者 {{ selected.patientId }} · 医生 {{ selected.doctorId }} · 版本 v{{ selected.version }}</p>
        </div>
        <div style="display:flex;gap:.5rem;align-items:center">
          <span class="badge badge-plain" :class="STATUS_TONE[selected.status]">{{ STATUS_LABEL[selected.status] || selected.status }}</span>
          <button class="btn btn-ghost btn-sm" @click="selected = null">收起</button>
        </div>
      </div>

      <div class="card-body" :class="{ 'is-busy': detailBusy }">
        <dl class="kv">
          <dt>诊断</dt><dd>{{ selected.diagnosis || '未填写' }}</dd>
          <dt>总额</dt><dd><b>¥{{ selected.totalAmount }}</b></dd>
          <dt>有效期</dt><dd>{{ shortTime(selected.validUntil) }}</dd>
          <dt>驳回原因</dt><dd>{{ selected.rejectReason || '—' }}</dd>
        </dl>

        <h3 class="wb-sub">药品明细</h3>
        <table class="data-table">
          <thead><tr><th>药品</th><th>规格</th><th class="right">数量</th><th>用法用量</th><th class="right">天数</th><th class="right">小计</th></tr></thead>
          <tbody>
            <tr v-for="(item, index) in selected.items" :key="index">
              <td><b>{{ item.drugNameSnapshot }}</b></td>
              <td class="mono">{{ item.specificationSnapshot }}</td>
              <td class="right num">{{ item.quantity }}</td>
              <td>{{ item.dosage }}</td>
              <td class="right num">{{ item.days }}</td>
              <td class="right num">¥{{ item.subtotal }}</td>
            </tr>
          </tbody>
        </table>

        <h3 class="wb-sub">流转轨迹</h3>
        <div v-if="!timeline.length" class="rv-empty">暂无流转记录</div>
        <div v-else class="timeline">
          <div v-for="(entry, index) in timeline" :key="index" class="timeline-item">
            <b>{{ entry.action }} · {{ entry.fromStatus }} → {{ entry.toStatus }}</b>
            <small>{{ shortTime(entry.createdAt) }} · 操作人 {{ entry.operatorId }}<span v-if="entry.reason"> · {{ entry.reason }}</span></small>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>
