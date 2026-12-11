<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { messageApi, orderApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import ChatImage from '@/components/ChatImage.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const orders = ref([])
const selectedId = ref(String(route.params.orderId || ''))
const messages = ref([])
const loadingOrders = ref(true)
const loading = ref(false)
const error = ref('')
const PAGE_SIZE = 100
const nextPage = ref(1)
const hasMore = ref(false)
const loadingMore = ref(false)
const pageError = ref('')
let conversationVersion = 0
const text = ref('')
const sending = ref(false)
const sendError = ref('')
const failedText = ref('')
const uploading = ref(false)
let pollTimer = null

const STATUS_LABEL = {
  PENDING_PAYMENT: '待支付',
  PENDING_ACCEPT: '待接诊',
  IN_CONSULTATION: '问诊中',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}
const STATUS_COLOR = {
  PENDING_PAYMENT: 'orange',
  PENDING_ACCEPT: 'gold',
  IN_CONSULTATION: 'blue',
  COMPLETED: 'green',
  CANCELLED: 'red',
}

const selected = computed(() => orders.value.find((item) => String(item.id) === selectedId.value))
const sortedMessages = computed(() =>
  [...messages.value].sort((a, b) => {
    const time = String(a.sentAt).localeCompare(String(b.sentAt))
    return time || String(a.id).localeCompare(String(b.id), undefined, { numeric: true })
  }),
)
const canSend = computed(() => {
  const status = selected.value?.status
  if (!status) return false
  if (auth.user.role === 'PATIENT') {
    return ['PENDING_PAYMENT', 'PENDING_ACCEPT', 'IN_CONSULTATION'].includes(status)
  }
  return ['PENDING_ACCEPT', 'IN_CONSULTATION'].includes(status)
})
const counterpartLabel = computed(() =>
  auth.user.role === 'PATIENT'
    ? (selected.value?.doctorName || `医生 ID ${selected.value?.doctorId || '-'}`)
    : (selected.value?.patientName || `患者 ID ${selected.value?.patientId || '-'}`),
)

function counterpartOf(order) {
  return auth.user.role === 'PATIENT'
    ? (order.doctorName || `医生 ${order.doctorId}`)
    : (order.patientName || `患者 ${order.patientId}`)
}

function statusLabel(value) {
  return STATUS_LABEL[value] || value
}

function statusColor(value) {
  return STATUS_COLOR[value] || 'default'
}

function shortTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : '—'
}

function isMine(message) {
  return String(message.senderId) === String(auth.user.id)
}

function errorTitle(e) {
  if (e.status === 403) return '无权访问此问诊'
  if (e.status === 404) return '消息接口不可用或订单不存在'
  return '消息接口暂不可用'
}

async function loadOrders() {
  loadingOrders.value = true
  error.value = ''
  try {
    const data = await orderApi.listMine({ page: 1, size: 100 })
    orders.value = data?.items || []
    if (!selectedId.value) {
      selectedId.value = String(
        orders.value.find((item) => item.status === 'IN_CONSULTATION')?.id || '',
      )
    }
    if (selectedId.value) await choose(selectedId.value)
  } catch (e) {
    error.value = e.message
  } finally {
    loadingOrders.value = false
  }
}

async function choose(id) {
  const version = ++conversationVersion
  const orderId = String(id)
  selectedId.value = orderId
  messages.value = []
  nextPage.value = 1
  hasMore.value = false
  loadingMore.value = false
  pageError.value = ''
  error.value = ''
  sendError.value = ''
  failedText.value = ''
  text.value = ''
  sending.value = false
  uploading.value = false
  loading.value = true
  try {
    await router.replace({ params: { orderId } })
    if (version === conversationVersion) await loadMessagePage()
  } finally {
    if (version === conversationVersion) loading.value = false
  }
}

async function loadMessagePage() {
  if (loadingMore.value || (nextPage.value > 1 && !hasMore.value)) return
  const version = conversationVersion
  const page = nextPage.value
  loadingMore.value = true
  pageError.value = ''
  try {
    const data = await messageApi.list(selectedId.value, { page, size: PAGE_SIZE })
    if (version !== conversationVersion) return
    const merged = new Map(messages.value.map((message) => [String(message.id), message]))
    for (const message of data.items) merged.set(String(message.id), message)
    messages.value = [...merged.values()]
    nextPage.value = data.page + 1
    hasMore.value = data.page * data.size < data.total
  } catch (e) {
    if (version !== conversationVersion) return
    const message = `${errorTitle(e)}：${e.message}`
    if (page === 1) error.value = message
    else pageError.value = message
  } finally {
    if (version === conversationVersion) loadingMore.value = false
  }
}

async function send(content = text.value) {
  if (!canSend.value || sending.value || loading.value || error.value) return
  const value = content.trim()
  if (!value || value.length > 2000) return (sendError.value = '文字消息需要 1–2000 字')
  const version = conversationVersion
  sending.value = true
  sendError.value = ''
  failedText.value = ''
  try {
    const message = await messageApi.sendText(selectedId.value, value)
    if (version !== conversationVersion) return
    if (!messages.value.some((item) => String(item.id) === String(message.id))) {
      messages.value.push(message)
    }
    text.value = ''
  } catch (e) {
    if (version !== conversationVersion) return
    sendError.value = e.status === 403 ? `无权发送：${e.message}` : `发送失败：${e.message}`
    failedText.value = value
  } finally {
    if (version === conversationVersion) sending.value = false
  }
}

/** 上传图片 → 发送 IMAGE 消息 → 直接插到当前会话。before-upload 返回 false，上传由业务接口完成。 */
async function onPickImage(file) {
  if (!file || !canSend.value) return false
  const version = conversationVersion
  uploading.value = true
  sendError.value = ''
  try {
    const result = await messageApi.uploadImage(selectedId.value, file)
    const message = await messageApi.sendImage(selectedId.value, result.imagePath)
    if (
      version === conversationVersion &&
      !messages.value.some((item) => String(item.id) === String(message.id))
    ) {
      messages.value.push(message)
    }
  } catch (e) {
    if (version === conversationVersion) sendError.value = `图片发送失败：${e.message}`
  } finally {
    if (version === conversationVersion) uploading.value = false
  }
  return false
}

/** 3 秒轮询最新消息：满足 NFR-04「消息发送后 3 秒内对方可见」。 */
async function pollLatest() {
  if (document.visibilityState === 'hidden' || !selectedId.value || loading.value) return
  if (!canSend.value) return
  const version = conversationVersion
  try {
    const first = await messageApi.list(selectedId.value, { page: 1, size: PAGE_SIZE })
    if (version !== conversationVersion) return
    let latest = first
    const total = Number(first.total || 0)
    if (total > PAGE_SIZE) {
      latest = await messageApi.list(selectedId.value, { page: Math.ceil(total / PAGE_SIZE), size: PAGE_SIZE })
    }
    if (version !== conversationVersion) return
    const merged = new Map(messages.value.map((message) => [String(message.id), message]))
    for (const message of latest.items || []) merged.set(String(message.id), message)
    messages.value = [...merged.values()]
  } catch {
    // 轮询失败不打断当前会话，下一轮或手动刷新继续。
  }
}

onMounted(async () => {
  await loadOrders()
  pollTimer = window.setInterval(pollLatest, 3000)
})
onUnmounted(() => {
  if (pollTimer) window.clearInterval(pollTimer)
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <a-space direction="vertical" :size="4" align="start">
        <a-tag color="green">真实接口联调</a-tag>
        <h1 class="page-title">图文在线问诊</h1>
        <p class="page-sub">消息按发送时间和 ID 稳定升序展示；当前不提供虚假未读数。</p>
      </a-space>
    </div>

    <a-card v-if="loadingOrders" :bordered="false">
      <a-typography-text type="secondary">正在加载问诊订单…</a-typography-text>
      <a-skeleton active :paragraph="{ rows: 8 }" class="loading-skeleton" />
    </a-card>

    <a-card v-else-if="!orders.length" :bordered="false">
      <a-alert
        v-if="error"
        type="error"
        show-icon
        message="加载问诊订单失败"
        :description="error"
      >
        <template #action>
          <a-button size="small" @click="loadOrders">重新加载</a-button>
        </template>
      </a-alert>
      <a-empty v-else description="暂无可查看的问诊">
        <a-space direction="vertical" :size="12" align="center">
          <a-typography-text type="secondary">
            患者只能查看自己的订单，医生只能查看分配给自己的订单。
          </a-typography-text>
          <a-button @click="loadOrders">刷新</a-button>
        </a-space>
      </a-empty>
    </a-card>

    <a-row v-else :gutter="[16, 16]">
      <a-col :xs="24" :lg="7" :xl="6">
        <a-card title="问诊订单" :bordered="false">
          <template #extra>
            <a-tag>{{ orders.length }} 个</a-tag>
          </template>
          <a-list :data-source="orders" :split="true" class="order-list">
            <template #renderItem="{ item }">
              <a-list-item>
                <a-button type="text" block class="order-link" @click="choose(item.id)">
                  <span class="order-body">
                    <span class="order-line">
                      <a-typography-text strong>{{ counterpartOf(item) }}</a-typography-text>
                      <a-tag :color="statusColor(item.status)">{{ statusLabel(item.status) }}</a-tag>
                    </span>
                    <span class="order-no-small mono">{{ item.orderNo }}</span>
                    <span class="order-desc">{{ item.illnessDescription || '暂无病情描述' }}</span>
                    <span class="order-time muted mono">{{ shortTime(item.createdAt) }}</span>
                    <span v-if="String(item.id) === selectedId" class="order-current">
                      <a-tag color="blue">当前会话</a-tag>
                    </span>
                  </span>
                </a-button>
              </a-list-item>
            </template>
          </a-list>
        </a-card>
      </a-col>

      <a-col :xs="24" :lg="17" :xl="18">
        <a-card v-if="selected" :bordered="false" class="chat-card">
          <template #title>
            <div class="chat-title">
              <span class="chat-counterpart">{{ counterpartLabel }}</span>
              <small class="mono order-no-small">订单 {{ selected.orderNo }}</small>
              <a-typography-text type="secondary">
                {{ auth.user.name }} · {{ selected.patientName || '患者' }} / {{ selected.doctorName || '医生' }}
              </a-typography-text>
            </div>
          </template>
          <template #extra>
            <a-tag :color="canSend ? 'green' : 'default'">{{ statusLabel(selected.status) }}</a-tag>
          </template>

          <div class="chat-inner">
            <a-descriptions size="small" :column="1" class="case-summary">
              <a-descriptions-item label="病情描述">
                {{ selected.illnessDescription || '暂无病情描述' }}
              </a-descriptions-item>
              <a-descriptions-item label="订单信息">
                患者 {{ selected.patientName || `ID ${selected.patientId}` }} ·
                医生 {{ selected.doctorName || `ID ${selected.doctorId}` }}
                <span class="mono order-id-small"> · 订单 ID {{ selected.id }}</span>
              </a-descriptions-item>
            </a-descriptions>

            <a-alert v-if="error" type="error" show-icon :message="error">
              <template #action>
                <a-button size="small" @click="choose(selectedId)">重试</a-button>
              </template>
            </a-alert>

            <div v-else-if="loading" class="chat-loading">
              <a-spin tip="正在加载消息…">
                <div class="chat-loading-body" />
              </a-spin>
            </div>

            <div v-else class="chat-body">
              <a-empty
                v-if="!sortedMessages.length"
                description="暂无消息，可以发送第一条文字消息。"
              />
              <div
                v-for="message in sortedMessages"
                :key="String(message.id)"
                class="chat-message"
                :class="{ mine: isMine(message) }"
              >
                <div class="chat-meta">
                  {{ isMine(message) ? '我' : counterpartLabel }} · {{ message.sentAt }}
                </div>
                <div v-if="message.messageType === 'TEXT'" class="chat-bubble">
                  {{ message.content }}
                </div>
                <ChatImage
                  v-else-if="message.messageType === 'IMAGE'"
                  :order-id="selected.id"
                  :file-name="message.imagePath"
                />
                <div v-else class="chat-bubble">{{ message.content }}</div>
              </div>

              <div v-if="hasMore" class="load-more">
                <a-alert
                  v-if="pageError"
                  type="error"
                  show-icon
                  :message="pageError"
                  class="load-alert"
                />
                <a-button block :loading="loadingMore" @click="loadMessagePage">
                  {{ loadingMore ? '正在加载…' : pageError ? '重试加载' : '加载更多消息' }}
                </a-button>
              </div>
            </div>

            <div class="composer">
              <a-textarea
                v-model:value="text"
                aria-label="输入文字消息"
                :disabled="!canSend || sending"
                :maxlength="2000"
                :auto-size="{ minRows: 2, maxRows: 5 }"
                placeholder="输入文字消息（1–2000 字）"
                show-count
              />
              <div class="composer-actions">
                <a-upload
                  :show-upload-list="false"
                  accept="image/png,image/jpeg,image/webp"
                  :before-upload="onPickImage"
                  :disabled="!canSend || uploading"
                >
                  <a-button :disabled="!canSend || uploading" :loading="uploading">
                    {{ uploading ? '上传中…' : '发送图片' }}
                  </a-button>
                </a-upload>
                <a-button
                  type="primary"
                  :disabled="!canSend || sending || !text.trim()"
                  :loading="sending"
                  @click="send()"
                >
                  {{ sending ? '发送中…' : '发送' }}
                </a-button>
              </div>
              <a-typography-text v-if="!canSend" type="secondary">
                问诊已完成或已取消后只读；患者下单后、医生接诊前也可以先发消息。
              </a-typography-text>
              <a-alert v-if="sendError" type="error" show-icon :message="sendError">
                <template #action>
                  <a-button v-if="failedText" size="small" @click="send(failedText)">重试</a-button>
                </template>
              </a-alert>
            </div>
          </div>
        </a-card>

        <a-card v-else :bordered="false">
          <a-empty description="请选择左侧的问诊" />
        </a-card>
      </a-col>
    </a-row>
  </div>
</template>

<style scoped>
.loading-skeleton {
  margin-top: 12px;
}

.order-list {
  max-height: calc(100vh - 320px);
  overflow-y: auto;
}

.order-link {
  height: auto;
  padding: 8px;
  text-align: left;
  white-space: normal;
}

.order-body {
  display: block;
  width: 100%;
  text-align: left;
}

.order-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.order-no-small {
  display: block;
  margin-top: 2px;
  color: var(--muted);
  font-size: 11px;
  opacity: 0.75;
}

.chat-counterpart {
  color: var(--ink);
  font-size: 17px;
  font-weight: 800;
}

.order-desc {
  display: block;
  margin-top: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.order-time {
  display: block;
  margin-top: 2px;
}

.order-current {
  display: block;
  margin-top: 4px;
}

.chat-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.order-id-small {
  color: var(--muted);
  font-size: 11px;
  opacity: 0.75;
}

.chat-inner {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.case-summary {
  margin-bottom: 0;
}

.chat-loading {
  display: grid;
  min-height: 320px;
  place-items: center;
}

.chat-loading-body {
  height: 200px;
}

.load-more {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.load-alert {
  margin-bottom: 0;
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