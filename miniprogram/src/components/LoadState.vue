<script setup>
defineProps({ loading: Boolean, error: String, empty: Boolean, emptyText: String, more: Boolean })
defineEmits(['retry', 'more'])
</script>

<template>
  <view v-if="loading" class="note">加载中…</view>
  <view v-else-if="error" class="note">
    <view class="error">{{ error }}</view>
    <button class="link" @tap="$emit('retry')">重新加载</button>
  </view>
  <view v-else-if="empty" class="note">{{ emptyText || '暂无记录' }}</view>
  <button v-else-if="more" class="link" @tap="$emit('more')">加载更多</button>
</template>
