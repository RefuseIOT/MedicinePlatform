<script setup>
import { computed, ref } from 'vue'
import { onHide, onUnload } from '@dcloudio/uni-app'
import LoadState from '../../components/LoadState.vue'
import { useApi } from '../../services/api.js'
import { usePatientPage, useDetail, openPage, toast } from '../../services/page.js'
import { dateTime, statusLabels, statusClass, orderActions } from '../../services/display.js'

const api = useApi()
const { data: order, loading, error, refresh } = useDetail(() => api.order(id.value))
const actions = computed(() => order.value ? orderActions(order.value) : {})
const password = ref('')
const busy = ref(false)
const failure = ref('')
const steps = { createdAt: '创建订单', paidAt: '支付完成', acceptedAt: '医生接诊', completedAt: '问诊完成' }
let timer

function stop() {
  clearInterval(timer)
}

const id = usePatientPage(() => {
  stop()
  timer = setInterval(() => {
    if (!busy.value && !loading.value && order.value?.status === 'PENDING_ACCEPT') refresh()
  }, 8000)
  if (!busy.value) return refresh()
})
onHide(stop)
onUnload(stop)

async function perform(kind) {
  if (busy.value || loading.value || error.value || !actions.value[kind]) return
  if (kind === 'pay' && !password.value) return
  const current = order.value
  busy.value = true
  failure.value = ''
  try {
    if (kind === 'cancel') {
      const answer = await uni.showModal({
        title: '确认取消问诊？',
        editable: true,
        placeholderText: '取消原因（选填）',
        confirmText: '取消订单',
        cancelText: '再想想',
      })
      if (!answer.confirm) return
      order.value = await api.cancel(current.id, current.version, (answer.content || '').trim())
      toast(order.value.refundStatus === 'PENDING' ? '已取消，等待退款' : '订单已取消')
    } else {
      const confirmation = password.value
      password.value = ''
      order.value = await api.pay(current.id, current.version, confirmation)
      toast('模拟支付成功')
    }
    password.value = ''
  } catch (e) {
    failure.value = e.message
    if (!e.status || e.status === 409) await refresh()
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <view class="page">
    <LoadState :loading="loading && !order" :error="error" @retry="refresh" />
    <template v-if="order">
      <view class="card">
        <view class="between">
          <text class="title">{{ order.doctorName || '医生' }}</text>
          <text class="chip" :class="statusClass(order.status)">{{ statusLabels[order.status] }}</text>
        </view>
        <view class="space caption">订单号 {{ order.orderNo }}</view>
        <view class="space wrap">{{ order.illnessDescription }}</view>
        <view class="divider between">问诊费<text class="price">¥{{ order.consultationFee }}</text></view>
        <view v-if="order.cancelReason" class="space wrap">取消原因：{{ order.cancelReason }}</view>
        <view v-if="order.refundStatus === 'PENDING'" class="space">待退款</view>
        <view v-if="order.refundStatus === 'REFUNDED'" class="space">已退款</view>
      </view>
      <view v-if="actions.cancel" class="card">
        <template v-if="actions.pay">
          <view class="field">模拟支付
            <input v-model="password" password maxlength="64" :disabled="busy" placeholder="输入登录密码确认" @confirm="perform('pay')" />
          </view>
          <button class="primary" :disabled="!password || busy || loading || !!error" @tap="perform('pay')">确认模拟支付 ¥{{ order.consultationFee }}</button>
        </template>
        <view v-else class="subtitle">等待医生接诊，取消后将进入待退款状态。</view>
        <button class="link space" :disabled="busy || loading || !!error" @tap="perform('cancel')">取消订单</button>
      </view>
      <view v-if="failure" class="error">{{ failure }}</view>
      <view v-if="actions.chat" class="card">
        <button class="primary" @tap="openPage('messages/chat', id)">{{ actions.review ? '查看问诊记录' : '进入图文问诊' }}</button>
        <button v-if="actions.prescribe" class="space" @tap="openPage('orders/prescription', id)">电子处方</button>
        <button v-if="actions.review" class="space" @tap="openPage('orders/review', id)">问诊评价</button>
      </view>
      <view class="card">
        <view class="title">问诊进度</view>
        <view v-for="(label, key) in steps" :key="key">
          <view v-if="order[key]" class="between space">{{ label }}<text class="subtitle">{{ dateTime(order[key]) }}</text></view>
        </view>
        <view v-if="order.status === 'CANCELLED'" class="space">订单已取消</view>
      </view>
    </template>
  </view>
</template>
