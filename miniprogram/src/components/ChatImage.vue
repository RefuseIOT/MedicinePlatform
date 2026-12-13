<script setup>
import { onMounted, ref } from 'vue'
import { useApi } from '../services/api.js'

const props = defineProps({ orderId: String, name: String })
const api = useApi()
const url = ref('')
const failed = ref(false)

async function load() {
  failed.value = false
  try {
    url.value = await api.image(props.orderId, props.name)
  } catch {
    failed.value = true
  }
}

function preview() {
  uni.previewImage({ urls: [url.value] })
}

onMounted(load)
</script>

<template>
  <view class="photo">
    <image v-if="url" :src="url" mode="aspectFit" class="photo" @tap="preview" />
    <button v-else-if="failed" class="link" @tap="load">重新加载图片</button>
    <text v-else class="caption">图片加载中…</text>
  </view>
</template>

<style scoped>
.photo { display: flex; align-items: center; justify-content: center; width: 312rpx; height: 250rpx; border-radius: 18rpx; background: white; }
</style>
