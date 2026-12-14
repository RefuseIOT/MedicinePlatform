<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { roleHome } from '@/router'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const home = computed(() => roleHome[auth.user?.role] || '/login')

function goHome() {
  router.replace(home.value)
}

function switchAccount() {
  auth.clear()
  router.replace('/login')
}
</script>

<template>
  <div class="state">
    <a-result status="403" title="403" sub-title="你没有访问这个页面的权限，请返回与账号角色对应的工作台。">
      <template #extra>
        <a-space wrap>
          <a-button v-if="auth.user" type="primary" @click="goHome">返回我的工作台</a-button>
          <a-button @click="switchAccount">换一个账号登录</a-button>
          <a-button @click="router.back()">返回上一页</a-button>
        </a-space>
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
