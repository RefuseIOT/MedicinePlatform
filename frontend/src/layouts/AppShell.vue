<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const open = ref(false)
const roleLabel = { PATIENT: '患者', DOCTOR: '医生', PHARMACIST: '药师', ADMIN: '管理员' }
const menu = computed(() => ({
  PATIENT: [['overview', '工作台'], ['doctors', '找医生'], ['orders', '我的问诊'], ['consultations', '图文问诊'], ['prescriptions', '我的处方']],
  DOCTOR: [['overview', '工作台'], ['orders', '接诊管理'], ['consultations', '进行中问诊'], ['prescriptions', '处方管理']],
  PHARMACIST: [['overview', '工作台'], ['review', '审方队列'], ['dispense', '处方核销'], ['drugs', '药品目录']],
  ADMIN: [['overview', '工作台'], ['users', '账号管理'], ['drugs', '药品目录'], ['prescriptions', '处方查询'], ['statistics', '统计与日志']],
})[auth.user?.role] || [])
const prefix = computed(() => auth.user?.role?.toLowerCase() || '')
async function signOut() { await auth.logout(); await router.replace('/login') }
</script>

<template>
  <div v-if="auth.user" class="app-shell">
    <aside class="sidebar" :class="{ open }">
      <div class="brand"><span class="brand-icon">医</span><div><b>云诊方</b><small>MEDICINE PLATFORM</small></div></div>
      <div class="role-badge">{{ roleLabel[auth.user.role] }}工作区</div>
      <nav>
        <RouterLink v-for="item in menu" :key="item[0]" :to="`/${prefix}/${item[0]}`" @click="open = false">
          <span class="nav-dot"></span>{{ item[1] }}
        </RouterLink>
      </nav>
      <div class="sidebar-foot"><span>系统状态</span><b><i></i>服务联调中</b></div>
    </aside>
    <div v-if="open" class="scrim" @click="open = false"></div>
    <main class="main-area">
      <header class="topbar">
        <button class="menu-button" aria-label="打开菜单" @click="open = !open">☰</button>
        <div class="breadcrumb">{{ route.meta.title || roleLabel[auth.user.role] + '工作台' }}</div>
        <div class="account">
          <div class="avatar">{{ auth.user.name?.slice(0, 1) }}</div>
          <div><b>{{ auth.user.name }}</b><small>{{ auth.user.phoneMasked || roleLabel[auth.user.role] }}</small></div>
          <button class="ghost-button" @click="signOut">退出</button>
        </div>
      </header>
      <div class="page-content"><RouterView /></div>
    </main>
  </div>
</template>
