<script setup>
import { onMounted, ref, watch } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { adminApi } from '@/services/api'

const loading = ref(true)
const busyId = ref(null)
const error = ref('')
const orders = ref([])
const tab = ref('PENDING')
const keyword = ref('')

const REFUND_LABEL = {
  NONE: '无需退款',
  PENDING: '待退款',
  REFUNDED: '已退款',
}
const REFUND_COLOR = {
  NONE: 'default',
  PENDING: 'warning',
  REFUNDED: 'success',
}
const TABS = [
  { key: 'PENDING', label: '待退款' },
  { key: 'REFUNDED', label: '已退款' },
  { key: 'NONE', label: '无需退款' },
]

const counts = ref({ PENDING: 0, REFUNDED: 0, NONE: 0 })
const pendingTotal = ref(0)
const page = ref(1)
const total = ref(0)
let request = 0

const columns = [
  { title: '订单号', dataIndex: 'orderNo', key: 'orderNo', width: 210 },
  { title: '患者', key: 'patient', width: 150 },
  { title: '医生', key: 'doctor', width: 130 },
  { title: '问诊费', key: 'fee', width: 110, align: 'right' },
  { title: '取消原因', key: 'cancelReason', width: 220 },
  { title: '退款状态', key: 'refundStatus', width: 120 },
  { title: '创建时间', key: 'time', width: 170 },
  { title: '操作', key: 'actions', width: 130, fixed: 'right' },
]

function shortTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

async function load() {
  const version = ++request
  loading.value = true
  error.value = ''
  try {
    const [data, summary] = await Promise.all([
      adminApi.refunds({ status: tab.value, keyword: keyword.value.trim(), page: page.value, size: 10 }),
      adminApi.refundSummary(),
    ])
    if (version !== request) return
    counts.value = { PENDING: summary.pending, REFUNDED: summary.refunded, NONE: summary.none }
    pendingTotal.value = summary.pendingAmount
    total.value = Number(data.total)
    const last = Math.max(1, Math.ceil(total.value / 10))
    if (page.value > last) { page.value = last; return load() }
    orders.value = data.items
  } catch (e) {
    if (version === request) error.value = e.message
  } finally {
    if (version === request) loading.value = false
  }
}

watch([tab, keyword], () => {
  page.value = 1
  orders.value = []
  load()
})
function changePage(pagination) {
  page.value = pagination.current
  load()
}

function confirmRefund(order) {
  Modal.confirm({
    title: `确认订单 ${order.orderNo} 已退款？`,
    content: `将把 ¥${order.consultationFee} 标记为“已退款”。本期为模拟支付，线下退款完成后请再确认。`,
    okText: '确认已退款',
    cancelText: '取消',
    onOk: () => doRefund(order),
  })
}

async function doRefund(order) {
  busyId.value = order.id
  error.value = ''
  try {
    await adminApi.refundOrder(order.id, { version: order.version })
    message.success('退款状态已登记为已退款')
    await load()
  } catch (e) {
    error.value = e.status === 409
      ? `订单版本或状态已变化，请刷新后重试：${e.message}`
      : e.message
  } finally {
    busyId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">退款登记</h1>
        <p class="page-sub">
          患者取消已支付订单、医生拒诊或系统超时后进入待退款；管理员确认线下退款后在此登记。
        </p>
      </div>
      <div class="page-actions">
        <a-button :loading="loading" @click="load">
          <template #icon><ReloadOutlined /></template>
          刷新
        </a-button>
      </div>
    </div>

    <a-alert v-if="error" type="error" show-icon :message="error" class="page-alert" />

    <a-row :gutter="[16, 16]" class="summary-row">
      <a-col :xs="12" :sm="6">
        <a-card size="small">
          <a-statistic title="待退款订单" :value="counts.PENDING" />
        </a-card>
      </a-col>
      <a-col :xs="12" :sm="6">
        <a-card size="small">
          <a-statistic title="待退款金额" :value="pendingTotal" prefix="¥" :precision="2" />
        </a-card>
      </a-col>
      <a-col :xs="12" :sm="6">
        <a-card size="small">
          <a-statistic title="已退款" :value="counts.REFUNDED" />
        </a-card>
      </a-col>
      <a-col :xs="12" :sm="6">
        <a-card size="small">
          <a-statistic title="无需退款" :value="counts.NONE" />
        </a-card>
      </a-col>
    </a-row>

    <a-card :bordered="false">
      <a-tabs v-model:activeKey="tab">
        <a-tab-pane v-for="item in TABS" :key="item.key" :tab="`${item.label}（${counts[item.key]}）`" />
      </a-tabs>

      <a-input-search
        v-model:value="keyword"
        class="search"
        placeholder="搜索订单号、患者、医生或取消原因"
        allow-clear
      />

      <a-table
        :columns="columns"
        :data-source="orders"
        :loading="loading"
        :pagination="{ current: page, total, showSizeChanger: false, pageSize: 10, showTotal: (total) => `共 ${total} 条` }"
        @change="changePage"
        :scroll="{ x: 1100 }"
        row-key="id"
        size="middle"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'patient'">
            {{ record.patientName || `患者 ${record.patientId}` }}
          </template>
          <template v-else-if="column.key === 'doctor'">
            {{ record.doctorName || `医生 ${record.doctorId}` }}
          </template>
          <template v-else-if="column.key === 'fee'">
            ¥{{ record.consultationFee }}
          </template>
          <template v-else-if="column.key === 'cancelReason'">
            {{ record.cancelReason || '—' }}
          </template>
          <template v-else-if="column.key === 'refundStatus'">
            <a-tag :color="REFUND_COLOR[record.refundStatus] || 'default'">
              {{ REFUND_LABEL[record.refundStatus] || record.refundStatus }}
            </a-tag>
          </template>
          <template v-else-if="column.key === 'time'">
            {{ shortTime(record.createdAt) }}
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-button
              v-if="record.refundStatus === 'PENDING'"
              type="primary"
              size="small"
              :loading="busyId === record.id"
              @click="confirmRefund(record)"
            >
              确认退款
            </a-button>
            <span v-else class="muted">—</span>
          </template>
        </template>
      </a-table>
    </a-card>
  </div>
</template>

<style scoped>
.page-alert {
  margin-bottom: 0;
}

.summary-row {
  margin-top: 16px;
}

.search {
  width: 100%;
  max-width: 420px;
  margin: 8px 0 16px;
}
</style>
