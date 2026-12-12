<script setup>
import { onReachBottom } from '@dcloudio/uni-app'
import DoctorCard from '../../components/DoctorCard.vue'
import LoadState from '../../components/LoadState.vue'
import { useApi } from '../../services/api.js'
import { usePatientPage, useDetail, useList, openPage } from '../../services/page.js'
import { dateTime } from '../../services/display.js'

const api = useApi()
const { data: doctor, loading, error, refresh } = useDetail(() => api.doctor(id.value))
const { items, loading: loadingReviews, error: reviewError, refresh: reloadReviews, next, more } =
  useList(params => api.reviews(id.value, params))
const id = usePatientPage(() => Promise.all([refresh(), reloadReviews()]))
onReachBottom(next)
</script>

<template>
  <view class="page foot">
    <LoadState :loading="loading && !doctor" :error="error" @retry="refresh" />
    <template v-if="doctor">
      <view class="card">
        <DoctorCard :doctor="doctor" compact />
        <view class="divider title">专业擅长</view>
        <view class="space wrap">{{ doctor.specialty || '暂无介绍' }}</view>
        <view v-if="doctor.introduction" class="divider title">医生简介</view>
        <view v-if="doctor.introduction" class="space wrap">{{ doctor.introduction }}</view>
      </view>
      <view class="card">
        <view class="title">患者评价</view>
        <view v-for="item in items" :key="item.id" class="divider">
          <view class="between">
            <text>{{ item.anonymous ? '匿名患者' : '患者' }} · {{ item.rating }} 分</text>
            <text class="caption">{{ dateTime(item.createdAt) }}</text>
          </view>
          <view v-if="item.tags && item.tags.length" class="filters space">
            <text v-for="tag in item.tags" :key="tag" class="chip">{{ tag }}</text>
          </view>
          <view v-if="item.comment" class="space wrap">{{ item.comment }}</view>
        </view>
        <LoadState :loading="loadingReviews" :error="reviewError" :empty="!items.length" empty-text="暂无评价"
          :more="more" @more="next" @retry="items.length ? next() : reloadReviews()" />
      </view>
      <view class="bar">
        <button class="primary" :disabled="!doctor.online || !!error" @tap="openPage('doctors/create', id)">
          {{ doctor.online ? '发起图文问诊' : '医生暂时离线' }}
        </button>
      </view>
    </template>
  </view>
</template>
