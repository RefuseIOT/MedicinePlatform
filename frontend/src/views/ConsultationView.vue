<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { messageApi, orderApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import ChatImage from '@/components/ChatImage.vue'

const route = useRoute(), router = useRouter(), auth = useAuthStore()
const orders = ref([]), selectedId = ref(String(route.params.orderId || ''))
const messages = ref([]), loadingOrders = ref(true), loading = ref(false), error = ref('')
const PAGE_SIZE = 100
const nextPage = ref(1), hasMore = ref(false), loadingMore = ref(false), pageError = ref('')
let conversationVersion = 0
const text = ref(''), sending = ref(false), sendError = ref(''), failedText = ref('')
const fileInput = ref(null), uploading = ref(false)
const selected = computed(() => orders.value.find((item) => String(item.id) === selectedId.value))
const sortedMessages = computed(() => [...messages.value].sort((a, b) => {
  const time = String(a.sentAt).localeCompare(String(b.sentAt))
  return time || String(a.id).localeCompare(String(b.id), undefined, { numeric: true })
}))
const canSend = computed(() => selected.value?.status === 'IN_CONSULTATION')
const counterpartLabel = computed(() => auth.user.role === 'PATIENT' ? `医生 ID ${selected.value?.doctorId || '-'}` : `患者 ID ${selected.value?.patientId || '-'}`)

function errorTitle(e) {
  if (e.status === 403) return '无权访问此问诊'
  if (e.status === 404) return '消息接口不可用或订单不存在'
  return '消息接口暂不可用'
}
async function loadOrders() {
  loadingOrders.value = true; error.value = ''
  try {
    const data = await orderApi.listMine({ page: 1, size: 100 })
    orders.value = data?.items || []
    if (!selectedId.value) selectedId.value = String(orders.value.find((item) => item.status === 'IN_CONSULTATION')?.id || '')
    if (selectedId.value) await choose(selectedId.value)
  } catch (e) { error.value = e.message }
  finally { loadingOrders.value = false }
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
  sending.value = true; sendError.value = ''; failedText.value = ''
  try {
    const message = await messageApi.sendText(selectedId.value, value)
    if (version !== conversationVersion) return
    if (!messages.value.some((item) => String(item.id) === String(message.id))) messages.value.push(message)
    text.value = ''
  } catch (e) {
    if (version !== conversationVersion) return
    sendError.value = e.status === 403 ? `无权发送：${e.message}` : `发送失败：${e.message}`
    failedText.value = value
  } finally {
    if (version === conversationVersion) sending.value = false
  }
}
/** 上传图片 → 发送 IMAGE 消息 → 直接插到当前会话。 */
async function onPickImage(event) {
  const file = event.target.files?.[0]
  if (!file || !canSend.value) return
  const version = conversationVersion
  uploading.value = true
  sendError.value = ''
  try {
    const result = await messageApi.uploadImage(selectedId.value, file)
    const message = await messageApi.sendImage(selectedId.value, result.imagePath)
    if (version !== conversationVersion) return
    if (!messages.value.some((item) => String(item.id) === String(message.id))) messages.value.push(message)
  } catch (e) {
    if (version === conversationVersion) sendError.value = `图片发送失败：${e.message}`
  } finally {
    if (version === conversationVersion) uploading.value = false
    event.target.value = ''
  }
}

onMounted(loadOrders)
</script>

<template>
  <div>
    <div class="page-heading"><p class="kicker green">真实接口联调</p><h1>图文在线问诊</h1><p>消息按发送时间和 ID 稳定升序展示；当前不提供虚假未读数。</p></div>
    <div v-if="loadingOrders" class="loading-state"><i></i><p>正在加载问诊订单…</p></div>
    <div v-else-if="!orders.length" class="empty-state"><span>＋</span><h2>暂无可查看的问诊</h2><p>患者只能查看自己的订单，医生只能查看分配给自己的订单。</p></div>
    <div v-else class="consult-layout">
      <aside class="consult-orders">
        <button v-for="order in orders" :key="String(order.id)" :class="{ active: String(order.id) === selectedId }" @click="choose(order.id)">
          <b>{{ order.orderNo }}</b><small>{{ order.status }} · {{ order.illnessDescription || '暂无病情描述' }}</small>
        </button>
      </aside>
      <section v-if="selected" class="chat-card">
        <header><div><h2>{{ selected.orderNo }}</h2><p>{{ auth.user.name }} · {{ counterpartLabel }}</p></div><i class="status-pill" :class="canSend ? 'success' : 'muted'">{{ selected.status }}</i></header>
        <div class="case-summary"><b>病情描述</b><span>{{ selected.illnessDescription || '暂无病情描述' }}</span><small>订单 ID {{ selected.id }} · 患者 {{ selected.patientId }} · 医生 {{ selected.doctorId }}</small></div>
        <div v-if="error" class="notice error-notice"><b>{{ error }}</b><button @click="choose(selectedId)">重试</button></div>
        <div v-else-if="loading" class="loading-state compact"><i></i><p>正在加载消息…</p></div>
        <div v-else class="message-list">
          <div v-if="!sortedMessages.length" class="empty-chat">暂无消息，可以发送第一条文字消息。</div>
          <article v-for="message in sortedMessages" :key="String(message.id)" :class="{ mine: String(message.senderId) === String(auth.user.id) }">
            <small>{{ String(message.senderId) === String(auth.user.id) ? '我' : counterpartLabel }} · {{ message.sentAt }}</small>
            <p v-if="message.messageType === 'TEXT'">{{ message.content }}</p>
            <ChatImage v-else-if="message.messageType === 'IMAGE'" :order-id="selected.id" :file-name="message.imagePath" />
            <p v-else>{{ message.content }}</p>
          </article>
          <div v-if="hasMore">
            <p v-if="pageError" class="form-error" role="alert">{{ pageError }}</p>
            <button class="secondary-button" :disabled="loadingMore" @click="loadMessagePage">
              {{ loadingMore ? '正在加载…' : pageError ? '重试加载' : '加载更多消息' }}
            </button>
          </div>
        </div>
        <footer>
          <textarea v-model="text" :disabled="!canSend || sending" maxlength="2000" rows="3" placeholder="输入文字消息（1–2000 字）"></textarea>
          <div class="composer-actions">
            <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" hidden @change="onPickImage" />
            <button class="secondary-button" :disabled="!canSend || uploading" @click="fileInput?.click()">
              {{ uploading ? '上传中…' : '发送图片' }}
            </button>
            <button class="primary-button" :disabled="!canSend || sending || !text.trim()" @click="send()">{{ sending ? '发送中…' : '发送' }}</button>
          </div>
          <p v-if="!canSend" class="subtle">仅 IN_CONSULTATION 状态允许发送，其他状态只读。</p>
          <p v-if="sendError" class="form-error">{{ sendError }} <button v-if="failedText" @click="send(failedText)">重试</button></p>
        </footer>
      </section>
    </div>
  </div>
</template>
