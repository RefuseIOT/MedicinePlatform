<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { messageApi, orderApi } from '@/services/api'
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
const notice = ref('')
const messages = ref([])
const chatLoading = ref(false)
const chatInput = ref('')
const fileInput = ref(null)
const uploading = ref(false)
const refuseReason = ref('')
const showRefuse = ref(false)
const now = ref(Date.now())
let ticker = null

const TABS = [
  { key: 'PENDING_ACCEPT', label: '待接诊' },
  { key: 'IN_CONSULTATION', label: '问诊中' },
  { key: 'COMPLETED', label: '已完成' },
]
const statusLabel = {
  PENDING_PAYMENT: '待支付', PENDING_ACCEPT: '待接诊', IN_CONSULTATION: '问诊中',
  COMPLETED: '已完成', CANCELLED: '已取消',
}
const statusTone = {
  PENDING_PAYMENT: 'badge-warn', PENDING_ACCEPT: 'badge-warn', IN_CONSULTATION: 'badge-info',
  COMPLETED: 'badge-ok', CANCELLED: 'badge-danger',
}

const selected = computed(() => orders.value.find((o) => String(o.id) === String(selectedId.value)) || null)
const counts = computed(() => {
  const map = { PENDING_ACCEPT: 0, IN_CONSULTATION: 0, COMPLETED: 0 }
  orders.value.forEach((o) => { if (o.status in map) map[o.status] += 1 })
  return map
})
const list = computed(() => orders.value.filter((o) => o.status === tab.value))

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

async function load() {
  loading.value = true; error.value = ''
  try {
    const data = await orderApi.doctorList({ page: 1, size: 100 })
    orders.value = data?.items || []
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

async function send() {
  const text = chatInput.value.trim()
  if (!text || !selected.value) return
  try {
    await messageApi.sendText(selected.value.id, text)
    chatInput.value = ''
    await loadMessages()
  } catch (e) { actionError.value = e.message }
}

/** 上传图片 → 发送一条 IMAGE 消息 → 刷新聊天。 */
async function onPickImage(event) {
  const file = event.target.files?.[0]
  if (!file || !selected.value) return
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
    event.target.value = ''
  }
}

async function act(action, payload = {}) {
  if (!selected.value || busy.value) return
  busy.value = action; actionError.value = ''; notice.value = ''
  try {
    if (action === 'accept') await orderApi.accept(selected.value.id, { version: selected.value.version })
    if (action === 'refuse') await orderApi.refuse(selected.value.id, { version: selected.value.version, reason: refuseReason.value.trim() })
    if (action === 'end') await orderApi.end(selected.value.id, { version: selected.value.version, noPrescription: payload.noPrescription })
    notice.value = '操作成功'
    showRefuse.value = false
    refuseReason.value = ''
    const keepId = selectedId.value
    await load()
    selectedId.value = keepId
  } catch (e) { actionError.value = e.message } finally { busy.value = '' }
}

watch(tab, () => {
  selectedId.value = list.value[0]?.id ?? null
})
watch(selectedId, (id) => {
  messages.value = []; actionError.value = ''; notice.value = ''; showRefuse.value = false
  if (id && panel.value === 'chat') loadMessages()
})
watch(panel, (value) => { if (value === 'chat' && selected.value) loadMessages() })

onMounted(() => {
  load()
  ticker = setInterval(() => { now.value = Date.now() }, 1000)
})
onUnmounted(() => clearInterval(ticker))
</script>

<template>
  <div>
    <div class="page-header">
      <div>
        <p class="eyebrow">WORKBENCH</p>
        <h1>接诊工作台</h1>
        <p>待接诊、问诊中、已完成都在这一屏；点开右侧可以直接聊天、看病情、开处方、结束问诊。</p>
      </div>
      <div class="actions">
        <button class="btn btn-outline" :disabled="loading" @click="load">刷新</button>
      </div>
    </div>

    <div class="wb">
      <section class="card wb-side">
        <div class="wb-tabs">
          <button v-for="item in TABS" :key="item.key" :class="{ active: tab === item.key }" @click="tab = item.key">
            {{ item.label }} <b>{{ counts[item.key] }}</b>
          </button>
        </div>

        <div v-if="error" class="empty-state">
          <b>订单接口暂不可用</b>
          <p>{{ error }}</p>
          <button class="btn btn-outline btn-sm" @click="load">重试</button>
        </div>
        <div v-else-if="loading" class="empty-state"><p>正在读取队列…</p></div>
        <div v-else-if="!list.length" class="empty-state">
          <b>这一栏是空的</b>
          <p>没有处于「{{ TABS.find((t) => t.key === tab).label }}」的订单。</p>
        </div>

        <div v-else class="wb-list">
          <button
            v-for="order in list" :key="String(order.id)"
            class="wb-item" :class="{ active: String(order.id) === String(selectedId) }"
            @click="selectedId = order.id"
          >
            <div class="wb-item-top">
              <span class="badge badge-plain" :class="statusTone[order.status]">{{ statusLabel[order.status] || order.status }}</span>
              <span v-if="restOf(order)" class="wb-clock" :class="{ urgent: restOf(order).urgent }">{{ restOf(order).text }}</span>
            </div>
            <b>{{ order.orderNo }}</b>
            <p>{{ order.illnessDescription || '患者未填写病情描述' }}</p>
            <div class="wb-item-foot">
              <small>患者 {{ order.patientId }}</small>
              <small class="mono">¥{{ order.consultationFee }}</small>
            </div>
          </button>
        </div>
      </section>

      <section class="card wb-main">
        <div v-if="!selected" class="empty-state">
          <b>从左边选一个订单</b>
          <p>选中后这里会显示患者信息、聊天记录和可执行的操作。</p>
        </div>

        <template v-else>
          <header class="wb-head">
            <div>
              <span class="badge badge-plain" :class="statusTone[selected.status]">{{ statusLabel[selected.status] || selected.status }}</span>
              <h2>{{ selected.orderNo }}</h2>
              <p>下单 {{ timeOf(selected.createdAt) }} · 支付 {{ timeOf(selected.paidAt) }} · 接诊 {{ timeOf(selected.acceptedAt) }}</p>
            </div>
            <div class="wb-head-actions">
              <template v-if="selected.status === 'PENDING_ACCEPT'">
                <button class="btn btn-primary btn-sm" :disabled="busy" @click="act('accept')">接诊</button>
                <button class="btn btn-outline btn-sm" :disabled="busy" @click="showRefuse = !showRefuse">拒诊</button>
              </template>
              <template v-if="selected.status === 'IN_CONSULTATION'">
                <button class="btn btn-outline btn-sm" :disabled="busy" @click="router.push({ path: '/doctor/prescriptions', query: { orderId: selected.id } })">开处方</button>
                <button class="btn btn-primary btn-sm" :disabled="busy" @click="act('end', { noPrescription: false })">有处方结束</button>
                <button class="btn btn-ghost btn-sm" :disabled="busy" @click="act('end', { noPrescription: true })">无处方结束</button>
              </template>
            </div>
          </header>

          <div v-if="showRefuse" class="wb-refuse">
            <textarea v-model="refuseReason" rows="2" placeholder="拒诊理由（至少 5 个字，会记录到订单）"></textarea>
            <button class="btn btn-danger btn-sm" :disabled="busy || refuseReason.trim().length < 5" @click="act('refuse')">确认拒诊</button>
          </div>

          <p v-if="actionError" class="form-error">{{ actionError }}</p>
          <p v-if="notice" class="wb-notice">{{ notice }}</p>

          <div class="wb-tabbar">
            <button :class="{ active: panel === 'patient' }" @click="panel = 'patient'">患者与病情</button>
            <button :class="{ active: panel === 'chat' }" @click="panel = 'chat'">聊天</button>
          </div>

          <div v-if="panel === 'patient'" class="wb-body">
            <dl class="kv">
              <dt>患者</dt><dd>ID {{ selected.patientId }}</dd>
              <dt>问诊费</dt><dd>¥{{ selected.consultationFee }}</dd>
              <dt>状态版本</dt><dd class="mono">v{{ selected.version }}</dd>
              <dt>完成时间</dt><dd>{{ timeOf(selected.completedAt) }}</dd>
            </dl>
            <h3 class="wb-sub">病情描述</h3>
            <p class="wb-illness">{{ selected.illnessDescription || '患者未填写病情描述' }}</p>
            <h3 class="wb-sub">订单状态</h3>
            <div class="timeline">
              <div class="timeline-item"><b>下单</b><small>{{ timeOf(selected.createdAt) }}</small></div>
              <div class="timeline-item"><b>支付</b><small>{{ timeOf(selected.paidAt) }}</small></div>
              <div class="timeline-item"><b>接诊</b><small>{{ timeOf(selected.acceptedAt) }}</small></div>
              <div class="timeline-item"><b>完成</b><small>{{ timeOf(selected.completedAt) }}</small></div>
            </div>
          </div>

          <div v-else class="wb-chat">
            <div class="wb-chat-list">
              <p v-if="chatLoading" class="empty-state">正在加载消息…</p>
              <p v-else-if="!messages.length" class="empty-state">还没有消息，先在下面说一句。</p>
              <div v-for="msg in messages" :key="String(msg.id)" class="wb-msg" :class="{ mine: String(msg.senderId) === String(auth.user.id) }">
                <ChatImage v-if="msg.messageType === 'IMAGE'" :order-id="selected.id" :file-name="msg.imagePath" />
                <p v-else>{{ msg.content }}</p>
                <small>{{ timeOf(msg.sentAt) }}</small>
              </div>
            </div>
            <div class="wb-composer">
              <textarea v-model="chatInput" rows="2" placeholder="输入消息，Ctrl+Enter 发送" @keyup.ctrl.enter="send"></textarea>
              <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" hidden @change="onPickImage" />
              <button class="btn btn-outline btn-sm" :disabled="uploading" @click="fileInput?.click()">
                {{ uploading ? '上传中…' : '图片' }}
              </button>
              <button class="btn btn-primary btn-sm" :disabled="!chatInput.trim()" @click="send">发送</button>
            </div>
          </div>
        </template>
      </section>
    </div>
  </div>
</template>
