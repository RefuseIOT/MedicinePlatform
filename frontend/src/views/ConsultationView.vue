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
            <a-tag>{{ orderTotal }} 个</a-tag>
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
          <a-alert v-if="listError" type="error" :message="listError" />
          <a-button v-if="orderPage * 20 < orderTotal" block :loading="loadingNext" @click="moreOrders">
            {{ listError ? '重试' : '更多问诊' }}
          </a-button>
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
            <div class="composer">
              <a-textarea
                v-model:value="text"
                aria-label="输入文字消息"
                :disabled="!canSend"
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
                  :disabled="!canSend || Boolean(draft?.busy)"
                >
                  <a-button :disabled="!canSend || Boolean(draft?.busy)" :loading="draft?.busy === 'image'">
                    {{ draft?.busy === 'image' ? '上传中…' : '发送图片' }}
                  </a-button>
                </a-upload>
                <a-button
                  type="primary"
                  aria-label="发送"
                  :disabled="!canSend || Boolean(draft?.busy) || !text.trim()"
                  :loading="draft?.busy === 'text'"
                  @click="chat.send()"
                >
                  {{ draft?.busy === 'text' ? '发送中…' : '发送' }}
                </a-button>
              </div>
              <a-typography-text v-if="!canSend" type="secondary">
                {{ ['COMPLETED', 'CANCELLED'].includes(selected.status) ? '本次问诊已结束，可查看历史消息。' : '医生接诊后即可发送消息。' }}
              </a-typography-text>
              <a-alert v-if="draft?.error" type="error" show-icon :message="draft.error">
                <template #action>
                  <a-button v-if="draft.failed" size="small" :disabled="!canSend || Boolean(draft?.busy)" @click="chat.retry">重试</a-button>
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