<script setup>
defineProps({ score: Number, readonly: Boolean })
defineEmits(['rate'])
</script>

<template>
  <view class="stars">
    <text v-for="n in 5" :key="n" class="star" :class="{ filled: n <= score }" @tap="!readonly && $emit('rate', n)">★</text>
  </view>
</template>

<style scoped>
.stars { display: inline-flex; }
.star { padding: 4rpx 8rpx; font-size: 44rpx; color: #d1d9e6; }
.filled { color: #ef9f16; }
</style>
