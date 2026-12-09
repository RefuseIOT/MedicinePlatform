<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { requestBlob } from '@/services/http'

const props = defineProps({
  orderId: { type: [String, Number], required: true },
  fileName: { type: String, required: true },
})

const url = ref('')
const failed = ref(false)

onMounted(async () => {
  try {
    const blob = await requestBlob(
      `/consultation-orders/${props.orderId}/messages/images/${props.fileName}`,
    )
    url.value = URL.createObjectURL(blob)
  } catch {
    failed.value = true
  }
})

onUnmounted(() => {
  if (url.value) URL.revokeObjectURL(url.value)
})
</script>

<template>
  <img v-if="url" :src="url" class="chat-image" alt="问诊图片" />
  <span v-else-if="failed" class="chat-image-state">图片加载失败</span>
  <span v-else class="chat-image-state">图片加载中…</span>
</template>
