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
/** 状态标签只用 AntD 预设色，不写裸色值。 */
const STATUS_COLOR = {
  PENDING_REVIEW: 'warning',
  PENDING_DISPENSING: 'processing',
  REJECTED: 'error',
  DISPENSED: 'success',
  CANCELLED: 'default',
  DRAFT: 'default',
}
const STATUS_OPTIONS = TABS.map((item) => ({ value: item.value, label: item.label }))

const status = ref('PENDING_REVIEW')
const keyword = ref('')
const range = ref(null)
const items = ref([])
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const error = ref('')
const selected = ref(null)
const timeline = ref([])
const detailBusy = ref(false)
const detailError = ref('')
const detailOpen = ref(false)

const SIZE = 20

const columns = [
  { title: '患者 / 处方号', dataIndex: 'patientName', key: 'patientName', width: 230 },
  { title: '开方医生', dataIndex: 'doctorName', key: 'doctorName', width: 150 },
  { title: '诊断', dataIndex: 'diagnosis', key: 'diagnosis', ellipsis: true },
  { title: '金额', dataIndex: 'totalAmount', key: 'totalAmount', width: 120, align: 'right' },
  { title: '状态', dataIndex: 'status', key: 'status', width: 110 },
  { title: '提交时间', dataIndex: 'submittedAt', key: 'submittedAt', width: 150 },
  { title: '操作', key: 'actions', width: 88 },
]

const itemColumns = [
  { title: '药品', dataIndex: 'drugNameSnapshot', key: 'drugName' },
  { title: '规格', dataIndex: 'specificationSnapshot', key: 'specification', width: 140 },
  { title: '数量', dataIndex: 'quantity', key: 'quantity', width: 72, align: 'right' },
  { title: '用法用量', dataIndex: 'dosage', key: 'dosage', width: 180 },
  { title: '天数', dataIndex: 'days', key: 'days', width: 68, align: 'right' },
  { title: '小计', dataIndex: 'subtotal', key: 'subtotal', width: 100, align: 'right' },
]

const hasLocalFilter = computed(() => Boolean(keyword.value.trim()) || Boolean(range.value && range.value.length))
const pagination = computed(() => ({
  current: page.value,
  pageSize: SIZE,
  total: total.value,
  showSizeChanger: false,
  showTotal: (count) => `共 ${count} 张`,
}))
const emptyText = computed(() => (hasLocalFilter.value
  ? '当前页没有匹配的处方，可翻页或重置筛选'
  : '这个状态下没有处方'))

/**
 * 队列接口只支持按状态分页查询（后端契约），关键字与日期在已加载页内做本地筛选。
 */
const filteredItems = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  const [from, to] = range.value || []
  return items.value.filter((row) => {
    if (kw) {
      const haystack = [row.prescriptionNo, row.patientId, row.patientName,
        row.doctorId, row.doctorName, row.diagnosis]
        .map((value) => String(value ?? '').toLowerCase())
        .join(' ')
      if (!haystack.includes(kw)) return false
    }
    if (from || to) {
      const day = String(row.submittedAt || row.createdAt || '').slice(0, 10)
      if (!day) return false
      if (from && day < from) return false
      if (to && day > to) return false
    }
    return true
  })
})

async function load(next = 1) {
  busy.value = true
  error.value = ''
  try {
    const data = await prescriptionApi.pharmacyQueue({ status: status.value, page: next, size: SIZE })
    items.value = data.items || []
    total.value = data.total || 0
    page.value = data.page || next
    selected.value = null
    detailOpen.value = false
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

function onTableChange(nextPagination) {
  if (nextPagination.current !== page.value) load(nextPagination.current)
}

async function open(row) {
  selected.value = row
  detailOpen.value = true
  await loadDetail(row)
}

async function loadDetail(row) {
  detailBusy.value = true
  detailError.value = ''
  timeline.value = []
  try {
    selected.value = await prescriptionApi.detail(row.id)
    timeline.value = await prescriptionApi.timeline(row.id)
  } catch (e) {
    detailError.value = e.message
  } finally {
    detailBusy.value = false
  }
}

function resetFilters() {
  keyword.value = ''
  range.value = null
}

function timelineColor(entry) {
  if (entry.toStatus === 'DISPENSED') return 'green'
  if (entry.toStatus === 'REJECTED' || entry.toStatus === 'CANCELLED') return 'red'
  return 'blue'
}

function shortTime(value) { return value ? String(value).replace('T', ' ').slice(5, 16) : '—' }

onMounted(() => load())
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">处方监管</h1>
        <p class="page-sub">按状态检索全量处方，点开看药品明细与完整流转轨迹（谁、何时、从哪到哪）。</p>
      </div>
      <div class="page-actions">
        <a-button :loading="busy" @click="load(page)">刷新</a-button>
      </div>
    </div>

    <a-card>
      <a-form layout="inline" @finish="load(1)">
        <a-form-item label="状态">
          <a-select
            v-model:value="status"
            :options="STATUS_OPTIONS"
            class="status-select"
            @change="load(1)"
          />
        </a-form-item>
        <a-form-item label="关键字">
          <a-input
            v-model:value="keyword"
            placeholder="处方号 / 患者ID / 医生ID"
            allow-clear
            class="keyword-input"
            @press-enter="load(1)"
          />
        </a-form-item>
        <a-form-item label="提交日期">
          <a-range-picker
            v-model:value="range"
            value-format="YYYY-MM-DD"
            :placeholder="['开始日期', '结束日期']"
            allow-clear
            class="range-picker"
          />
        </a-form-item>
        <a-form-item>
          <a-space>
            <a-button type="primary" html-type="submit" :loading="busy">查询</a-button>
            <a-button @click="resetFilters">重置</a-button>
          </a-space>
        </a-form-item>
      </a-form>
      <p class="muted filter-hint">状态与分页由后端队列接口查询；关键字与提交日期在当前页内筛选。</p>
    </a-card>

    <a-alert v-if="error" type="error" show-icon :message="error">
      <template #action>
        <a-button size="small" :loading="busy" @click="load(page)">重试</a-button>
      </template>
    </a-alert>

    <a-card title="处方列表" :body-style="{ padding: 0 }">
      <template #extra>
        <span class="muted">
          共 {{ total }} 张<template v-if="hasLocalFilter"> · 本页匹配 {{ filteredItems.length }} 张</template>
        </span>
      </template>
      <a-table
        :columns="columns"
        :data-source="filteredItems"
        :loading="busy"
        :pagination="pagination"
        :scroll="{ x: 1000 }"
        :locale="{ emptyText }"
        :custom-row="(record) => ({ onClick: () => open(record), class: 'rx-row' })"
        row-key="id"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'patientName'">
            <b>{{ record.patientName || `患者 ${record.patientId}` }}</b>
            <div class="rx-no-small mono">{{ record.prescriptionNo }}</div>
          </template>
          <template v-else-if="column.key === 'doctorName'">
            {{ record.doctorName || `ID ${record.doctorId}` }}
          </template>
          <template v-else-if="column.key === 'diagnosis'">
            {{ record.diagnosis || '—' }}
          </template>
          <template v-else-if="column.key === 'totalAmount'">
            ¥{{ record.totalAmount }}
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="STATUS_COLOR[record.status]">{{ STATUS_LABEL[record.status] || record.status }}</a-tag>
          </template>
          <template v-else-if="column.key === 'submittedAt'">
            <span class="mono">{{ shortTime(record.submittedAt || record.createdAt) }}</span>
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-button type="link" size="small" @click.stop="open(record)">查看</a-button>
          </template>
        </template>
      </a-table>
    </a-card>

    <a-drawer v-model:open="detailOpen" title="处方详情" placement="right" :width="760">
      <template v-if="selected">
        <div class="detail-head">
          <b class="detail-no">{{ selected.prescriptionNo }}</b>
          <a-tag :color="STATUS_COLOR[selected.status]">{{ STATUS_LABEL[selected.status] || selected.status }}</a-tag>
        </div>

        <a-alert v-if="detailError" type="error" show-icon :message="detailError" class="detail-alert">
          <template #action>
            <a-button size="small" :loading="detailBusy" @click="loadDetail(selected)">重试</a-button>
          </template>
        </a-alert>

        <a-spin :spinning="detailBusy">
          <a-descriptions bordered size="small" :column="2">
            <a-descriptions-item label="患者">
              {{ selected.patientName || `ID ${selected.patientId}` }}
            </a-descriptions-item>
            <a-descriptions-item label="医生">
              {{ selected.doctorName || `ID ${selected.doctorId}` }}
            </a-descriptions-item>
            <a-descriptions-item label="诊断">{{ selected.diagnosis || '未填写' }}</a-descriptions-item>
            <a-descriptions-item label="总额"><b>¥{{ selected.totalAmount }}</b></a-descriptions-item>
            <a-descriptions-item label="有效期">{{ shortTime(selected.validUntil) }}</a-descriptions-item>
            <a-descriptions-item label="版本">v{{ selected.version }}</a-descriptions-item>
            <a-descriptions-item label="驳回原因" :span="2">{{ selected.rejectReason || '—' }}</a-descriptions-item>
          </a-descriptions>

          <a-divider orientation="left">药品明细</a-divider>
          <a-table
            :columns="itemColumns"
            :data-source="selected.items || []"
            :pagination="false"
            size="small"
            :scroll="{ x: 640 }"
            :row-key="(record) => record.sortNo ?? record.drugId"
            :locale="{ emptyText: '暂无药品明细' }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'drugName'"><b>{{ record.drugNameSnapshot }}</b></template>
              <template v-else-if="column.key === 'specification'">
                <span class="mono">{{ record.specificationSnapshot }}</span>
              </template>
              <template v-else-if="column.key === 'subtotal'">¥{{ record.subtotal }}</template>
            </template>
          </a-table>

          <a-divider orientation="left">流转轨迹</a-divider>
          <a-timeline v-if="timeline.length">
            <a-timeline-item v-for="(entry, index) in timeline" :key="index" :color="timelineColor(entry)">
              <div>
                <b>{{ entry.action }} · {{ entry.fromStatus }} → {{ entry.toStatus }}</b>
              </div>
              <div class="muted">
                {{ shortTime(entry.createdAt) }} · 操作人 {{ entry.operatorId }}<template v-if="entry.reason"> · {{ entry.reason }}</template>
              </div>
            </a-timeline-item>
          </a-timeline>
          <a-empty v-else description="暂无流转记录" />
        </a-spin>
      </template>
    </a-drawer>
  </div>
</template>

<style scoped>
.status-select {
  width: 150px;
}

.keyword-input {
  width: 220px;
}

.range-picker {
  width: 320px;
  max-width: 100%;
}

.filter-hint {
  margin: 12px 0 0;
  font-size: 12px;
}

.detail-head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 16px;
}

.rx-no-small {
  margin-top: 3px;
  color: var(--muted);
  font-size: 11px;
  opacity: 0.8;
}

.detail-no {
  font-size: 16px;
}

.detail-alert {
  margin-bottom: 16px;
}

:deep(.rx-row) {
  cursor: pointer;
}
</style>
