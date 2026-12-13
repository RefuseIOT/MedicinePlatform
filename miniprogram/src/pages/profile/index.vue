<script setup>
import { ref } from 'vue'
import { useApi } from '../../services/api.js'
import { usePatientPage, switchTab } from '../../services/page.js'
import { useSession } from '../../stores/session.js'

const session = useSession()
const api = useApi()
const busy = ref(false)
usePatientPage()

async function logout() {
  if (busy.value) return
  const result = await uni.showModal({ title: '退出登录？', content: '本机未发送的问诊草稿将清除。', confirmText: '退出' })
  if (!result.confirm) return
  busy.value = true
  try {
    await api.logout()
  } catch {
    // 网络断开时也需要在本机清除会话。
  } finally {
    if (session.token) session.toLogin()
  }
}
</script>

<template>
  <view v-if="session.user" class="page">
    <view class="card row">
      <view class="avatar">{{ session.user.name.slice(0, 1) }}</view>
      <view class="grow">
        <view class="title">{{ session.user.name }}</view>
        <view class="subtitle">{{ session.user.phoneMasked }}</view>
      </view>
      <text class="chip brand">患者</text>
    </view>
    <view class="card">
      <view class="between" @tap="switchTab('orders')">我的问诊<text class="caption">订单、处方与评价 ›</text></view>
      <view class="between divider" @tap="switchTab('messages')">问诊消息<text class="caption">查看会话 ›</text></view>
    </view>
    <button :disabled="busy" @tap="logout">退出登录</button>
  </view>
</template>
