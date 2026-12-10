<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { orderApi, prescriptionApi } from '@/services/api'
import { buildPrescriptionSlip, downloadPrescriptionPng } from '@/services/slip'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const orders = ref([])
const loading = ref(true)
const error = ref('')
const page = ref(Number(route.query.page) || 1)
const status = ref(typeof route.query.status === 'string' ? route.query.status : '')
const total = ref(0)
const size = 10
const creating = ref(Boolean(route.query.doctorId))
const form = reactive({ doctorId: String(route.query.doctorId || ''), illnessDescription: '' })
const formRef = ref()
const submitting = ref(false)
const formError = ref('')
const actionError = ref('')
const notice = ref('')
const selected = ref(null)
const detailOpen = ref(false)
const payPassword = ref('')
const cancelReason = ref('')

const slipOpen = ref(false)
const slip = ref(null)
const slipSvg = ref('')
const slipLoading = ref(false)
const slipError = ref('')
const downloading = ref(false)

const STATUS = [
  { value: '', label: '全部' },
  { value: 'PENDING_PAYMENT', label: '待支付' },
  { value: 'PENDING_ACCEPT', label: '待接诊' },
  { value: 'IN_CONSULTATION', label: '问诊中' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' },
]
const statusLabel = Object.fromEntries(STATUS.map((item) => [item.value, item.label]))
const STATUS_COLOR = {
  PENDING_PAYMENT: 'orange',
  PENDING_ACCEPT: 'gold',
  IN_CONSULTATION: 'blue',
  COMPLETED: 'green',
  CANCELLED: 'red',
}
const columns = [
  { title: '订单号', key: 'orderNo', width: 180 },
  { title: '病情', key: 'illnessDescription', ellipsis: true },
  { title: '状态', key: 'status', width: 110 },
  { title: '金额', key: 'fee', width: 110 },
  { title: '时间', key: 'createdAt', width: 150 },
  { title: '操作', key: 'actions', width: 210, align: 'right' },
]
const rules = {
  doctorId: [{ required: true, message: '请选择医生后再发起问诊', trigger: 'blur' }],
  illnessDescription: [
    { required: true, whitespace: true, message: '请填写病情描述', trigger: 'blur' },
    {
      validator: (_rule, value) => {
        const length = String(value || '').trim().length
        return length >= 10 && length <= 500
          ? Promise.resolve()
          : Promise.reject(new Error('病情描述需要 10–500 字'))
      },
      trigger: 'blur',
    },
  ],
}
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size)))
const paginationConfig = computed(() => ({
  current: page.value,
  pageSize: size,
  total: total.value,
  showSizeChanger: false,
  showQuickJumper: true,
  showTotal: (count) => `共 ${count} 条`,
}))
const timelineItems = computed(() => {
  const order = selected.value
  if (!order) return []
  const items = [
    { key: 'created', color: 'blue', title: '创建订单', time: shortTime(order.createdAt) },
  ]
  if (order.paidAt) {
    items.push({ key: 'paid', color: 'green', title: '支付完成', time: shortTime(order.paidAt) })
  }
  if (order.acceptedAt) {
    items.push({ key: 'accepted', color: 'green', title: '医生接诊', time: shortTime(order.acceptedAt) })
  }
  if (order.completedAt) {
    items.push({ key: 'completed', color: 'green', title: '问诊完成', time: shortTime(order.completedAt) })
  }
  if (order.status === 'CANCELLED') {
    items.push({
      key: 'cancelled',
      color: 'red',
      title: '订单已取消',
      time: order.cancelReason ? `原因：${order.cancelReason}` : '未填写取消原因',
    })
  } else if (order.status === 'PENDING_PAYMENT') {
    items.push({ key: 'pendingPay', color: 'gray', title: '等待支付', time: '完成支付后医生才可接诊' })
  } else if (order.status === 'PENDING_ACCEPT') {
    items.push({ key: 'pendingAccept', color: 'gray', title: '等待医生接诊', time: '医生接诊后可进入图文问诊' })
  } else if (order.status === 'IN_CONSULTATION') {
    items.push({ key: 'ongoing', color: 'blue', title: '问诊进行中', time: '可与医生在线沟通' })
  }
  return items
})

function statusColor(value) {
  return STATUS_COLOR[value] || 'default'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await orderApi.listMine({
      status: status.value || undefined,
      page: page.value,
      size,
    })
    orders.value = data?.items || []
    total.value = data?.total || 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function applyFilter(next) {
  status.value = next
  page.value = 1
  syncQuery()
}

function onStatusChange(event) {
  applyFilter(event.target.value)
}

function onTableChange(pager) {
  goPage(pager.current)
}

function goPage(next) {
  page.value = Math.min(Math.max(next, 1), totalPages.value)
  syncQuery()
}

function syncQuery() {
  const query = { ...route.query }
  if (status.value) query.status = status.value
  else delete query.status
  if (page.value > 1) query.page = String(page.value)
  else delete query.page
  router.replace({ query })
}

async function createOrder() {
  formError.value = ''
  if (!form.doctorId) return (formError.value = '请选择医生后再发起问诊')
  const text = form.illnessDescription.trim()
  if (text.length < 10 || text.length > 500) return (formError.value = '病情描述需要 10–500 字')
  submitting.value = true
  try {
    const result = await orderApi.create({ doctorId: form.doctorId, illnessDescription: text })
    creating.value = false
    form.illnessDescription = ''
    formRef.value?.clearValidate()
    selected.value = result
    detailOpen.value = true
    notice.value = '订单已创建，请在右侧完成支付'
    message.success('订单已创建，请完成支付')
    await load()
  } catch (e) {
    formError.value = e.message
  } finally {
    submitting.value = false
  }
}

async function pay(order) {
  if (payPassword.value.length < 6) return (actionError.value = '请输入登录密码（至少 6 位）')
  submitting.value = true
  actionError.value = ''
  notice.value = ''
  try {
    selected.value = await orderApi.pay(order.id, {
      password: payPassword.value,
      version: order.version,
    })
    payPassword.value = ''
    notice.value = '支付成功，订单已进入待接诊'
    message.success('支付成功，订单已进入待接诊')
    await load()
  } catch (e) {
    actionError.value = e.message
  } finally {
    submitting.value = false
  }
}

async function cancel(order) {
  submitting.value = true
  actionError.value = ''
  notice.value = ''
  try {
    selected.value = await orderApi.cancel(order.id, {
      reason: cancelReason.value.trim(),
      version: order.version,
    })
    cancelReason.value = ''
    notice.value = '订单已取消，已支付金额进入待退款'
    message.success('订单已取消')
    await load()
  } catch (e) {
    actionError.value = e.message
  } finally {
    submitting.value = false
  }
}

function confirmCancel() {
  const order = selected.value
  if (!order) return
  Modal.confirm({
    title: '确认取消这笔问诊订单？',
    content: '取消后不可恢复；如果已经支付，金额会进入待退款。',
    okText: '确认取消',
    okType: 'danger',
    cancelText: '再想想',
    onOk: () => cancel(order),
  })
}

async function openSlip(order) {
  slipOpen.value = true
  slipLoading.value = true
  slipError.value = ''
  slip.value = null
  slipSvg.value = ''
  try {
    const data = await prescriptionApi.byOrder(order.id)
    slip.value = data
    slipSvg.value = buildPrescriptionSlip(data, {
      patientName: auth.user?.name,
      orderNo: order.orderNo,
      doctorName: `ID ${data.doctorId}`,
    })
  } catch (e) {
    slipError.value = e.status === 403 ? '这次问诊还没有可查看的处方' : e.message
  } finally {
    slipLoading.value = false
  }
}

async function saveSlip() {
  if (!slipSvg.value || !slip.value) return
  downloading.value = true
  try {
    await downloadPrescriptionPng(slipSvg.value, `处方-${slip.value.prescriptionNo}.png`)
    message.success('处方图片已开始下载')
  } catch (e) {
    message.error(e.message || '处方图片生成失败')
  } finally {
    downloading.value = false
  }
}

function printSlip() {
  window.print()
}

function open(order) {
  selected.value = order
  detailOpen.value = true
  actionError.value = ''
  notice.value = ''
  payPassword.value = ''
  cancelReason.value = ''
}

function closeDetail() {
  detailOpen.value = false
  actionError.value = ''
  notice.value = ''
  payPassword.value = ''
  cancelReason.value = ''
}

function customRow(record) {
  return { onClick: () => open(record) }
}

function shortTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : '—'
}

watch([status, page], load)
onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <a-space direction="vertical" :size="4" align="start">
        <a-tag color="blue">MY CONSULTATIONS</a-tag>
        <h1 class="page-title">我的问诊</h1>
        <p class="page-sub">从下单、支付、接诊到完成，一条时间线看全；问诊结束后可以查看并保存电子处方。</p>
      </a-space>
      <div class="page-actions">
        <a-button @click="router.push({ name: 'patient-doctors' })">去找医生</a-button>
        <a-button type="primary" @click="creating = !creating">
          {{ creating ? '收起' : '发起问诊' }}
        </a-button>
      </div>
    </div>

    <a-card v-if="creating" title="填写问诊信息" :bordered="false">
      <template #extra>
        <a-typography-text type="secondary">问诊费由后端按医生档案读取</a-typography-text>
      </template>
      <a-form ref="formRef" :model="form" :rules="rules" layout="vertical" @finish="createOrder">
        <a-row :gutter="16">
          <a-col :xs="24" :md="8">
            <a-form-item label="医生 ID" name="doctorId">
              <a-input
                v-model:value="form.doctorId"
                placeholder="从医生目录选择后自动带过来"
                allow-clear
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :md="16">
            <a-form-item label="病情描述（10–500 字）" name="illnessDescription">
              <a-textarea
                v-model:value="form.illnessDescription"
                :rows="3"
                :maxlength="500"
                show-count
                placeholder="主要症状、持续时间、既往用药"
              />
            </a-form-item>
          </a-col>
        </a-row>
        <a-alert v-if="formError" type="error" show-icon :message="formError" class="form-alert" />
        <a-button type="primary" html-type="submit" :loading="submitting">创建待支付订单</a-button>
      </a-form>
    </a-card>

    <div class="toolbar">
      <a-radio-group
        class="status-filter"
        :value="status"
        aria-label="按订单状态筛选"
        button-style="solid"
        @change="onStatusChange"
      >
        <a-radio-button v-for="item in STATUS" :key="item.value || 'ALL'" :value="item.value">
          {{ item.label }}
        </a-radio-button>
      </a-radio-group>
      <span class="grow" />
      <a-typography-text type="secondary" class="mono">共 {{ total }} 条</a-typography-text>
    </div>

    <a-alert v-if="error" type="error" show-icon :message="error" class="form-alert">
      <template #action>
        <a-button size="small" @click="load">重试</a-button>
      </template>
    </a-alert>

    <a-table
      v-else
      :columns="columns"
      :data-source="orders"
      :loading="loading"
      :pagination="paginationConfig"
      :scroll="{ x: 900 }"
      row-key="id"
      :custom-row="customRow"
      @change="onTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'orderNo'">
          <a-typography-text strong class="mono">{{ record.orderNo }}</a-typography-text>
          <div class="muted mono">v{{ record.version }}</div>
        </template>
        <template v-else-if="column.key === 'illnessDescription'">
          <span>{{ record.illnessDescription }}</span>
        </template>
        <template v-else-if="column.key === 'status'">
          <a-tag :color="statusColor(record.status)">
            {{ statusLabel[record.status] || record.status }}
          </a-tag>
        </template>
        <template v-else-if="column.key === 'fee'">
          <span class="mono">¥{{ record.consultationFee }}</span>
        </template>
        <template v-else-if="column.key === 'createdAt'">
          <span class="mono">{{ shortTime(record.createdAt) }}</span>
        </template>
        <template v-else-if="column.key === 'actions'">
          <a-space :size="4">
            <a-button
              v-if="record.status === 'PENDING_PAYMENT'"
              type="primary"
              size="small"
              @click.stop="open(record)"
            >
              去支付
            </a-button>
            <a-button
              v-else-if="['IN_CONSULTATION', 'COMPLETED'].includes(record.status)"
              size="small"
              @click.stop="openSlip(record)"
            >
              电子处方
            </a-button>
            <a-button type="link" size="small" @click.stop="open(record)">详情</a-button>
          </a-space>
        </template>
      </template>

      <template #emptyText>
        <a-empty description="还没有问诊记录">
          <a-typography-text type="secondary">
            从医生目录选一位在线医生，发起第一次图文问诊。
          </a-typography-text>
          <div class="empty-action">
            <a-button type="primary" @click="router.push({ name: 'patient-doctors' })">
              去找医生
            </a-button>
          </div>
        </a-empty>
      </template>
    </a-table>

    <a-drawer
      :open="detailOpen"
      title="订单详情"
      width="min(520px, 92vw)"
      @close="closeDetail"
    >
      <template #extra>
        <a-tag v-if="selected" :color="statusColor(selected.status)">
          {{ statusLabel[selected.status] || selected.status }}
        </a-tag>
      </template>

      <template v-if="selected">
        <a-typography-title :level="4" class="detail-title">
          {{ selected.orderNo }}
        </a-typography-title>
        <a-typography-text type="secondary" class="mono">
          订单 ID {{ selected.id }} · 版本 v{{ selected.version }}
        </a-typography-text>

        <a-divider orientation="left">病情描述</a-divider>
        <a-typography-paragraph>{{ selected.illnessDescription }}</a-typography-paragraph>

        <a-divider orientation="left">订单信息</a-divider>
        <a-descriptions :column="{ xs: 1, sm: 2 }" size="small" bordered>
          <a-descriptions-item label="医生">ID {{ selected.doctorId }}</a-descriptions-item>
          <a-descriptions-item label="问诊费">¥{{ selected.consultationFee }}</a-descriptions-item>
          <a-descriptions-item label="退款">{{ selected.refundStatus }}</a-descriptions-item>
          <a-descriptions-item label="创建">{{ shortTime(selected.createdAt) }}</a-descriptions-item>
        </a-descriptions>

        <a-divider orientation="left">订单进度</a-divider>
        <a-timeline>
          <a-timeline-item v-for="item in timelineItems" :key="item.key" :color="item.color">
            <strong>{{ item.title }}</strong>
            <div class="muted">{{ item.time }}</div>
          </a-timeline-item>
        </a-timeline>

        <template v-if="selected.status === 'PENDING_PAYMENT'">
          <a-form layout="vertical">
            <a-form-item label="登录密码（模拟支付）">
              <a-input-password
                v-model:value="payPassword"
                placeholder="输入登录密码确认支付"
                @press-enter="pay(selected)"
              />
            </a-form-item>
          </a-form>
        </template>

        <template v-if="['PENDING_PAYMENT', 'PENDING_ACCEPT'].includes(selected.status)">
          <a-form layout="vertical">
            <a-form-item label="取消原因（可留空）">
              <a-input
                v-model:value="cancelReason"
                :maxlength="255"
                placeholder="例如：暂时不需要了"
              />
            </a-form-item>
          </a-form>
        </template>

        <a-alert v-if="notice" type="success" show-icon :message="notice" class="drawer-alert" />
        <a-alert
          v-if="actionError"
          type="error"
          show-icon
          :message="actionError"
          class="drawer-alert"
        />

        <a-space wrap class="drawer-actions">
          <a-button
            v-if="selected.status === 'PENDING_PAYMENT'"
            type="primary"
            :loading="submitting"
            @click="pay(selected)"
          >
            确认支付
          </a-button>
          <a-button
            v-if="['PENDING_PAYMENT', 'PENDING_ACCEPT'].includes(selected.status)"
            danger
            :disabled="submitting"
            @click="confirmCancel"
          >
            取消订单
          </a-button>
          <a-button
            v-if="['IN_CONSULTATION', 'COMPLETED'].includes(selected.status)"
            @click="openSlip(selected)"
          >
            电子处方
          </a-button>
        </a-space>
      </template>
    </a-drawer>

    <a-modal
      v-model:open="slipOpen"
      title="电子处方"
      :width="820"
      :footer="null"
      destroy-on-close
    >
      <div class="slip-head">
        <a-typography-text type="secondary">可以保存成图片，或直接打印</a-typography-text>
      </div>

      <a-spin v-if="slipLoading" tip="正在生成处方…" class="slip-spin">
        <div class="slip-spin-body" />
      </a-spin>
      <a-alert
        v-else-if="slipError"
        type="warning"
        show-icon
        :message="slipError"
        description="处方审核通过后这里才会有内容。"
      />
      <div v-else class="slip-wrap" v-html="slipSvg"></div>

      <div class="slip-actions">
        <a-button @click="slipOpen = false">关闭</a-button>
        <a-button v-if="slipSvg" @click="printSlip">打印 / 存 PDF</a-button>
        <a-button v-if="slipSvg" type="primary" :loading="downloading" @click="saveSlip">
          保存为图片
        </a-button>
      </div>
    </a-modal>
  </div>
</template>

<style scoped>
.status-filter {
  max-width: 100%;
  overflow-x: auto;
}

.form-alert {
  margin-bottom: 16px;
}

.empty-action {
  margin-top: 12px;
}

.detail-title {
  margin-bottom: 4px;
}

.drawer-alert {
  margin: 12px 0;
}

.drawer-actions {
  margin-top: 16px;
}

.slip-head {
  margin-bottom: 12px;
}

.slip-spin {
  display: block;
}

.slip-spin-body {
  height: 240px;
}

.slip-wrap {
  overflow-x: auto;
}

.slip-wrap :deep(svg) {
  max-width: 100%;
  height: auto;
}

.slip-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}
</style>