<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { adminApi } from '@/services/api'

const SIZE = 20

const filters = reactive({ from: null, to: null, action: '', actorRole: '' })
const stats = ref(null)
const logs = ref([])
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const exporting = ref(false)
const error = ref('')
const selected = ref(null)
const detailOpen = ref(false)

const ORDER_LABEL = {
  PENDING_PAYMENT: '待支付', PENDING_ACCEPT: '待接诊', IN_CONSULTATION: '问诊中',
  COMPLETED: '已完成', CANCELLED: '已取消',
}
const RX_LABEL = {
  DRAFT: '草稿', PENDING_REVIEW: '待审核', REJECTED: '已驳回',
  PENDING_DISPENSING: '待核销', DISPENSED: '已核销', CANCELLED: '已作废',
}
/** 进度条只用 AntD 状态色（success / exception / normal），不写裸色值。 */
const ORDER_STATUS = { COMPLETED: 'success', CANCELLED: 'exception' }
const RX_STATUS = { DISPENSED: 'success', REJECTED: 'exception', CANCELLED: 'exception' }

const ROLE_OPTIONS = [
  { value: '', label: '全部角色' },
  { value: 'PATIENT', label: '患者' },
  { value: 'DOCTOR', label: '医生' },
  { value: 'PHARMACIST', label: '药师' },
  { value: 'ADMIN', label: '管理员' },
]

/** 审计日志的存储值是稳定英文码，页面展示统一转中文。 */
const ACTION_OPTIONS = [
  { value: 'LOGIN', label: '登录' },
  { value: 'PASSWORD_RESET', label: '找回密码' },
  { value: 'ORDER_CREATE', label: '创建订单' },
  { value: 'ORDER_PAY', label: '订单支付' },
  { value: 'ORDER_ACCEPT', label: '医生接诊' },
  { value: 'ORDER_REJECT', label: '医生拒诊' },
  { value: 'ORDER_END', label: '结束问诊' },
  { value: 'ORDER_CANCEL', label: '取消订单' },
  { value: 'ORDER_REFUND', label: '确认退款' },
  { value: 'PRESCRIPTION_SUBMIT', label: '提交处方' },
  { value: 'PRESCRIPTION_APPROVE', label: '审方通过' },
  { value: 'PRESCRIPTION_REJECT', label: '审方驳回' },
  { value: 'PRESCRIPTION_DISPENSE', label: '处方核销' },
  { value: 'PRESCRIPTION_WITHDRAW', label: '撤回处方' },
  { value: 'PRESCRIPTION_CANCEL', label: '处方作废' },
  { value: 'PRESCRIPTION_EXPIRE', label: '处方过期' },
  { value: 'REVIEW_CREATE', label: '提交评价' },
  { value: 'REVIEW_MODERATE', label: '评价审核' },
  { value: 'USER_CREATE', label: '创建账号' },
  { value: 'USER_STATUS_CHANGE', label: '启停账号' },
  { value: 'USER_RESET_PASSWORD', label: '重置密码' },
]

const ACTION_LABELS = Object.fromEntries(ACTION_OPTIONS.map((item) => [item.value, item.label]))
const ROLE_LABELS = { PATIENT: '患者', DOCTOR: '医生', PHARMACIST: '药师', ADMIN: '管理员', SYSTEM: '系统' }
const TARGET_LABELS = { ORDER: '订单', PRESCRIPTION: '处方', USER: '用户', DRUG: '药品' }
const RESULT_LABELS = { SUCCESS: '成功', FAILURE: '失败' }

function actionLabel(value) {
  return ACTION_LABELS[value] || '其他操作'
}

function roleLabel(value) {
  return ROLE_LABELS[value] || value || '—'
}

function targetLabel(value) {
  return TARGET_LABELS[value] || value || '—'
}

function resultLabel(value) {
  return RESULT_LABELS[value] || value || '—'
}

function targetText(record) {
  if (!record?.targetType) return '—'
  return record.targetId == null
    ? targetLabel(record.targetType)
    : `${targetLabel(record.targetType)} #${record.targetId}`
}

const users = ref([])
const userMap = computed(() => new Map(users.value.map((user) => [String(user.id), user])))

function operatorLabel(id) {
  const user = userMap.value.get(String(id))
  if (!user) return `用户 #${id ?? '—'}`
  return `${user.name || '未命名'}（${roleLabel(user.role)}）`
}

async function loadUsers() {
  try {
    const data = await adminApi.users({ page: 1, size: 100 })
    users.value = data?.items || []
  } catch {
    users.value = []
  }
}

function filterAction(input, option) {
  const text = String(input || '').toLowerCase()
  return String(option.value || '').toLowerCase().includes(text)
    || String(option.label || '').toLowerCase().includes(text)
}

const columns = [
  { title: '时间', dataIndex: 'createdAt', key: 'createdAt', width: 160 },
  { title: '动作', dataIndex: 'action', key: 'action', width: 200 },
  { title: '角色', dataIndex: 'actorRole', key: 'actorRole', width: 120 },
  { title: '目标', key: 'target', width: 220 },
  { title: '结果', dataIndex: 'result', key: 'result', width: 120 },
  { title: '操作人', dataIndex: 'operatorId', key: 'operator', width: 150, align: 'right' },
  { title: '操作', key: 'actions', width: 80 },
]

const orderBars = computed(() => toBars(stats.value?.orderStatusCounts, ORDER_LABEL, ORDER_STATUS))
const rxBars = computed(() => toBars(stats.value?.prescriptionStatusCounts, RX_LABEL, RX_STATUS))
const rejection = computed(() => Math.round(Number(stats.value?.rejectionRate ?? 0) * 100))
const dispense = computed(() => Math.round(Number(stats.value?.dispenseRate ?? 0) * 100))
const pagination = computed(() => ({
  current: page.value,
  pageSize: SIZE,
  total: total.value,
  showSizeChanger: false,
  showTotal: (count) => `共 ${count} 条`,
}))
const detailText = computed(() => JSON.stringify(selected.value?.detail ?? {}, null, 2))

/** 状态计数 → 进度条数据；percent 为该状态占本维度的比例。 */
function toBars(counts, labels, statuses) {
  const entries = Object.entries(counts || {})
  const sum = entries.reduce((acc, [, value]) => acc + Number(value), 0)
  return entries.map(([key, value]) => ({
    key,
    label: labels[key] || key,
    value: Number(value),
    percent: sum ? Math.round((Number(value) / sum) * 100) : 0,
    status: statuses[key] || 'normal',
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
  detailOpen.value = false
  try {
    const [overview, data] = await Promise.all([
      adminApi.stats({ from: filters.from || undefined, to: filters.to || undefined }),
      adminApi.auditLogs({ ...filters, from: filters.from || undefined, to: filters.to || undefined, page: next, size: SIZE }),
    ])
    stats.value = overview
    logs.value = data.items || []
    total.value = data.total || 0
    page.value = data.page || next
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

function onTableChange(nextPagination) {
  if (nextPagination.current !== page.value) load(nextPagination.current)
}

function resetFilters() {
  filters.from = null
  filters.to = null
  filters.action = ''
  filters.actorRole = ''
  load(1)
}

function openDetail(entry) {
  selected.value = entry
  detailOpen.value = true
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
    const header = ['ID', '时间', '动作', '目标', '操作人', '操作角色', '结果', '客户端IP', '详情']
    const lines = [header.join(',')]
    rows.forEach((row) => {
      lines.push([
        row.id, row.createdAt, actionLabel(row.action), targetText(row),
        operatorLabel(row.operatorId), roleLabel(row.actorRole), resultLabel(row.result),
        row.clientIp, JSON.stringify(row.detail ?? {}),
      ].map(csvCell).join(','))
    })
    const blob = new Blob([`\ufeff${lines.join('\r\n')}`], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `操作日志-${new Date().toISOString().slice(0, 10)}.csv`
    link.click()
    URL.revokeObjectURL(url)
    message.success(`已导出 ${rows.length} 条日志`)
  } catch (e) {
    error.value = `导出失败：${e.message}`
  } finally {
    exporting.value = false
  }
}

function short(value) { return value ? String(value).replace('T', ' ').slice(0, 16) : '—' }

function ymd(date) {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}

/** 进入页面时预选最近 7 天。 */
function useRecentSevenDays() {
  const to = new Date()
  const from = new Date()
  from.setDate(to.getDate() - 6)
  filters.from = ymd(from)
  filters.to = ymd(to)
}

onMounted(() => {
  useRecentSevenDays()
  loadUsers()
  load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">统计与审计</h1>
      </div>
      <div class="page-actions">
        <a-button :loading="busy" @click="load(page)">刷新</a-button>
        <a-button type="primary" :loading="exporting" :disabled="!logs.length" @click="exportCsv">
          导出 CSV
        </a-button>
      </div>
    </div>

    <a-card>
      <a-form layout="inline" :model="filters" @finish="load(1)">
        <a-form-item label="开始日期">
          <a-date-picker
            v-model:value="filters.from"
            value-format="YYYY-MM-DD"
            placeholder="开始日期"
            :disabled="busy"
            class="date-picker"
          />
        </a-form-item>
        <a-form-item label="结束日期">
          <a-date-picker
            v-model:value="filters.to"
            value-format="YYYY-MM-DD"
            placeholder="结束日期"
            :disabled="busy"
            class="date-picker"
          />
        </a-form-item>
        <a-form-item label="操作动作">
          <a-auto-complete
            v-model:value="filters.action"
            :options="ACTION_OPTIONS"
            :filter-option="filterAction"
            placeholder="选择操作类型"
            allow-clear
            :disabled="busy"
            class="action-input"
          />
        </a-form-item>
        <a-form-item label="角色">
          <a-select
            v-model:value="filters.actorRole"
            :options="ROLE_OPTIONS"
            :disabled="busy"
            class="role-select"
          />
        </a-form-item>
        <a-form-item>
          <a-space>
            <a-button type="primary" html-type="submit" :loading="busy">查询</a-button>
            <a-button :disabled="busy" @click="resetFilters">重置</a-button>
          </a-space>
        </a-form-item>
      </a-form>
      <a-typography-text type="secondary" class="filter-hint">
        初始显示最近 7 天。查看更早的记录，请选择起止日期。
      </a-typography-text>
    </a-card>

    <a-alert v-if="error" type="error" show-icon :message="error">
      <template #action>
        <a-button size="small" :loading="busy" @click="load(page)">重试</a-button>
      </template>
    </a-alert>

    <a-card v-if="busy && !stats">
      <a-skeleton active :paragraph="{ rows: 2 }" />
    </a-card>

    <template v-if="stats">
      <a-row :gutter="[16, 16]">
        <a-col :xs="24" :sm="12" :xl="6">
          <a-card>
            <a-statistic title="订单总量" :value="stats.orderTotal" />
            <div class="muted stat-hint">含全部状态</div>
          </a-card>
        </a-col>
        <a-col :xs="24" :sm="12" :xl="6">
          <a-card>
            <a-statistic title="处方总量" :value="stats.prescriptionTotal" />
            <div class="muted stat-hint">含草稿与被驳回</div>
          </a-card>
        </a-col>
        <a-col :xs="24" :sm="12" :xl="6">
          <a-card>
            <a-statistic title="驳回率" :value="rejection" suffix="%" />
            <a-progress :percent="rejection" status="exception" :show-info="false" size="small" />
            <div class="muted stat-hint">已驳回 / 已审方（驳回、待核销、已核销）</div>
          </a-card>
        </a-col>
        <a-col :xs="24" :sm="12" :xl="6">
          <a-card>
            <a-statistic title="核销率" :value="dispense" suffix="%" />
            <a-progress :percent="dispense" status="success" :show-info="false" size="small" />
            <div class="muted stat-hint">已核销 / 审核通过（待核销、已核销）</div>
          </a-card>
        </a-col>
      </a-row>

      <a-row :gutter="[16, 16]">
        <a-col :xs="24" :lg="12">
          <a-card title="订单状态分布">
            <template #extra><span class="muted">按当前筛选区间统计</span></template>
            <div class="dist">
              <div v-for="bar in orderBars" :key="bar.key" class="dist-row">
                <span class="dist-label">{{ bar.label }}</span>
                <a-progress
                  class="dist-bar"
                  :percent="bar.percent"
                  :status="bar.status"
                  :show-info="false"
                  size="small"
                />
                <b class="dist-value">{{ bar.value }}</b>
                <span class="dist-percent muted">{{ bar.percent }}%</span>
              </div>
            </div>
            <a-empty v-if="!orderBars.length" description="暂无数据" />
          </a-card>
        </a-col>
        <a-col :xs="24" :lg="12">
          <a-card title="处方状态分布">
            <template #extra><span class="muted">草稿、待审核、驳回、核销各占多少</span></template>
            <div class="dist">
              <div v-for="bar in rxBars" :key="bar.key" class="dist-row">
                <span class="dist-label">{{ bar.label }}</span>
                <a-progress
                  class="dist-bar"
                  :percent="bar.percent"
                  :status="bar.status"
                  :show-info="false"
                  size="small"
                />
                <b class="dist-value">{{ bar.value }}</b>
                <span class="dist-percent muted">{{ bar.percent }}%</span>
              </div>
            </div>
            <a-empty v-if="!rxBars.length" description="暂无数据" />
          </a-card>
        </a-col>
      </a-row>
    </template>

    <a-card title="审计日志" :body-style="{ padding: 0 }">
      <template #extra>
        <span class="muted">共 {{ total }} 条 · 点击行查看详情</span>
      </template>
      <a-table
        :columns="columns"
        :data-source="logs"
        :loading="busy"
        :pagination="pagination"
        :scroll="{ x: 900 }"
        :custom-row="(record) => ({ onClick: () => openDetail(record), class: 'log-row' })"
        :locale="{ emptyText: '没有符合条件的日志' }"
        row-key="id"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'createdAt'">
            <span class="mono">{{ short(record.createdAt) }}</span>
          </template>
          <template v-else-if="column.key === 'action'">
            <span :title="record.action">{{ actionLabel(record.action) }}</span>
          </template>
          <template v-else-if="column.key === 'target'">
            {{ targetText(record) }}
          </template>
          <template v-else-if="column.key === 'actorRole'">
            {{ roleLabel(record.actorRole) }}
          </template>
          <template v-else-if="column.key === 'result'">
            <a-tag :color="record.result === 'SUCCESS' ? 'success' : 'error'">
              {{ resultLabel(record.result) }}
            </a-tag>
          </template>
          <template v-else-if="column.key === 'operator'">
            {{ operatorLabel(record.operatorId) }}
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-button type="link" size="small" @click.stop="openDetail(record)">详情</a-button>
          </template>
        </template>
      </a-table>
    </a-card>

    <a-drawer v-model:open="detailOpen" title="审计日志详情" placement="right" :width="640">
      <template v-if="selected">
        <a-descriptions bordered size="small" :column="1">
          <a-descriptions-item label="时间">{{ short(selected.createdAt) }}</a-descriptions-item>
          <a-descriptions-item label="动作">
            <span :title="selected.action">{{ actionLabel(selected.action) }}</span>
            <span class="muted mono">（{{ selected.action }}）</span>
          </a-descriptions-item>
          <a-descriptions-item label="目标">{{ targetText(selected) }}</a-descriptions-item>
          <a-descriptions-item label="结果">
            <a-tag :color="selected.result === 'SUCCESS' ? 'success' : 'error'">
              {{ resultLabel(selected.result) }}
            </a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="操作角色">{{ roleLabel(selected.actorRole) }}</a-descriptions-item>
          <a-descriptions-item label="操作人">{{ operatorLabel(selected.operatorId) }}</a-descriptions-item>
          <a-descriptions-item label="客户端 IP">
            <span class="mono">{{ selected.clientIp || '未记录' }}</span>
          </a-descriptions-item>
        </a-descriptions>

        <a-divider orientation="left">详情数据</a-divider>
        <pre class="mono log-json">{{ detailText }}</pre>
      </template>
      <a-empty v-else description="请选择一条日志" />
    </a-drawer>
  </div>
</template>

<style scoped>
.date-picker {
  width: 150px;
}

.action-input {
  width: 220px;
}

.filter-hint {
  display: block;
  margin-top: 8px;
  font-size: 12px;
}

.role-select {
  width: 150px;
}

.stat-hint {
  margin-top: 8px;
  font-size: 12px;
}

.dist {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.dist-row {
  display: grid;
  grid-template-columns: 92px minmax(0, 1fr) 72px 44px;
  gap: 12px;
  align-items: center;
}

.dist-label {
  font-size: 13px;
}

.dist-bar {
  margin: 0;
}

.dist-value,
.dist-percent {
  text-align: right;
}

.dist-percent {
  font-size: 12px;
}

.log-json {
  max-height: 360px;
  margin: 0;
  padding: 12px;
  overflow: auto;
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

:deep(.log-row) {
  cursor: pointer;
}

@media (max-width: 576px) {
  .dist-row {
    grid-template-columns: 76px minmax(0, 1fr) 56px;
  }

  .dist-percent {
    display: none;
  }
}
</style>
