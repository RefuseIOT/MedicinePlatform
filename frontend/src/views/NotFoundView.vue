<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="state">
    <a-result status="404" title="404" sub-title="没有找到这个页面，请检查地址，或者返回系统首页。">
      <template #extra>
        <a-button type="primary" @click="router.replace('/')">返回首页</a-button>
      </template>
    </a-result>
  </div>
</template>

<style scoped>
.state {
  display: grid;
  min-height: 100vh;
  place-items: center;
}
</style>
