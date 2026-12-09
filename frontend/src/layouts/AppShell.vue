<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const open = ref(false)

const roleLabel = { PATIENT: '患者', DOCTOR: '医生', PHARMACIST: '药师', ADMIN: '管理员' }

/** 线性图标路径（24×24，stroke 绘制），避免引入图标库。 */
const ICONS = {
  compass: 'M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM16.24 7.76l-2.12 6.36-6.36 2.12 2.12-6.36 6.36-2.12z',
  clipboard: 'M9 2h6a1 1 0 0 1 1 1v1H8V3a1 1 0 0 1 1-1zM8 4H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2h-2M9 12h6M9 16h4',
  chat: 'M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z',
  pill: 'M10.5 20.5 3.5 13.5a5 5 0 0 1 7-7l7 7a5 5 0 0 1-7 7zM8.5 8.5l7 7',
  check: 'M20 6 9 17l-5-5',
  users: 'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 7a4 4 0 1 0 0 8 4 4 0 0 0 0-8M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75',
  chart: 'M3 3v18h18M7 15l3-4 3 3 4-6',
}

/** 角色专属导航：只挂真实存在、可用的页面，不再用占位页凑数。 */
const NAV = {
  PATIENT: [
    { group: '问诊', items: [
      { to: '/patient/doctors', label: '找医生', icon: 'compass' },
      { to: '/patient/orders', label: '我的问诊', icon: 'clipboard' },
      { to: '/patient/consultations', label: '图文问诊', icon: 'chat' },
    ] },
  ],
  DOCTOR: [
    { group: '接诊', items: [
      { to: '/doctor/orders', label: '接诊工作台', icon: 'clipboard' },
      { to: '/doctor/consultations', label: '进行中问诊', icon: 'chat' },
    ] },
    { group: '处方', items: [
      { to: '/doctor/prescriptions', label: '处方管理', icon: 'pill' },
    ] },
  ],
  PHARMACIST: [
    { group: '审方', items: [
      { to: '/pharmacist/review', label: '审方队列', icon: 'check' },
      { to: '/pharmacist/dispense', label: '处方核销', icon: 'pill' },
    ] },
    { group: '基础数据', items: [
      { to: '/pharmacist/drugs', label: '药品目录', icon: 'clipboard' },
    ] },
  ],
  ADMIN: [
    { group: '运营', items: [
      { to: '/admin/statistics', label: '统计与审计', icon: 'chart' },
      { to: '/admin/prescriptions', label: '处方监管', icon: 'pill' },
      { to: '/admin/users', label: '账号管理', icon: 'users' },
    ] },
    { group: '基础数据', items: [
      { to: '/admin/drugs', label: '药品目录', icon: 'clipboard' },
    ] },
  ],
}

const nav = computed(() => NAV[auth.user?.role] || [])
const home = computed(() => nav.value[0]?.items[0]?.to || '/login')
const title = computed(() => route.meta.title || roleLabel[auth.user?.role] || '')
const subtitle = computed(() => route.meta.subtitle || '')

async function signOut() {
  await auth.logout()
  await router.replace('/login')
}
</script>

<template>
  <div v-if="auth.user" class="app-shell">
    <aside class="sidebar" :class="{ open }">
      <RouterLink class="brand" :to="home" @click="open = false">
        <span class="brand-mark">医</span>
        <div><b>云诊方</b><small>MEDICINE PLATFORM</small></div>
      </RouterLink>

      <div class="role-badge"><i></i>{{ roleLabel[auth.user.role] }}工作区</div>

      <nav>
        <template v-for="group in nav" :key="group.group">
          <p class="nav-group">{{ group.group }}</p>
          <RouterLink v-for="item in group.items" :key="item.to" :to="item.to" @click="open = false">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7"
                 stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path :d="ICONS[item.icon]" />
            </svg>
            <span>{{ item.label }}</span>
          </RouterLink>
        </template>
      </nav>

      <div class="sidebar-foot">
        <span>系统状态</span>
        <b><i></i>已连接后端</b>
      </div>
    </aside>

    <div v-if="open" class="scrim" @click="open = false"></div>

    <main class="main-area">
      <header class="topbar">
        <button class="menu-button" aria-label="打开菜单" @click="open = !open">☰</button>
        <div class="topbar-title">
          <b>{{ title }}</b>
          <small v-if="subtitle">{{ subtitle }}</small>
        </div>
        <div class="account">
          <div class="who">
            <b>{{ auth.user.name }}</b>
            <small>{{ auth.user.phoneMasked || roleLabel[auth.user.role] }}</small>
          </div>
          <div class="avatar">{{ auth.user.name?.slice(0, 1) }}</div>
          <button class="btn btn-outline btn-sm" @click="signOut">退出</button>
        </div>
      </header>

      <div class="page-content"><RouterView /></div>
    </main>
  </div>
</template>
