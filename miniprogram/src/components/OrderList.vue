<script setup>
import { ref } from 'vue'
import { useApi } from '../services/api.js'
import { dateTime, statusLabels, statusClass, orderActions } from '../services/display.js'
import { useList, openPage, switchTab } from '../services/page.js'
import LoadState from './LoadState.vue'

const props = defineProps({ conversations: Boolean })
const api = useApi()
const filters = props.conversations
  ? ['IN_CONSULTATION', 'COMPLETED']
  : ['', ...Object.keys(statusLabels)]
const status = ref(filters[0])
const { items, error, loading, more, refresh, next } = useList(page => api.orders({ ...page, status: status.value }))

function select(value) {
  if (status.value === value) return
  status.value = value
  items.value = []
  refresh()
}

function openOrder(id) {
  openPage(props.conversations ? 'messages/chat' : 'orders/detail', id)
}

defineExpose({ refresh, next })
</script>

<template>
  <view class="page">
    <scroll-view scroll-x class="tabs">
      <view v-for="value in filters" :key="value" class="pill" :class="{ active: status === value }" @tap="select(value)">
        {{ statusLabels[value] || '全部' }}
      </view>
    </scroll-view>
    <view v-for="order in items" :key="order.id" class="card" @tap="openOrder(order.id)">
      <view class="row">
        <view v-if="conversations" class="avatar">{{ (order.doctorName || '医').slice(0, 1) }}</view>
        <view class="grow">
          <view class="between">
            <text class="title">{{ order.doctorName || '医生' }}</text>
            <text v-if="!conversations" class="chip" :class="statusClass(order.status)">{{ statusLabels[order.status] }}</text>
            <text v-else class="caption">{{ dateTime(order.createdAt) }} ›</text>
          </view>
          <view class="space ellipsis">{{ order.illnessDescription }}</view>
          <view v-if="!conversations" class="caption space">
            {{ dateTime(order.createdAt) }} · ¥{{ order.consultationFee }}
            <text v-if="order.refundStatus === 'PENDING'"> · 待退款</text>
            <text v-if="order.refundStatus === 'REFUNDED'"> · 已退款</text>
          </view>
        </view>
      </view>
      <view v-if="!conversations" class="divider actions">
        <button class="small" @tap.stop="openOrder(order.id)">{{ orderActions(order).pay ? '去支付' : '订单详情' }}</button>
        <button v-if="order.status === 'IN_CONSULTATION'" class="small primary" @tap.stop="openPage('messages/chat', order.id)">去问诊</button>
        <button v-if="orderActions(order).review" class="small" @tap.stop="openPage('orders/review', order.id)">评价</button>
        <button v-if="orderActions(order).prescribe && order.status === 'COMPLETED'" class="small" @tap.stop="openPage('orders/prescription', order.id)">电子处方</button>
      </view>
    </view>
    <LoadState :loading="loading" :error="error" :empty="!items.length" :more="more"
      :empty-text="conversations ? '暂无此类会话' : '暂无此类问诊'" @retry="items.length ? next() : refresh()" @more="next" />
    <button v-if="!loading && !error && !items.length && !status" class="primary" @tap="switchTab('doctors')">去找医生</button>
  </view>
</template>

<style scoped>
.tabs { width: 100%; white-space: nowrap; margin-bottom: 26rpx; }
.pill { display: inline-block; margin-right: 14rpx; }
</style>
