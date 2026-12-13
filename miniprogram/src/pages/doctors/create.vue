<script setup>
import { ref } from 'vue'
import DoctorCard from '../../components/DoctorCard.vue'
import LoadState from '../../components/LoadState.vue'
import { useApi } from '../../services/api.js'
import { usePatientPage, useDetail, switchTab } from '../../services/page.js'

const api = useApi()
const description = ref('')
const busy = ref(false)
const failure = ref('')
const created = ref('')
const { data: doctor, loading, error, refresh } = useDetail(() => api.doctor(id.value))
const id = usePatientPage(refresh)

async function submit() {
  if (busy.value || created.value) return
  const text = description.value.trim()
  if (text.length < 10 || text.length > 500) return (failure.value = '病情描述需要 10–500 字')
  busy.value = true
  failure.value = ''
  try {
    const order = await api.create(id.value, text)
    created.value = order.id
    uni.redirectTo({
      url: '/pages/orders/detail?id=' + order.id,
      fail: () => switchTab('orders'),
    })
  } catch (e) {
    failure.value = e.status ? e.message : '未收到下单结果，请先到“我的问诊”核对订单'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <view class="page">
    <LoadState :loading="loading && !doctor" :error="error" @retry="refresh" />
    <template v-if="doctor">
      <view class="card"><DoctorCard :doctor="doctor" compact /></view>
      <view class="card">
        <view class="title">病情描述</view>
        <view class="field">
          <textarea v-model="description" maxlength="500" :disabled="busy" placeholder="请描述症状、持续时间及已用药情况，至少 10 字" />
          <view class="caption space">{{ description.length }} / 500</view>
        </view>
        <view v-if="failure" class="error">{{ failure }}</view>
        <button class="primary" :disabled="busy || !!created || !doctor.online || loading || !!error" :loading="busy" @tap="submit">
          {{ doctor.online ? '提交问诊订单' : '医生暂时离线' }}
        </button>
        <button v-if="failure" class="link space" @tap="switchTab('orders')">查看我的问诊</button>
      </view>
    </template>
  </view>
</template>
