<script setup>
import { useApi } from '../../services/api.js'
import { useDetail, usePatientPage } from '../../services/page.js'
import { dateTime } from '../../services/display.js'
import LoadState from '../../components/LoadState.vue'

const api = useApi()
const labels = { PENDING_DISPENSING: '待核销', DISPENSED: '已核销', CANCELLED: '已作废' }
const { data: rx, loading, error, refresh } = useDetail(async () => {
  try {
    return await api.prescription(id.value)
  } catch (e) {
    if (e.status === 403) return null
    throw e
  }
})
const id = usePatientPage(refresh)
</script>

<template>
  <view class="page">
    <LoadState :loading="loading" :error="error" :empty="!rx" empty-text="本次问诊暂无可查看的处方" @retry="refresh" />
    <view v-if="rx && !error && !loading" class="card">
      <view class="between">
        <text class="title">电子处方</text>
        <text class="chip" :class="{ live: rx.status === 'PENDING_DISPENSING' }">{{ labels[rx.status] || rx.status }}</text>
      </view>
      <view class="space subtitle"><text user-select>{{ rx.prescriptionNo }}</text></view>
      <view class="space">患者：{{ rx.patientName }}</view>
      <view>医生：{{ rx.doctorName }}</view>
      <view class="wrap">诊断：{{ rx.diagnosis }}</view>
      <view v-if="rx.cancelReason" class="error">作废原因：{{ rx.cancelReason }}</view>
      <view v-for="item in rx.items" :key="item.sortNo" class="divider">
        <view class="between"><text class="grow">{{ item.drugNameSnapshot }}</text><text>× {{ item.quantity }}</text></view>
        <view class="subtitle">{{ item.specificationSnapshot }}</view>
        <view class="space wrap">{{ item.dosage }} · {{ item.days }} 天</view>
        <view class="caption">¥{{ item.unitPriceSnapshot }} / 单位 · 小计 ¥{{ item.subtotal }}</view>
      </view>
      <view class="divider between">药品合计<text class="price">¥{{ rx.totalAmount }}</text></view>
      <view class="space caption">开具时间 {{ dateTime(rx.submittedAt || rx.createdAt) }}</view>
      <view v-if="rx.status === 'PENDING_DISPENSING'" class="caption">有效期至 {{ dateTime(rx.validUntil) }}</view>
      <view v-if="rx.dispensedAt" class="caption">核销时间 {{ dateTime(rx.dispensedAt) }}</view>
    </view>
  </view>
</template>
