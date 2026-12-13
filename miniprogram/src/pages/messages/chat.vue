<script setup>
import { computed, nextTick, ref } from 'vue'
import { onHide, onUnload } from '@dcloudio/uni-app'
import { useApi } from '../../services/api.js'
import { useSession } from '../../stores/session.js'
import { usePatientPage, toast } from '../../services/page.js'
import { dateTime, statusLabels } from '../../services/display.js'
import { useThread } from '../../services/thread.js'
import ChatImage from '../../components/ChatImage.vue'
import LoadState from '../../components/LoadState.vue'

const api = useApi()
const session = useSession()
const order = ref(null)
const target = ref('')
const loading = ref(true)
const error = ref('')
const hasNew = ref(false)
const canSend = computed(() => order.value?.status === 'IN_CONSULTATION')
let timer
let syncing = false
let nearBottom = true
let viewHeight = 0

const id = usePatientPage(() => {
  if (!session.drafts[id.value]) {
    session.drafts[id.value] = { text: '', busy: false, failed: null, error: '' }
  }
  stop()
  sync()
  timer = setInterval(sync, 3000)
})
const draft = computed(() => session.drafts[id.value])
const { messages, more, loadingOlder, historyError, sync: fetchWindow, older, deliver } = useThread(api, id, draft)

function stop() {
  clearInterval(timer)
}
onHide(stop)
onUnload(stop)

async function scrollTo(anchor) {
  target.value = ''
  await nextTick()
  target.value = anchor
  if (anchor === 'latest') hasNew.value = false
}

async function sync() {
  if (syncing) return
  syncing = true
  const last = messages.value[messages.value.length - 1]?.id
  try {
    const current = await api.order(id.value)
    order.value = current
    await fetchWindow()
    error.value = ''
    if (!viewHeight) {
      await nextTick()
      uni.createSelectorQuery().select('.history').boundingClientRect(rect => {
        viewHeight = rect?.height || 0
      }).exec()
    }
    if (last !== messages.value[messages.value.length - 1]?.id) {
      if (nearBottom || !last) scrollTo('latest')
      else hasNew.value = true
    }
    if (current.status === 'COMPLETED' || current.status === 'CANCELLED') stop()
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
    syncing = false
  }
}

function onScroll(event) {
  const { scrollHeight, scrollTop } = event.detail
  nearBottom = scrollHeight - scrollTop <= viewHeight + 60
  if (nearBottom) hasNew.value = false
}

async function loadOlder() {
  const first = await older()
  if (first) scrollTo('m' + first)
}

async function send(pending) {
  if (!canSend.value || draft.value.busy) return
  if (await deliver(pending)) scrollTo('latest')
  else sync()
}

function sendText() {
  const original = draft.value.text
  const content = original.trim()
  if (content) send({ content, original })
}

async function chooseImage() {
  try {
    const result = await uni.chooseImage({ count: 1, sourceType: ['album', 'camera'] })
    if (result.tempFiles[0].size > 5 * 1024 * 1024) return toast('图片不能超过 5 MB')
    await send({ file: result.tempFilePaths[0] })
  } catch (e) {
    if (!e.errMsg?.includes('cancel')) toast('无法选择图片，请检查授权')
  }
}
</script>

<template>
  <view class="chat">
    <view v-if="order" class="heading">
      <view class="between">
        <text class="title">{{ order.doctorName || '医生' }}</text>
        <text class="chip" :class="{ live: canSend }">{{ statusLabels[order.status] }}</text>
      </view>
      <view class="caption">{{ order.orderNo }}</view>
      <scroll-view scroll-y class="summary"><text class="wrap">{{ order.illnessDescription }}</text></scroll-view>
    </view>
    <LoadState v-if="loading || error" :loading="loading" :error="error" @retry="sync" />
    <scroll-view scroll-y class="history" :scroll-into-view="target" @scroll="onScroll" @scrolltoupper="loadOlder">
      <LoadState v-if="more || historyError" :loading="loadingOlder" :error="historyError" :more="more" @more="loadOlder" @retry="loadOlder" />
      <view v-if="!loading && !error && !messages.length" class="note">暂无消息</view>
      <view v-for="row in messages" :id="'m' + row.id" :key="row.id" class="message" :class="{ mine: row.senderId === session.user?.id }">
        <text class="caption">{{ row.senderId === session.user?.id ? '我' : order?.doctorName }} · {{ dateTime(row.sentAt) }}</text>
        <ChatImage v-if="row.messageType === 'IMAGE'" :order-id="id" :name="row.imagePath" />
        <view v-else class="bubble wrap"><text user-select>{{ row.content }}</text></view>
      </view>
      <view id="latest" class="end" />
    </scroll-view>
    <button v-if="hasNew" class="link" @tap="scrollTo('latest')">查看新消息 ↓</button>
    <view v-if="canSend && !!draft" class="composer">
      <view v-if="draft.error" class="between">
        <text class="error grow">{{ draft.error }}</text>
        <button v-if="draft.failed" class="link" @tap="send(draft.failed)">重试</button>
      </view>
      <view class="row">
        <button class="small" :disabled="draft.busy" @tap="chooseImage">图片</button>
        <textarea v-model="draft.text" class="grow" auto-height maxlength="1000" :cursor-spacing="18" placeholder="输入消息" />
        <button class="small primary" :disabled="draft.busy || !draft.text.trim()" :loading="draft.busy" @tap="sendText">发送</button>
      </view>
    </view>
    <view v-else-if="order" class="note">{{ order.status === 'PENDING_ACCEPT' ? '等待医生接诊' : '本次问诊已结束' }}</view>
  </view>
</template>

<style scoped>
.chat { height: 100vh; display: flex; flex-direction: column; }
.heading, .composer { background: white; padding: 22rpx 28rpx; }
.summary { max-height: 130rpx; margin-top: 12rpx; font-size: 28rpx; }
.history { flex: 1; min-height: 0; height: 0; }
.message { display: flex; align-items: flex-start; flex-direction: column; padding: 24rpx 26rpx 0; gap: 10rpx; }
.mine { align-items: flex-end; }
.bubble { max-width: 82%; border-radius: 6rpx 22rpx 22rpx; background: white; padding: 16rpx 24rpx; }
.mine .bubble { background: var(--brand); color: white; border-radius: 22rpx 6rpx 22rpx 22rpx; }
.end { height: 26rpx; }
.composer { padding-bottom: calc(20rpx + env(safe-area-inset-bottom)); }
.composer textarea { max-height: 190rpx; background: #f4f6fb; padding: 14rpx 20rpx; border-radius: 16rpx; font-size: 30rpx; }
</style>
