<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { FileTextOutlined, ReloadOutlined } from '@ant-design/icons-vue'
import { message, Modal } from 'ant-design-vue'
import { messageApi, orderApi, prescriptionApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import ChatImage from '@/components/ChatImage.vue'

const auth = useAuthStore()
const router = useRouter()

const orders = ref([])
const loading = ref(true)
const error = ref('')
const tab = ref('PENDING_ACCEPT')
const selectedId = ref(null)
const panel = ref('patient')
const busy = ref('')
const actionError = ref('')
const messages = ref([])
const chatLoading = ref(false)
const chatInput = ref('')
const uploading = ref(false)
const refuseReason = ref('')
const showRefuse = ref(false)
const now = ref(Date.now())
const prescriptions = ref([])
let ticker = null
let chatTimer = null
let prescriptionTimer = null

const TABS = [
  { key: 'PENDING_ACCEPT', label: '待接诊' },
  { key: 'IN_CONSULTATION', label: '问诊中' },
  { key: 'COMPLETED', label: '已完成' },
]
const statusLabel = {
  PENDING_PAYMENT: '待支付', PENDING_ACCEPT: '待接诊', IN_CONSULTATION: '问诊中',
  COMPLETED: '已完成', CANCELLED: '已取消',
}
const statusColor = {
  PENDING_PAYMENT: 'warning',
  PENDING_ACCEPT: 'warning',
  IN_CONSULTATION: 'processing',
  COMPLETED: 'success',
  CANCELLED: 'error',
}
const RX_STATUS_LABEL = {
  DRAFT: '草稿', PENDING_REVIEW: '待药师审核', REJECTED: '已驳回',
  PENDING_DISPENSING: '待发药', DISPENSED: '已核销', CANCELLED: '已作废',
}
const RX_STATUS_COLOR = {
  DRAFT: 'default', PENDING_REVIEW: 'processing', REJECTED: 'error',
  PENDING_DISPENSING: 'warning', DISPENSED: 'success', CANCELLED: 'default',
}

const selected = computed(() => orders.value.find((o) => String(o.id) === String(selectedId.value)) || null)
const counts = computed(() => {
  const map = { PENDING_ACCEPT: 0, IN_CONSULTATION: 0, COMPLETED: 0 }
  orders.value.forEach((o) => { if (o.status in map) map[o.status] += 1 })
  return map
})
const list = computed(() => orders.value.filter((o) => o.status === tab.value))
const tabLabel = computed(() => TABS.find((t) => t.key === tab.value)?.label || '')
const emptyText = computed(() => `没有处于「${tabLabel.value}」的订单`)

/* ---------------------------- 本次问诊的处方状态 ---------------------------- */

const latestPrescription = computed(() => prescriptions.value[0] || null)
const usablePrescription = computed(() => prescriptions.value.find(
  (item) => ['PENDING_DISPENSING', 'DISPENSED'].includes(item.status),
) || null)
const unresolvedPrescription = computed(() => prescriptions.value.find(
  (item) => ['DRAFT', 'PENDING_REVIEW', 'REJECTED'].includes(item.status),
) || null)
const latestRejected = computed(() => (
  latestPrescription.value?.status === 'REJECTED' ? latestPrescription.value : null
))

/**
 * 医生最关心两件事：处方被驳回要改，处方核销完才能结束问诊。
 * 这里把最近一张处方与「已通过/已核销」的处方合成一条醒目提示。
 */
const prescriptionAlert = computed(() => {
  if (!selected.value || !prescriptions.value.length) return null
  if (latestRejected.value) {
    return {
      type: 'error',
      message: '处方已被药师驳回',
      description: latestRejected.value.rejectReason || '药师未填写驳回原因，请查看处方详情。',
      action: 'rejected',
      prescriptionId: latestRejected.value.id,
    }
  }
  const usable = usablePrescription.value
  if (usable?.status === 'DISPENSED') {
    return {
      type: 'success',
      message: '处方已核销，可以结束问诊',
      description: `药师已于 ${timeOf(usable.dispensedAt)} 完成核销，可点击「有处方结束」。`,
      action: 'view',
      prescriptionId: usable.id,
    }
  }
  if (usable) {
    return {
      type: 'info',
      message: '处方已通过审核，等待药师核销',
      description: '核销完成后这里会提示，再点击「有处方结束」。',
      action: 'view',
      prescriptionId: usable.id,
    }
  }
  const latest = latestPrescription.value
  if (latest?.status === 'PENDING_REVIEW') {
    return {
      type: 'info',
      message: '处方已提交，等待药师审核',
      description: '药师通过或驳回后，本页会自动刷新提示。',
      action: 'view',
      prescriptionId: latest.id,
    }
  }
  if (latest?.status === 'DRAFT') {
    return {
      type: 'warning',
      message: '处方草稿尚未提交审核',
      description: '请继续编辑并提交药师审核，或作废草稿。',
      action: 'edit',
      prescriptionId: latest.id,
    }
  }
  return null
})

const canEndWithPrescription = computed(() => Boolean(usablePrescription.value))
const canEndWithoutPrescription = computed(
  () => !usablePrescription.value && !unresolvedPrescription.value,
)

function endHint(noPrescription) {
  if (noPrescription) {
    if (usablePrescription.value) return '本次问诊已有可用处方，不能选择无处方结束'
    if (unresolvedPrescription.value) return '请先处理草稿/待审核/已驳回的处方，再结束问诊'
    return ''
  }
  if (!latestPrescription.value) return '请先开具处方；如确实无需处方，请选择「无处方结束」'
  if (!usablePrescription.value) return '处方通过审核后才能结束问诊'
  return ''
}

/** 待接诊 24 小时、待支付 30 分钟，都在列表上倒计时。 */
function deadlineOf(order) {
  if (order.status === 'PENDING_PAYMENT' && order.createdAt) return new Date(order.createdAt).getTime() + 30 * 60000
  if (order.status === 'PENDING_ACCEPT' && order.paidAt) return new Date(order.paidAt).getTime() + 24 * 3600000
  return 0
}
function restOf(order) {
  const deadline = deadlineOf(order)
  if (!deadline) return null
  const left = deadline - now.value
  if (left <= 0) return { text: '已超时', urgent: true }
  const h = Math.floor(left / 3600000)
  const m = Math.floor((left % 3600000) / 60000)
  const s = Math.floor((left % 60000) / 1000)
  return {
    text: h > 0 ? `${h} 小时 ${m} 分` : `${m} 分 ${String(s).padStart(2, '0')} 秒`,
    urgent: left < 3600000,
  }
}
function timeOf(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

const timeline = computed(() => {
  const order = selected.value
  if (!order) return []
  return [
    { key: 'created', label: '下单', time: timeOf(order.createdAt), done: Boolean(order.createdAt) },
    { key: 'paid', label: '支付', time: timeOf(order.paidAt), done: Boolean(order.paidAt) },
    { key: 'accepted', label: '接诊', time: timeOf(order.acceptedAt), done: Boolean(order.acceptedAt) },
    { key: 'completed', label: '完成', time: timeOf(order.completedAt), done: Boolean(order.completedAt) },
  ]
})

function selectOrder(order) {
  selectedId.value = order.id
}

async function load() {
  loading.value = true; error.value = ''
  try {
    const data = await orderApi.doctorList({ page: 1, size: 100 })
    orders.value = data?.items || []
    // 默认落在有数据的页签：避免「待接诊 0」时工作台整屏空态
    if (!orders.value.some((o) => o.status === tab.value)) {
      const firstNonEmpty = TABS.find((t) => orders.value.some((o) => o.status === t.key))
      if (firstNonEmpty) tab.value = firstNonEmpty.key
    }
    if (!selectedId.value && list.value.length) selectedId.value = list.value[0].id
  } catch (e) { error.value = e.message } finally { loading.value = false }
}

async function loadMessages() {
  if (!selected.value) return
  chatLoading.value = true
  try {
    const data = await messageApi.list(selected.value.id, { page: 1, size: 100 })
    messages.value = data?.items || []
  } catch { messages.value = [] } finally { chatLoading.value = false }
}

/**
 * 读取本次问诊的全部处方（医生视角），用于展示驳回/待审核/已核销状态。
 * 药师操作后 4 秒轮询会自动刷新，医生不需要手动点刷新才知道处方已通过。
 */
async function loadPrescriptions() {
  const order = selected.value
  if (!order || !['IN_CONSULTATION', 'COMPLETED'].includes(order.status)) {
    prescriptions.value = []
    return
  }
  const orderId = order.id
  try {
    const data = await prescriptionApi.listMine({ orderId, page: 1, size: 20 })
    // 快速切换订单时丢弃上一次请求的迟到结果，避免把 A 单的处方显示到 B 单上
    if (String(selected.value?.id) !== String(orderId)) return
    prescriptions.value = data?.items || []
  } catch {
    // 处方列表失败不阻塞聊天与结束问诊，错误由后端操作兜底提示
    if (String(selected.value?.id) === String(orderId)) prescriptions.value = []
  }
}

async function pollPrescriptions() {
  if (document.visibilityState === 'hidden') return
  if (!selected.value || selected.value.status !== 'IN_CONSULTATION') return
  await loadPrescriptions()
}

/** 3 秒轮询当前会话，医生端不需要手动刷新才能看到患者新消息。 */
async function pollChat() {
  if (panel.value !== 'chat' || !selected.value || document.visibilityState === 'hidden') return
  if (!['PENDING_ACCEPT', 'IN_CONSULTATION'].includes(selected.value.status)) return
  try {
    const data = await messageApi.list(selected.value.id, { page: 1, size: 100 })
    messages.value = data?.items || []
  } catch {
    // 轮询失败不打断当前会话。
  }
}

async function send() {
  const text = chatInput.value.trim()
  if (!text || !selected.value) return
  try {
    await messageApi.sendText(selected.value.id, text)
    chatInput.value = ''
    await loadMessages()
  } catch (e) { actionError.value = e.message }
}

/** 上传图片 → 发送一条 IMAGE 消息 → 刷新聊天。before-upload 返回 false，上传由业务接口完成。 */
async function onPickImage(file) {
  if (!file || !selected.value) return false
  const orderId = selected.value.id
  uploading.value = true
  actionError.value = ''
  try {
    const result = await messageApi.uploadImage(orderId, file)
    await messageApi.sendImage(orderId, result.imagePath)
    await loadMessages()
  } catch (e) {
    actionError.value = e.message
  } finally {
    uploading.value = false
  }
  return false
}

async function act(action, payload = {}) {
  if (!selected.value || busy.value) return
  if (action === 'refuse' && refuseReason.value.trim().length < 5) {
    actionError.value = '拒诊理由至少 5 个字'
    return
  }
  busy.value = action; actionError.value = ''
  try {
    if (action === 'accept') await orderApi.accept(selected.value.id, { version: selected.value.version })
    if (action === 'refuse') await orderApi.refuse(selected.value.id, { version: selected.value.version, reason: refuseReason.value.trim() })
    if (action === 'end') await orderApi.end(selected.value.id, { version: selected.value.version, noPrescription: payload.noPrescription })
    message.success(action === 'accept' ? '已接诊，请及时与患者沟通' : action === 'refuse' ? '已拒诊，订单已关闭' : '本次问诊已结束')
    showRefuse.value = false
    refuseReason.value = ''
    const keepId = selectedId.value
    await load()
    selectedId.value = keepId
  } catch (e) {
    actionError.value = e.message
    message.error(e.message)
  } finally { busy.value = '' }
}

function openRefuse() {
  refuseReason.value = ''
  showRefuse.value = true
}

function openPrescription() {
  if (!selected.value) return
  router.push({ path: '/doctor/prescriptions', query: { orderId: selected.value.id } })
}

/** 处方管理页支持按处方 ID 直达，驳回提示里的「去处理」用这个入口。 */
function openPrescriptionById(id) {
  router.push({ path: '/doctor/prescriptions', query: { prescriptionId: id } })
}

/** 结束问诊不可逆：有处方 / 无处方分别确认，确认后带乐观锁 version 调用后端。 */
function confirmEnd(noPrescription) {
  if (!selected.value) return
  Modal.confirm({
    title: noPrescription ? '无处方结束问诊' : '有处方结束问诊',
    content: noPrescription
      ? '确认该患者无需开具处方，直接结束本次问诊？结束后订单不可再操作。'
      : '确认该订单已开具处方并结束本次问诊？结束后订单不可再操作。',
    okText: '结束问诊',
    okType: noPrescription ? 'danger' : 'primary',
    cancelText: '取消',
    onOk: () => act('end', { noPrescription }),
  })
}

watch(tab, () => {
  selectedId.value = list.value[0]?.id ?? null
})
watch(selectedId, (id) => {
  messages.value = []; actionError.value = ''; showRefuse.value = false
  prescriptions.value = []
  if (id) loadPrescriptions()
  if (id && panel.value === 'chat') loadMessages()
})
watch(panel, (value) => { if (value === 'chat' && selected.value) loadMessages() })

onMounted(() => {
  load()
  ticker = setInterval(() => { now.value = Date.now() }, 1000)
  chatTimer = setInterval(pollChat, 3000)
  prescriptionTimer = setInterval(pollPrescriptions, 4000)
})
onUnmounted(() => {
  clearInterval(ticker)
  clearInterval(chatTimer)
  clearInterval(prescriptionTimer)
})
</script>

<template>
  <div class="page workbench">
    <div class="page-head">
      <div>
        <h1 class="page-title">接诊工作台</h1>
        <p class="page-sub">
          待接诊、问诊中、已完成都在这一屏；点开右侧可以直接聊天、看病情、开处方、结束问诊。
        </p>
      </div>
      <div class="page-actions">
        <a-button :loading="loading" :disabled="loading" @click="load">
          <template #icon><ReloadOutlined /></template>
          刷新
        </a-button>
      </div>
    </div>

    <a-row :gutter="[16, 16]">
      <!-- 左栏：按状态分组的订单队列 -->
      <a-col :xs="24" :lg="9" :xl="8">
        <a-card :bordered="false" class="queue-card">
          <a-tabs v-model:active-key="tab" size="small" class="queue-tabs">
            <a-tab-pane v-for="item in TABS" :key="item.key">
              <template #tab>
                <span>{{ item.label }}</span>
                <a-badge :count="counts[item.key]" :show-zero="false" :offset="[4, -2]" />
              </template>
            </a-tab-pane>
          </a-tabs>

          <a-alert
            v-if="error"
            type="error"
            show-icon
            message="订单接口暂不可用"
            :description="error"
            class="queue-alert"
          >
            <template #action>
              <a-button size="small" @click="load">重试</a-button>
            </template>
          </a-alert>

          <a-spin v-else :spinning="loading">
            <a-empty v-if="!list.length" :description="loading ? '正在读取队列…' : emptyText">
              <a-typography-text v-if="!loading" type="secondary">
                切换左侧页签查看其他状态，或稍后刷新。
              </a-typography-text>
            </a-empty>

            <a-list v-else :data-source="list" :split="true" class="queue-list">
              <template #renderItem="{ item: order }">
                <a-list-item
                  class="queue-item"
                  role="button"
                  tabindex="0"
                  :aria-current="String(order.id) === String(selectedId) ? 'true' : undefined"
                  @click="selectOrder(order)"
                  @keydown.enter.prevent="selectOrder(order)"
                  @keydown.space.prevent="selectOrder(order)"
                >
                  <div class="queue-top">
                    <a-space :size="8" wrap>
                      <a-tag :color="statusColor[order.status] || 'default'">
                        {{ statusLabel[order.status] || order.status }}
                      </a-tag>
                      <a-tag v-if="restOf(order)" :color="restOf(order).urgent ? 'error' : 'default'">
                        {{ restOf(order).text }}
                      </a-tag>
                      <a-tag v-if="String(order.id) === String(selectedId)" color="processing">当前</a-tag>
                    </a-space>
                  </div>
                  <div class="queue-patient">{{ order.patientName || `患者 ${order.patientId}` }}</div>
                  <a-typography-text type="secondary" class="queue-order-no mono">
                    订单 {{ order.orderNo }}
                  </a-typography-text>
                  <a-typography-paragraph
                    type="secondary"
                    :ellipsis="{ rows: 2 }"
                    class="queue-illness"
                    :content="order.illnessDescription || '患者未填写病情描述'"
                  />
                  <div class="queue-foot">
                    <a-typography-text type="secondary">问诊费</a-typography-text>
                    <a-typography-text strong>¥{{ order.consultationFee }}</a-typography-text>
                  </div>
                </a-list-item>
              </template>
            </a-list>
          </a-spin>
        </a-card>
      </a-col>

      <!-- 右栏：订单详情、病情与聊天 -->
      <a-col :xs="24" :lg="15" :xl="16">
        <a-card :bordered="false" class="detail-card">
          <a-empty v-if="!selected" description="从左边选一个订单">
            <a-typography-text type="secondary">
              选中订单后，这里会显示患者信息、聊天记录和可执行的操作。
            </a-typography-text>
          </a-empty>

          <template v-else>
            <div class="detail-head">
              <div>
                <a-space :size="8" wrap>
                  <a-tag :color="statusColor[selected.status] || 'default'">
                    {{ statusLabel[selected.status] || selected.status }}
                  </a-tag>
                  <a-tag v-if="restOf(selected)" :color="restOf(selected).urgent ? 'error' : 'default'">
                    {{ restOf(selected).text }}
                  </a-tag>
                </a-space>
                <a-typography-title :level="4" class="detail-title">
                  {{ selected.patientName || `患者 ${selected.patientId}` }}
                </a-typography-title>
                <a-typography-text type="secondary" class="mono detail-order-no">
                  订单 {{ selected.orderNo }}
                </a-typography-text>
                <a-typography-text type="secondary" class="detail-meta">
                  下单 {{ timeOf(selected.createdAt) }} · 支付 {{ timeOf(selected.paidAt) }} · 接诊 {{ timeOf(selected.acceptedAt) }}
                </a-typography-text>
              </div>

              <a-space wrap>
                <template v-if="selected.status === 'PENDING_ACCEPT'">
                  <a-popconfirm
                    title="确认接诊该订单？"
                    ok-text="接诊"
                    cancel-text="取消"
                    :disabled="Boolean(busy)"
                    @confirm="act('accept')"
                  >
                    <a-button type="primary" :loading="busy === 'accept'" :disabled="Boolean(busy)">接诊</a-button>
                  </a-popconfirm>
                  <a-button danger :disabled="Boolean(busy)" @click="openRefuse">拒诊</a-button>
                </template>

                <template v-else-if="selected.status === 'IN_CONSULTATION'">
                  <a-button :disabled="Boolean(busy)" @click="openPrescription">
                    <template #icon><FileTextOutlined /></template>
                    {{ prescriptions.length ? '处方管理' : '开处方' }}
                  </a-button>
                  <a-tooltip :title="endHint(false)">
                    <span>
                      <a-button
                        type="primary"
                        :disabled="Boolean(busy) || !canEndWithPrescription"
                        @click="confirmEnd(false)"
                      >
                        有处方结束
                      </a-button>
                    </span>
                  </a-tooltip>
                  <a-tooltip :title="endHint(true)">
                    <span>
                      <a-button
                        danger
                        :disabled="Boolean(busy) || !canEndWithoutPrescription"
                        @click="confirmEnd(true)"
                      >
                        无处方结束
                      </a-button>
                    </span>
                  </a-tooltip>
                </template>
              </a-space>
            </div>

            <!-- 处方状态：驳回要改、通过待核销、核销完可以结束，医生不用再去猜 -->
            <a-alert
              v-if="prescriptionAlert"
              :type="prescriptionAlert.type"
              show-icon
              :message="prescriptionAlert.message"
              :description="prescriptionAlert.description"
              class="detail-alert"
            >
              <template #action>
                <a-button size="small" @click="openPrescriptionById(prescriptionAlert.prescriptionId)">
                  {{ ['edit', 'rejected'].includes(prescriptionAlert.action) ? '去修改' : '查看处方' }}
                </a-button>
              </template>
            </a-alert>

            <div v-if="prescriptions.length" class="rx-strip">
              <a-typography-text type="secondary" class="rx-strip-label">
                本次问诊处方（{{ prescriptions.length }}）
              </a-typography-text>
              <a-space :size="[6, 6]" wrap>
                <a-tag
                  v-for="rx in prescriptions"
                  :key="String(rx.id)"
                  :color="RX_STATUS_COLOR[rx.status] || 'default'"
                  class="rx-tag"
                  @click="openPrescriptionById(rx.id)"
                >
                  {{ RX_STATUS_LABEL[rx.status] || rx.status }}
                  <span class="rx-tag-time">{{ timeOf(rx.updatedAt) }}</span>
                </a-tag>
              </a-space>
            </div>

            <a-alert v-if="actionError" type="error" show-icon :message="actionError" class="detail-alert" />

            <a-tabs v-model:active-key="panel" class="detail-tabs">
              <a-tab-pane key="patient" tab="患者与病情">
                <div class="panel">
                  <a-descriptions :column="{ xs: 1, sm: 2 }" size="small" bordered>
                    <a-descriptions-item label="患者">
                      {{ selected.patientName || `ID ${selected.patientId}` }}
                    </a-descriptions-item>
                    <a-descriptions-item label="问诊费">¥{{ selected.consultationFee }}</a-descriptions-item>
                    <a-descriptions-item label="状态版本">
                      <span class="mono">v{{ selected.version }}</span>
                    </a-descriptions-item>
                    <a-descriptions-item label="完成时间">{{ timeOf(selected.completedAt) }}</a-descriptions-item>
                  </a-descriptions>

                  <a-typography-title :level="5" class="section-title">病情描述</a-typography-title>
                  <a-typography-paragraph class="illness">
                    {{ selected.illnessDescription || '患者未填写病情描述' }}
                  </a-typography-paragraph>

                  <a-typography-title :level="5" class="section-title">订单状态</a-typography-title>
                  <a-timeline>
                    <a-timeline-item
                      v-for="step in timeline"
                      :key="step.key"
                      :color="step.done ? 'blue' : 'gray'"
                    >
                      {{ step.label }}
                      <a-typography-text type="secondary" class="timeline-time">{{ step.time }}</a-typography-text>
                    </a-timeline-item>
                  </a-timeline>
                </div>
              </a-tab-pane>

              <a-tab-pane key="chat" tab="聊天">
                <div class="chat-pane">
                  <a-spin :spinning="chatLoading">
                    <div class="chat-body">
                      <a-empty v-if="!chatLoading && !messages.length" description="还没有消息，先在下面说一句。" />
                      <div
                        v-for="msg in messages"
                        :key="String(msg.id)"
                        class="chat-message"
                        :class="{ mine: String(msg.senderId) === String(auth.user?.id) }"
                      >
                        <ChatImage
                          v-if="msg.messageType === 'IMAGE'"
                          :order-id="selected.id"
                          :file-name="msg.imagePath"
                        />
                        <div v-else class="chat-bubble">{{ msg.content }}</div>
                        <div class="chat-meta">{{ timeOf(msg.sentAt) }}</div>
                      </div>
                    </div>
                  </a-spin>

                  <div class="composer">
                    <a-textarea
                      v-model:value="chatInput"
                      :rows="2"
                      placeholder="输入消息，Ctrl+Enter 发送"
                      aria-label="输入问诊消息"
                      @keyup.ctrl.enter="send"
                    />
                    <div class="composer-actions">
                      <a-upload
                        :show-upload-list="false"
                        accept="image/png,image/jpeg,image/webp"
                        :before-upload="onPickImage"
                        :disabled="uploading"
                      >
                        <a-button :loading="uploading" :disabled="uploading">图片</a-button>
                      </a-upload>
                      <a-button type="primary" :disabled="!chatInput.trim()" @click="send">发送</a-button>
                    </div>
                  </div>
                </div>
              </a-tab-pane>
            </a-tabs>
          </template>
        </a-card>
      </a-col>
    </a-row>

    <!-- 拒诊理由：至少 5 个字，成功后订单关闭 -->
    <a-modal
      v-model:open="showRefuse"
      title="拒诊订单"
      ok-text="确认拒诊"
      cancel-text="取消"
      :confirm-loading="busy === 'refuse'"
      :ok-button-props="{ danger: true, disabled: refuseReason.trim().length < 5 }"
      @ok="act('refuse')"
    >
      <a-alert
        type="warning"
        show-icon
        message="拒诊后订单会关闭并原路退款，理由会记录在订单里展示给患者。"
        class="refuse-alert"
      />
      <a-form layout="vertical">
        <a-form-item
          label="拒诊理由"
          :validate-status="refuseReason.trim().length >= 5 ? 'success' : undefined"
          :help="refuseReason.trim().length >= 5 ? '' : '至少 5 个字，会记录到订单'"
        >
          <a-textarea
            v-model:value="refuseReason"
            :rows="3"
            placeholder="如：当前不在可接诊范围，建议改约对应专科门诊"
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
/* =========================================================================
 * 整屏工作台：高度锁在视口内，左右两栏各自内部滚动，聊天输入框永远可见。
 * 之前用 100vh - 340px 的固定聊天高度，窗口变矮/缩放后会把输入框顶出屏幕，
 * 滑动到底部也看不全，这里改为 flex 分配剩余高度。
 * ========================================================================= */
.workbench {
  height: calc(100vh - 112px);
  min-height: 560px;
  overflow: hidden;
}

.workbench > .page-head {
  flex: none;
}

.workbench :deep(.ant-row) {
  flex: 1;
  min-height: 0;
}

.workbench :deep(.ant-col) {
  height: 100%;
}

.queue-card,
.detail-card {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.queue-card :deep(.ant-card-body),
.detail-card :deep(.ant-card-body) {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.queue-card :deep(.ant-tabs) {
  flex: none;
}

.queue-card :deep(.ant-tabs-content-holder) {
  display: none;
}

.queue-card :deep(.ant-spin-nested-loading),
.queue-card :deep(.ant-spin-container) {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.queue-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-right: 4px;
}

.detail-tabs {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.detail-tabs :deep(.ant-tabs-nav) {
  flex: none;
}

.detail-tabs :deep(.ant-tabs-content-holder) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.detail-tabs :deep(.ant-tabs-content) {
  height: 100%;
}

.detail-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
  overflow: hidden;
}

.chat-pane {
  height: 100%;
  min-height: 0;
}

.chat-pane :deep(.ant-spin-nested-loading) {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.chat-pane :deep(.ant-spin-container) {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

/* 覆盖全局 .chat-body 的固定高度：只占聊天面板剩余空间，内部滚动。
 * min-height 必须为 0：空间不足时宁可让聊天区变矮，也不能把它撑出父容器
 * 压到输入框上（那正是“滑到底仍看不全”的根因之一）。 */
.chat-pane .chat-body {
  flex: 1;
  height: auto;
  min-height: 0;
}

.rx-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  padding: 8px 12px;
  border-radius: 8px;
  background: #fafafa;
}

.rx-strip-label {
  font-size: 12px;
}

.rx-tag {
  margin-inline-end: 0;
  cursor: pointer;
}

.rx-tag-time {
  margin-left: 6px;
  opacity: 0.7;
  font-size: 11px;
}

/* 矮屏优先保证聊天与输入框：收起处方标签条、压缩标题区，把高度让给消息区 */
@media (max-height: 860px) {
  .rx-strip {
    display: none;
  }

  .detail-title {
    margin: 4px 0 2px;
  }

  .detail-meta {
    display: none;
  }

  .chat-pane {
    gap: 8px;
  }
}

@media (max-width: 991px) {
  .workbench {
    height: auto;
    min-height: 0;
    overflow: visible;
  }

  .workbench :deep(.ant-col) {
    height: auto;
  }

  .queue-card,
  .detail-card {
    height: auto;
  }

  .queue-list {
    max-height: 420px;
  }

  .detail-tabs :deep(.ant-tabs-tabpane) {
    height: auto;
  }

  .chat-pane .chat-body {
    max-height: 60vh;
  }
}

.queue-alert {
  margin-bottom: 16px;
}

.refuse-alert {
  margin-bottom: 16px;
}

.queue-item {
  display: block;
  cursor: pointer;
}

.queue-item:focus-visible {
  outline: 2px solid currentColor;
  outline-offset: 2px;
}

.queue-top {
  margin-bottom: 4px;
}

.queue-patient {
  display: block;
  margin-top: 4px;
  color: var(--ink);
  font-size: 17px;
  font-weight: 800;
  line-height: 1.35;
}

.queue-order-no {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  opacity: 0.75;
}

.queue-illness {
  margin: 4px 0 0;
}

.queue-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 6px;
}

.detail-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.detail-title {
  margin: 8px 0 4px;
}

.detail-order-no {
  display: block;
  margin-bottom: 4px;
  font-size: 11px;
  opacity: 0.75;
}

.detail-meta {
  font-size: 12px;
}

.detail-alert {
  margin-top: 12px;
}

.detail-tabs {
  margin-top: 12px;
}

.panel {
  height: 100%;
  overflow-y: auto;
  padding-top: 4px;
  padding-right: 4px;
}

.section-title {
  margin: 20px 0 8px;
}

.illness {
  margin-bottom: 0;
  white-space: pre-wrap;
}

.timeline-time {
  margin-left: 8px;
  font-size: 12px;
}

.chat-pane {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.composer {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.composer-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
