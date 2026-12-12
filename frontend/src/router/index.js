import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

/**
 * 每个角色登录后的落点：直接进主力页面，不再经过「工作台」。
 */
export const roleHome = {
  PATIENT: '/patient/orders',
  DOCTOR: '/doctor/orders',
  PHARMACIST: '/pharmacist/review',
  ADMIN: '/admin/statistics',
}

/**
 * 按角色生成工作区路由。meta.title 供顶栏展示，
 * 只登记真实可用的页面——不再有 `:module` 兜底，访问不存在的路径一律 404。
 */
const workspaceRoutes = (role, prefix, children) => [{
  path: `/${prefix}`,
  component: () => import('@/layouts/AppShell.vue'),
  meta: { requiresAuth: true, role },
  children: [{ path: '', redirect: roleHome[role] }, ...children],
}]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/login' },
    { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { guestOnly: true } },

    ...workspaceRoutes('PATIENT', 'patient', [
      { path: 'doctors', name: 'patient-doctors', component: () => import('@/views/DoctorDirectoryView.vue'), meta: { title: '找医生' } },
      { path: 'doctors/:doctorId', name: 'patient-doctor-detail', component: () => import('@/views/DoctorDetailView.vue'), meta: { title: '医生详情' } },
      { path: 'orders', name: 'patient-orders', component: () => import('@/views/PatientOrdersView.vue'), meta: { title: '我的问诊' } },
      { path: 'consultations/:orderId?', name: 'patient-consultations', component: () => import('@/views/ConsultationView.vue'), meta: { title: '图文问诊' } },
    ]),

    ...workspaceRoutes('DOCTOR', 'doctor', [
      { path: 'orders', name: 'doctor-orders', component: () => import('@/views/DoctorOrdersView.vue'), meta: { title: '接诊工作台' } },
      { path: 'consultations/:orderId?', name: 'doctor-consultations', component: () => import('@/views/ConsultationView.vue'), meta: { title: '进行中问诊' } },
      { path: 'prescriptions', name: 'doctor-prescriptions', component: () => import('@/views/PrescriptionEditorView.vue'), meta: { title: '处方管理' } },
    ]),

    ...workspaceRoutes('PHARMACIST', 'pharmacist', [
      { path: 'review', name: 'pharmacist-review', component: () => import('@/views/PrescriptionReviewView.vue'), meta: { title: '审方队列' } },
      { path: 'dispense', name: 'pharmacist-dispense', component: () => import('@/views/PrescriptionDispenseView.vue'), meta: { title: '处方核销' } },
      { path: 'drugs', name: 'pharmacist-drugs', component: () => import('@/views/DrugCatalogView.vue'), meta: { title: '药品目录' } },
    ]),

    ...workspaceRoutes('ADMIN', 'admin', [
      { path: 'statistics', name: 'admin-statistics', component: () => import('@/views/AdminStatisticsView.vue'), meta: { title: '统计与审计' } },
      { path: 'refunds', name: 'admin-refunds', component: () => import('@/views/AdminRefundsView.vue'), meta: { title: '退款登记' } },
      { path: 'prescriptions', name: 'admin-prescriptions', component: () => import('@/views/AdminPrescriptionsView.vue'), meta: { title: '处方监管' } },
      { path: 'users', name: 'admin-users', component: () => import('@/views/AdminUsersView.vue'), meta: { title: '账号管理' } },
      { path: 'drugs', name: 'admin-drugs', component: () => import('@/views/DrugCatalogView.vue'), meta: { title: '药品目录' } },
    ]),

    { path: '/403', name: 'forbidden', component: () => import('@/views/ForbiddenView.vue') },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFoundView.vue') },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.name === 'patient-orders' && to.query.doctorId && auth.user?.role === 'PATIENT') {
    return { name: 'patient-doctors', query: { doctorId: to.query.doctorId }, replace: true }
  }
  if (to.meta.guestOnly && auth.isLoggedIn) return roleHome[auth.user.role] || '/login'
  if (to.meta.requiresAuth && !auth.isLoggedIn) return { name: 'login', query: { redirect: to.fullPath } }
  if (to.meta.role && auth.user?.role !== to.meta.role) return { name: 'forbidden' }
  return true
})

export default router
