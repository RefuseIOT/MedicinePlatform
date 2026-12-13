<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { FileTextOutlined, ReloadOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { messageApi, orderApi, prescriptionApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import { useConversation } from '@/services/useConversation'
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
const chat = useConversation(messageApi)
const { viewport, messages, loading: chatLoading, text: chatInput, draft } = chat
const page = ref(1)
const pageSize = 20
let queueRequest = 0
let statusOrder = null
const refuseReason = ref('')
const showRefuse = ref(false)
const showEnd = ref(false)
const endChoice = ref('prescription')
const now = ref(Date.now())
const prescriptions = ref([])
const completion = ref(null)
const completionError = ref('')
let completionRequest = 0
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
const counts = ref({})
const list = orders
const tabLabel = computed(() => TABS.find((t) => t.key === tab.value)?.label || '')
const emptyText = computed(() => `没有处于「${tabLabel.value}」的订单`)

/* ---------------------------- 本次问诊的处方状态 ---------------------------- */

const usablePrescription = computed(() => completion.value?.usablePrescription ?? null)
const blockers = computed(() => completion.value?.blockingPrescriptions ?? [])
const canEndWithPrescription = computed(
  () => Boolean(usablePrescription.value) && !blockers.value.length,
)
const canEndWithoutPrescription = computed(
  () => Boolean(completion.value) && !usablePrescription.value && !blockers.value.length,
)
const canEnd = computed(
  () => canEndWithPrescription.value || canEndWithoutPrescription.value,
)
const endHint = computed(() => {
  if (completionError.value) return completionError.value
  if (!completion.value) return '正在核对本次问诊的处方状态'
  if (blockers.value.length) return '请先处理下方未决处方'
  if (!canEnd.value) return '当前问诊没有可用的结束条件'
  return ''
})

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

async function load(preferNonEmpty = false) {
  const request = ++queueRequest
  const status = tab.value
  loading.value = true
  error.value = ''
  try {
    const results = await Promise.all(TABS.map(t => orderApi.doctorList({
      status: t.key, page: t.key === status ? page.value : 1, size: t.key === status ? pageSize : 1,
    })))
    if (request !== queueRequest) return
    counts.value = Object.fromEntries(TABS.map((t, i) => [t.key, Number(results[i].total)]))
    const data = results[TABS.findIndex(t => t.key === status)]
    if (preferNonEmpty === true && !Number(data.total)) {
      const first = TABS.find(t => counts.value[t.key])
      if (first) { tab.value = first.key; return }
    }
    const last = Math.max(1, Math.ceil(Number(data.total) / pageSize))
    if (page.value > last) { page.value = last; return load() }
    orders.value = data.items
    if (!orders.value.some(o => o.id === selectedId.value)) selectedId.value = orders.value[0]?.id ?? null
  } catch (e) {
    if (request === queueRequest) error.value = e.message
  } finally {
    if (request === queueRequest) loading.value = false
  }
}

function changePage(next) {
  page.value = next
  load()
}

/** 最近处方用于展示；结束条件始终由服务端核对整单。 */
async function loadPrescriptions() {
  const order = selected.value
  const request = ++completionRequest
  if (!order || !['IN_CONSULTATION', 'COMPLETED'].includes(order.status)) {
    prescriptions.value = []
    completion.value = null
    return
  }
  const [recent, status] = await Promise.allSettled([
    prescriptionApi.listMine({ orderId: order.id, page: 1, size: 20 }),
    orderApi.prescriptionCompletionStatus(order.id),
  ])
  if (request !== completionRequest || String(selected.value?.id) !== String(order.id)) return
  if (recent.status === 'fulfilled') prescriptions.value = recent.value?.items || []
  completion.value = status.status === 'fulfilled' ? status.value : null
  completionError.value = completion.value ? '' : '处方状态加载失败，正在重试'
}

async function pollPrescriptions() {
  if (document.visibilityState === 'hidden') return
  if (!selected.value || selected.value.status !== 'IN_CONSULTATION') return
  await loadPrescriptions()
}

/** 3 秒轮询当前会话，医生端不需要手动刷新才能看到患者新消息。 */
async function pollChat() {
  if (panel.value !== 'chat' || document.visibilityState === 'hidden') return
  chat.poll()
  const order = selected.value
  if (!order || order.status === 'COMPLETED' || statusOrder === order.id) return
  statusOrder = order.id
  try {
    const latest = await orderApi.detail(order.id)
    if (selected.value === order && latest.status !== order.status) await load()
  } catch {
    // Retry with the next poll while preserving the current draft.
  } finally {
    if (statusOrder === order.id) statusOrder = null
  }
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
    const destination = action === 'accept' ? 'IN_CONSULTATION' : action === 'end' ? 'COMPLETED' : tab.value
    if (destination !== tab.value) tab.value = destination
    else await load()
  } catch (e) {
    actionError.value = e.message
    message.error(e.message)
    if (action === 'end') await loadPrescriptions()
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

/** 结束问诊不可逆：在一个弹窗里选择“带处方结束”或“无需处方结束”。 */
function openEnd() {
  if (!canEnd.value) return
  endChoice.value = canEndWithPrescription.value ? 'prescription' : 'none'
  showEnd.value = true
}

async function submitEnd() {
  const noPrescription = endChoice.value === 'none'
  if (noPrescription ? !canEndWithoutPrescription.value : !canEndWithPrescription.value) return
  await act('end', { noPrescription })
  showEnd.value = false
}

watch(tab, () => {
  orders.value = []
  selectedId.value = null
  changePage(1)
})
watch(selectedId, (id) => {
  actionError.value = ''; showRefuse.value = false
  prescriptions.value = []
  completion.value = null
  completionError.value = ''
  loadPrescriptions()
  chat.open(panel.value === 'chat' ? id : null)
})
watch(panel, value => chat.open(value === 'chat' ? selectedId.value : null))

onMounted(() => {
  load(true)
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
            message="暂时无法加载订单"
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
            <a-pagination v-if="counts[tab] > pageSize" size="small" :current="page"
              :page-size="pageSize" :total="counts[tab]" :show-size-changer="false" @change="changePage" />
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
                  <a-tooltip :title="endHint">
                    <span>
                      <a-button
                        type="primary"
                        :disabled="Boolean(busy) || !canEnd"
                        @click="openEnd"
                      >
                        结束问诊
                      </a-button>
                    </span>
                  </a-tooltip>
                </template>
              </a-space>
            </div>

            <a-alert
              v-if="selected.status === 'IN_CONSULTATION' && blockers.length"
              type="warning"
              show-icon
              message="请先处理未决处方，再结束问诊"
              class="detail-alert"
            >
              <template #description>
                <ul class="rx-blockers">
                  <li v-for="rx in blockers" :key="rx.id">
                    <a-button type="link" size="small" @click="openPrescriptionById(rx.id)">
                      {{ RX_STATUS_LABEL[rx.status] }} · {{ rx.status === 'PENDING_REVIEW' ? '查看或撤回' : '修改或作废' }}
                    </a-button>
                    <span v-if="rx.rejectReason">{{ rx.rejectReason }}</span>
                  </li>
                </ul>
              </template>
            </a-alert>
            <a-alert
              v-else-if="usablePrescription"
              :type="usablePrescription.status === 'DISPENSED' ? 'success' : 'info'"
              show-icon
              :message="usablePrescription.status === 'DISPENSED' ? '处方已核销' : '处方已通过审核，待核销'"
              class="detail-alert"
            >
              <template #action>
                <a-button size="small" @click="openPrescriptionById(usablePrescription.id)">查看处方</a-button>
              </template>
            </a-alert>

            <div v-if="prescriptions.length" class="rx-strip">
              <a-typography-text type="secondary" class="rx-strip-label">
                本次问诊最近处方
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
                  <a-alert v-if="chat.pollError.value" type="warning" :message="chat.pollError.value">
                    <template #action><a-button size="small" @click="chat.poll">重试</a-button></template>
                  </a-alert>
                  <a-spin :spinning="chatLoading">
                    <a-alert v-if="chat.error.value || chat.pageError.value" type="error" show-icon
                      :message="chat.error.value || chat.pageError.value">
                      <template #action><a-button @click="chat.open(selected.id)">重试</a-button></template>
                    </a-alert>
                    <div ref="viewport" class="chat-body">
                      <a-button v-if="chat.hasMore.value" :loading="chat.loadingMore.value" @click="chat.older">加载更早的消息</a-button>
                      <a-empty v-if="!chatLoading && !messages.length" description="暂无消息" />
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

                  <div v-if="selected.status === 'IN_CONSULTATION'" class="composer">
                    <a-textarea
                      v-model:value="chatInput"
                      :rows="2" :maxlength="1000" show-count
                      placeholder="输入消息，Ctrl+Enter 发送"
                      aria-label="输入问诊消息"
                      @keyup.ctrl.enter="chat.send()"
                    />
                    <a-alert v-if="draft?.error" type="error" show-icon :message="draft.error">
                      <template #action>
                        <a-button v-if="draft.failed" size="small" :disabled="selected.status !== 'IN_CONSULTATION' || Boolean(draft?.busy)" @click="chat.retry">重试</a-button>
                      </template>
                    </a-alert>
                    <div class="composer-actions">
                      <a-upload
                        :show-upload-list="false"
                        accept="image/png,image/jpeg,image/webp"
                        :before-upload="chat.send"
                        :disabled="Boolean(draft?.busy)"
                      >
                        <a-button :loading="draft?.busy === 'image'" :disabled="Boolean(draft?.busy)">图片</a-button>
                      </a-upload>
                      <a-button type="primary" aria-label="发送" :disabled="Boolean(draft?.busy) || !chatInput.trim()" @click="chat.send()">发送</a-button>
                    </div>
                  </div>
                  <a-typography-text v-else type="secondary">
                    {{ selected.status === 'PENDING_ACCEPT' ? '接诊后可以发送消息' : '会话已结束，历史消息可查看' }}
                  </a-typography-text>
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

    <!-- 结束问诊：把“有处方结束 / 无处方结束”合并为一个临床结论选择 -->
    <a-modal
      v-model:open="showEnd"
      title="结束问诊"
      ok-text="确认结束"
      cancel-text="取消"
      :confirm-loading="busy === 'end'"
      :ok-button-props="{ danger: endChoice === 'none' }"
      @ok="submitEnd"
    >
      <a-alert
        type="warning"
        show-icon
        message="结束问诊后会话将变为只读，且不可恢复。"
        class="refuse-alert"
      />
      <a-alert
        v-if="usablePrescription"
        :type="usablePrescription.status === 'DISPENSED' ? 'success' : 'info'"
        show-icon
        :message="usablePrescription.status === 'DISPENSED' ? '本次问诊已有已核销处方' : '本次问诊已有待核销处方'"
        class="end-option-alert"
      />
      <a-radio-group v-model:value="endChoice" class="end-options">
        <a-radio value="prescription" :disabled="!canEndWithPrescription" class="end-option">
          <span class="end-option-title">使用当前处方结束</span>
          <span class="end-option-desc">
            处方已通过药师审核；结束问诊后患者仍可查看电子处方。
          </span>
        </a-radio>
        <a-radio value="none" :disabled="!canEndWithoutPrescription" class="end-option">
          <span class="end-option-title">本次无需处方结束</span>
          <span class="end-option-desc">
            医生确认本次问诊不需要用药；已有可用处方时不能选择。
          </span>
        </a-radio>
      </a-radio-group>
    </a-modal>
  </div>
</template>

<style scoped>
.rx-blockers {
  max-height: 7rem;
  margin: 0;
  padding-left: 1rem;
  overflow: auto;
}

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

.end-option-alert {
  margin: 10px 0;
}

.end-options {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 14px;
}

.end-option {
  display: flex;
  align-items: flex-start;
  width: 100%;
  padding: 12px;
  border: 1px solid #e8ebf3;
  border-radius: 10px;
}

.end-option-title {
  display: block;
  color: #1f2d4d;
  font-weight: 600;
}

.end-option-desc {
  display: block;
  margin-top: 2px;
  color: #65728b;
  font-size: 12px;
  line-height: 1.5;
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
  font-size: 12px;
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
  font-size: 12px;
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
  font-size: 12px;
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
