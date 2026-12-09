<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="state">
    <a-result status="403" title="403" sub-title="你没有访问这个页面的权限，请返回与账号角色对应的工作台。">
      <template #extra>
        <a-button type="primary" @click="router.replace('/')">返回工作台</a-button>
        <a-button @click="router.back()">返回上一页</a-button>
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
