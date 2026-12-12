<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { messageApi, orderApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import { useConversation } from '@/services/useConversation'
import ChatImage from '@/components/ChatImage.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const orders = ref([])
const selectedId = ref(String(route.params.orderId || ''))
const chat = useConversation(messageApi)
const { viewport, messages: sortedMessages, loading, loadingMore, hasMore, pageError, draft, text } = chat
const loadingOrders = ref(true)
const showOrders = ref(false)
const orderPage = ref(1)
const orderTotal = ref(0)
const loadingNext = ref(false)
const listError = ref('')
const error = ref('')
let selectionVersion = 0
let refreshingStatus = null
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
const canSend = computed(() => selected.value?.status === 'IN_CONSULTATION')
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

async function loadOrders() {
  loadingOrders.value = true
  error.value = ''
  try {
    const data = await orderApi.listMine({ page: 1, size: 20 })
    orderPage.value = 1
    orderTotal.value = Number(data.total)
    orders.value = data?.items || []
    if (selectedId.value && !orders.value.some(row => String(row.id) === selectedId.value)) {
      orders.value.unshift(await orderApi.detail(selectedId.value))
    }
    if (!selectedId.value) {
      selectedId.value = String(
        orders.value.find((item) => item.status === 'IN_CONSULTATION')?.id || '',
      )
    }
    if (selectedId.value) await choose(selectedId.value)
  } catch (e) {
    orders.value = []
    error.value = e.message
  } finally {
    loadingOrders.value = false
  }
}

async function moreOrders() {
  if (loadingNext.value) return
  loadingNext.value = true
  listError.value = ''
  try {
    const data = await orderApi.listMine({ page: orderPage.value + 1, size: 20 })
    const all = new Map(orders.value.map(row => [String(row.id), row]))
    for (const row of data.items) all.set(String(row.id), row)
    orders.value = [...all.values()]
    orderPage.value = data.page
    orderTotal.value = Number(data.total)
  } catch (e) {
    listError.value = e.message
  } finally {
    loadingNext.value = false
  }
}

async function choose(id) {
  showOrders.value = false
  const version = ++selectionVersion
  selectedId.value = String(id)
  const pending = chat.open(id)
  await router.replace({ params: { orderId: id } })
  await pending
  if (version === selectionVersion) error.value = ''
}

async function pollLatest() {
  if (document.visibilityState === 'hidden' || !selected.value) return
  const id = selectedId.value
  chat.poll()
  if (refreshingStatus === id) return
  refreshingStatus = id
  const current = selected.value
  try {
    if (!['CANCELLED', 'COMPLETED'].includes(current.status)) {
      const order = await orderApi.detail(id)
      if (selectedId.value === id) Object.assign(current, order)
    }
  } catch {
    // Keep the last known status while the next refresh is pending.
  } finally {
    if (refreshingStatus === id) refreshingStatus = null
  }
}

onMounted(() => {
  loadOrders()
  pollTimer = window.setInterval(pollLatest, 3000)
})
onUnmounted(() => {
  if (pollTimer) window.clearInterval(pollTimer)
})
</script>

<template>
  <div class="page">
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
          <a-button @click="loadOrders">刷新</a-button>
        </a-space>
      </a-empty>
    </a-card>

    <div v-else class="workspace" :class="{ 'show-orders': showOrders || !selected }">
      <div class="orders-pane">
        <a-card title="问诊订单" :bordered="false">
          <template #extra>
            <a-button v-if="selected" class="mobile-switch" size="small" @click="showOrders = false">返回会话</a-button>
            <span class="order-count">{{ orderTotal }} 个</span>
          </template>
          <a-list :data-source="orders" :split="true" class="order-list">
            <template #renderItem="{ item }">
              <a-list-item>
                <a-button
                  type="text"
                  block
                  class="order-link"
                  :aria-current="String(item.id) === selectedId ? 'true' : undefined"
                  @click="choose(item.id)"
                >
                  <span class="order-body">
                    <span class="order-line">
                      <a-typography-text strong>{{ counterpartOf(item) }}</a-typography-text>
                      <a-tag :color="statusColor(item.status)">{{ statusLabel(item.status) }}</a-tag>
                    </span>
                    <span class="order-no-small mono">{{ item.orderNo }}</span>
                    <span class="order-desc">{{ item.illnessDescription || '暂无病情描述' }}</span>
                    <span class="order-time muted mono">{{ shortTime(item.createdAt) }}</span>
                  </span>
                </a-button>
              </a-list-item>
            </template>
          </a-list>
          <a-alert v-if="listError" type="error" :message="listError" />
          <a-button v-if="orderPage * 20 < orderTotal" block :loading="loadingNext" @click="moreOrders">
            {{ listError ? '重试' : '更多问诊' }}
          </a-button>
        </a-card>
      </div>

      <div class="chat-pane">
        <a-card v-if="selected" :bordered="false" class="chat-card">
          <template #title>
            <div class="chat-title">
              <span class="chat-counterpart">{{ counterpartLabel }}</span>
              <small class="mono order-no-small">订单 {{ selected.orderNo }}</small>
            </div>
          </template>
          <template #extra>
            <a-tag :color="statusColor(selected.status)">{{ statusLabel(selected.status) }}</a-tag>
            <a-button class="mobile-switch" size="small" @click="showOrders = true">切换问诊</a-button>
          </template>

          <div class="chat-inner">
            <div class="case-summary">病情描述：{{ selected.illnessDescription || '暂无病情描述' }}</div>

            <a-alert v-if="chat.error.value" type="error" show-icon :message="chat.error.value">
              <template #action>
                <a-button size="small" @click="choose(selectedId)">重试</a-button>
              </template>
            </a-alert>

            <div v-else-if="loading" class="chat-loading">
              <a-spin tip="正在加载消息…">
                <div class="chat-loading-body" />
              </a-spin>
            </div>

            <div v-else ref="viewport" class="chat-body">
              <div v-if="hasMore || pageError" class="load-more">
                <a-alert
                  v-if="pageError"
                  type="error"
                  show-icon
                  :message="pageError"
                  class="load-alert"
                />
                <a-button v-if="hasMore" block :loading="loadingMore" @click="chat.older">
                  {{ loadingMore ? '正在加载…' : pageError ? '重试加载' : '加载更早的消息' }}
                </a-button>
              </div>
              <a-empty
                v-if="!sortedMessages.length"
                description="暂无消息"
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
            </div>

            <a-alert v-if="chat.pollError.value" type="warning" :message="chat.pollError.value">
              <template #action><a-button size="small" @click="chat.poll">重试</a-button></template>
            </a-alert>
            <div v-if="canSend" class="composer">
              <a-textarea
                v-model:value="text"
                aria-label="输入文字消息"
                :maxlength="1000"
                :auto-size="{ minRows: 2, maxRows: 5 }"
                placeholder="输入文字消息（1–1000 字）"
                show-count
              />
              <div class="composer-actions">
                <a-upload
                  :show-upload-list="false"
                  accept="image/png,image/jpeg,image/webp"
                  :before-upload="chat.send"
                  :disabled="Boolean(draft?.busy)"
                >
                  <a-button :disabled="Boolean(draft?.busy)" :loading="draft?.busy === 'image'">
                    {{ draft?.busy === 'image' ? '上传中…' : '发送图片' }}
                  </a-button>
                </a-upload>
                <a-button
                  type="primary"
                  aria-label="发送"
                  :disabled="Boolean(draft?.busy) || !text.trim()"
                  :loading="draft?.busy === 'text'"
                  @click="chat.send()"
                >
                  {{ draft?.busy === 'text' ? '发送中…' : '发送' }}
                </a-button>
              </div>
              <a-alert v-if="draft?.error" type="error" show-icon :message="draft.error">
                <template #action>
                  <a-button v-if="draft.failed" size="small" :disabled="Boolean(draft?.busy)" @click="chat.retry">重试</a-button>
                </template>
              </a-alert>
            </div>
            <a-typography-text v-else type="secondary">
              {{ ['COMPLETED', 'CANCELLED'].includes(selected.status) ? '本次问诊已结束，可查看历史消息。' : '医生接诊后即可发送消息。' }}
            </a-typography-text>
          </div>
        </a-card>

        <a-card v-else :bordered="false">
          <a-empty description="请选择左侧的问诊" />
        </a-card>
      </div>
    </div>
  </div>
</template>

<style scoped>
.loading-skeleton {
  margin-top: 12px;
}

/* 顶栏 64px，内容区上下各 24px */
.workspace {
  display: grid;
  grid-template-columns: clamp(260px, 24%, 340px) minmax(0, 1fr);
  grid-template-rows: minmax(0, 1fr);
  gap: 16px;
  height: max(520px, calc(100dvh - 112px));
}

.workspace :deep(.ant-card),
.workspace :deep(.ant-card-body),
.chat-inner {
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.workspace :deep(.ant-card) {
  height: 100%;
}

.workspace :deep(.ant-card-head) {
  padding: 8px 16px;
}

.workspace :deep(.ant-card-body) {
  padding: 12px 16px;
}

.orders-pane :deep(.ant-card-body) {
  padding: 8px;
}

.workspace :deep(.ant-card-body),
.chat-inner,
.order-list,
.chat-body,
.chat-loading {
  flex: 1;
  min-height: 0;
}

.order-list {
  overflow-y: auto;
}

.order-list :deep(.ant-list-item) {
  padding: 4px 0;
}

.order-link[aria-current] {
  background: var(--surface-muted);
  border-color: var(--brand);
}

.order-line :deep(.ant-tag) {
  margin: 0;
}

.order-line :deep(.ant-typography),
.chat-counterpart {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
  font-size: 12px;
  overflow-wrap: anywhere;
  white-space: normal;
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

.chat-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.chat-inner {
  gap: 12px;
}

.case-summary {
  max-height: 15%;
  overflow-y: auto;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.chat-body {
  height: auto;
  padding: 12px;
  border-radius: 8px;
  background: var(--surface-muted);
}

.chat-body :deep(.ant-empty) {
  margin: auto;
}

.chat-message:not(.mine) .chat-bubble {
  background: var(--surface);
}

.chat-message :deep(.chat-image) {
  max-width: min(100%, 260px);
}

.chat-loading {
  display: grid;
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

.mobile-switch {
  display: none;
}

@media (max-width: 991px) {
  .workspace {
    grid-template-columns: minmax(0, 1fr);
  }

  .workspace:not(.show-orders) .orders-pane,
  .workspace.show-orders .chat-pane,
  .mobile-switch + .order-count {
    display: none;
  }

  .mobile-switch {
    display: inline-flex;
    align-items: center;
  }

  .chat-message {
    max-width: 90%;
  }
}
</style>
