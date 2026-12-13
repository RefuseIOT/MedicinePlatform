<script setup>
defineProps({ doctor: { type: Object, required: true }, compact: Boolean })
</script>

<template>
  <view>
    <view class="row">
      <view class="avatar">{{ doctor.name.slice(0, 1) }}</view>
      <view class="grow">
        <view class="row">
          <text class="title">{{ doctor.name }}</text>
          <text class="subtitle">{{ doctor.title }}</text>
        </view>
        <view class="caption">{{ doctor.departmentName }} · {{ doctor.hospital || '云诊方互联网医院' }}</view>
      </view>
      <text class="chip" :class="{ live: doctor.online }">{{ doctor.online ? '在线' : '离线' }}</text>
    </view>
    <view v-if="!compact" class="space specialty">{{ doctor.specialty || '暂无擅长领域介绍' }}</view>
    <view class="between space">
      <text v-if="Number(doctor.ratingCount)" class="subtitle">★ {{ Number(doctor.ratingAverage).toFixed(1) }} 分 · {{ doctor.ratingCount }} 条评价</text>
      <text v-else class="subtitle">暂无评价</text>
      <view><text class="caption">图文问诊 </text><text class="price">¥{{ doctor.consultationFee }}</text></view>
    </view>
  </view>
</template>

<style scoped>
.specialty { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
</style>
