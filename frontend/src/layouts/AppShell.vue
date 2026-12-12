<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { Drawer, LayoutSider } from 'ant-design-vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import {
  AppstoreOutlined,
  BarChartOutlined,
  CheckCircleOutlined,
  CompassOutlined,
  DownOutlined,
  DollarOutlined,
  FileTextOutlined,
  LogoutOutlined,
  MedicineBoxOutlined,
  MenuFoldOutlined,
  MenuUnfoldOutlined,
  MessageOutlined,
  TeamOutlined,
} from '@ant-design/icons-vue'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const collapsed = ref(false)
const breakpoint = window.matchMedia('(max-width: 991px)')
const mobile = ref(breakpoint.matches)
const drawerOpen = ref(false)
function resize() {
  mobile.value = breakpoint.matches
  drawerOpen.value = false
}
onMounted(() => breakpoint.addEventListener('change', resize))
onUnmounted(() => breakpoint.removeEventListener('change', resize))
watch(() => route.path, () => { drawerOpen.value = false })
function toggleMenu() {
  if (mobile.value) drawerOpen.value = !drawerOpen.value
  else collapsed.value = !collapsed.value
}

const roleLabel = { PATIENT: '患者', DOCTOR: '医生', PHARMACIST: '药师', ADMIN: '管理员' }

/** 角色导航：只挂真实可用页面，与路由表一一对应。 */
const NAV = {
  PATIENT: [
    { title: '问诊', items: [
      { to: '/patient/doctors', label: '找医生', icon: CompassOutlined },
      { to: '/patient/orders', label: '我的问诊', icon: FileTextOutlined },
      { to: '/patient/consultations', label: '图文问诊', icon: MessageOutlined },
    ] },
  ],
  DOCTOR: [
    { title: '接诊', items: [
      { to: '/doctor/orders', label: '接诊工作台', icon: AppstoreOutlined },
      { to: '/doctor/consultations', label: '进行中问诊', icon: MessageOutlined },
    ] },
    { title: '处方', items: [
      { to: '/doctor/prescriptions', label: '处方管理', icon: MedicineBoxOutlined },
    ] },
  ],
  PHARMACIST: [
    { title: '审方', items: [
      { to: '/pharmacist/review', label: '审方队列', icon: CheckCircleOutlined },
      { to: '/pharmacist/dispense', label: '处方核销', icon: MedicineBoxOutlined },
    ] },
    { title: '基础数据', items: [
      { to: '/pharmacist/drugs', label: '药品目录', icon: FileTextOutlined },
    ] },
  ],
  ADMIN: [
    { title: '运营', items: [
      { to: '/admin/statistics', label: '统计与审计', icon: BarChartOutlined },
      { to: '/admin/refunds', label: '待退款', icon: DollarOutlined },
      { to: '/admin/prescriptions', label: '处方监管', icon: MedicineBoxOutlined },
      { to: '/admin/users', label: '账号管理', icon: TeamOutlined },
    ] },
    { title: '基础数据', items: [
      { to: '/admin/drugs', label: '药品目录', icon: FileTextOutlined },
    ] },
  ],
}

const nav = computed(() => NAV[auth.user?.role] || [])
const home = computed(() => nav.value[0]?.items[0]?.to || '/login')
const title = computed(() => route.meta.title || roleLabel[auth.user?.role] || '')
const subtitle = computed(() => route.meta.subtitle || '')

/** 菜单高亮：取匹配最长的路径，兼容 /patient/consultations/1 这类子路径。 */
const selectedKeys = computed(() => {
  const all = nav.value.flatMap((group) => group.items)
  const hit = all
    .filter((item) => route.path === item.to || route.path.startsWith(item.to + '/'))
    .sort((a, b) => b.to.length - a.to.length)[0]
  return hit ? [hit.to] : []
})

function onMenuClick({ key }) {
  router.push(String(key))
  drawerOpen.value = false
}

/**
 * 退出登录：无论 `/auth/logout` 是否成功，都必须清空本地会话并回到登录页。
 * 不能把路由跳转放在 await 之后：网络失败时 store 会 reject，用户会卡在受保护页面。
 */
async function onUserMenu({ key }) {
  if (key !== 'logout') return
  try {
    await auth.logout()
  } finally {
    await router.replace({ name: 'login' })
  }
}
</script>

<template>
  <a-layout v-if="auth.user" class="shell">
    <component
      :is="mobile ? Drawer : LayoutSider"
      v-bind="mobile
        ? { open: drawerOpen, role: 'dialog', 'aria-label': '导航菜单', 'aria-modal': true, placement: 'left', title: '导航菜单', width: 228, bodyStyle: { padding: 0, background: '#001529' } }
        : { collapsed, class: 'sider', theme: 'dark', collapsible: true, trigger: null, collapsedWidth: 0, width: 228 }"
      @close="drawerOpen = false"
    >
      <div class="brand" @click="router.push(home)">
        <span class="brand-logo">医</span>
        <div v-show="mobile || !collapsed" class="brand-text">
          <strong>云诊方</strong>
          <small>MEDICINE PLATFORM</small>
        </div>
      </div>

      <a-menu
        theme="dark"
        mode="inline"
        :selected-keys="selectedKeys"
        class="menu"
        @click="onMenuClick"
      >
        <a-menu-item-group v-for="group in nav" :key="group.title" :title="group.title">
          <a-menu-item v-for="item in group.items" :key="item.to">
            <template #icon><component :is="item.icon" /></template>
            {{ item.label }}
          </a-menu-item>
        </a-menu-item-group>
      </a-menu>

    </component>

    <a-layout>
      <a-layout-header class="header">
        <div class="header-left">
          <a-button type="text" aria-label="展开或收起菜单" :aria-expanded="mobile ? drawerOpen : !collapsed" @click="toggleMenu">
            <template #icon>
              <MenuUnfoldOutlined v-if="mobile || collapsed" />
              <MenuFoldOutlined v-else />
            </template>
          </a-button>
          <div class="header-title">
            <b>{{ title }}</b>
            <span v-if="subtitle">{{ subtitle }}</span>
          </div>
        </div>

        <a-dropdown placement="bottomRight" :trigger="['click']">
          <a-button
            type="text"
            class="account"
            title="点击展开用户菜单"
            aria-haspopup="menu"
            aria-label="用户菜单，包含退出登录"
          >
            <a-avatar class="avatar">{{ auth.user.name?.slice(0, 1) }}</a-avatar>
            <span class="account-name">
              {{ auth.user.name }}
              <small>{{ roleLabel[auth.user.role] }}</small>
            </span>
            <DownOutlined class="account-chevron" />
          </a-button>
          <template #overlay>
            <a-menu @click="onUserMenu">
              <a-menu-item key="logout">
                <template #icon><LogoutOutlined /></template>
                退出登录
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
      </a-layout-header>

      <a-layout-content class="content">
        <RouterView />
      </a-layout-content>
    </a-layout>
  </a-layout>
  <div v-else class="session-ending">
    <a-spin />
    <span>正在返回登录…</span>
  </div>
</template>

<style scoped>
.shell {
  min-height: 100vh;
}

.sider {
  position: sticky;
  top: 0;
  height: 100vh;
  overflow: auto;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 64px;
  padding: 0 20px;
  color: #fff;
  cursor: pointer;
}

.brand-logo {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: #fff;
  color: var(--brand);
  font-weight: 700;
}

.brand-text strong {
  display: block;
  font-size: 16px;
  line-height: 1.2;
}

.brand-text small {
  color: rgba(255, 255, 255, 0.6);
  font-size: 10px;
  letter-spacing: 0.08em;
}

.menu {
  border-inline-end: 0;
}


.header {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  border-bottom: 1px solid #f0f0f0;
  background: var(--surface);
  color: rgba(0, 0, 0, 0.88);
  line-height: normal;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.header-title {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.header-title b {
  font-size: 15px;
  line-height: 1.4;
}

.header-title span {
  overflow: hidden;
  color: rgba(0, 0, 0, 0.45);
  font-size: 12px;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.account {
  display: flex;
  height: auto;
  padding: 4px 8px;
  align-items: center;
  gap: 8px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: inherit;
  cursor: pointer;
  font: inherit;
}

.account:hover,
.account:focus-visible {
  background: rgba(0, 0, 0, 0.04);
  outline: none;
}

.account-chevron {
  color: rgba(0, 0, 0, 0.35);
  font-size: 12px;
}

.avatar {
  background: var(--brand);
}

.account-name {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.account-name :deep(small) {
  line-height: 1.2;
}

.account-name small {
  color: rgba(0, 0, 0, 0.45);
  font-size: 12px;
}

.content {
  padding: 24px;
}

.session-ending {
  display: flex;
  min-height: 100vh;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: rgba(0, 0, 0, 0.45);
}

@media (max-width: 768px) {
  .header,
  .content {
    padding-inline: 12px;
  }
}
</style>
