import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

export const roleHome = { PATIENT: '/patient/overview', DOCTOR: '/doctor/overview', PHARMACIST: '/pharmacist/overview', ADMIN: '/admin/overview' }

const workspaceRoutes = (role, prefix) => [{
  path: `/${prefix}`,
  component: () => import('@/layouts/AppShell.vue'),
  meta: { requiresAuth: true, role },
  children: [
    { path: '', redirect: `/${prefix}/overview` },
    { path: 'overview', name: `${prefix}-overview`, component: () => import('@/views/OverviewView.vue') },
    ...(role === 'PATIENT' ? [
      { path: 'doctors', name: 'patient-doctors', component: () => import('@/views/DoctorDirectoryView.vue') },
      { path: 'orders', name: 'patient-orders', component: () => import('@/views/PatientOrdersView.vue') },
      { path: 'consultations/:orderId?', name: 'patient-consultations', component: () => import('@/views/ConsultationView.vue') },
    ] : []),
    ...(role === 'DOCTOR' ? [
      { path: 'orders', name: 'doctor-orders', component: () => import('@/views/DoctorOrdersView.vue') },
      { path: 'consultations/:orderId?', name: 'doctor-consultations', component: () => import('@/views/ConsultationView.vue') },
      { path: 'prescriptions', name: 'doctor-prescriptions', component: () => import('@/views/PrescriptionEditorView.vue') },
    ] : []),
    ...(role === 'PHARMACIST' ? [
      { path: 'dispense', name: 'pharmacist-dispense', component: () => import('@/views/PrescriptionDispenseView.vue') },
      { path: 'review', name: 'pharmacist-review', component: () => import('@/views/PrescriptionReviewView.vue') },
      { path: 'drugs', name: 'pharmacist-drugs', component: () => import('@/views/DrugCatalogView.vue') },
    ] : []),
    ...(role === 'ADMIN' ? [
      { path: 'statistics', name: 'admin-statistics', component: () => import('@/views/AdminStatisticsView.vue') },
      { path: 'users', name: 'admin-users', component: () => import('@/views/AdminUsersView.vue') },
      { path: 'drugs', name: 'admin-drugs', component: () => import('@/views/DrugCatalogView.vue') },
    ] : []),
    { path: ':module', name: `${prefix}-module`, component: () => import('@/views/ModuleView.vue'), meta: { requiresAuth: true, role } },
  ],
}]

const router = createRouter({ history: createWebHistory(import.meta.env.BASE_URL), routes: [
  { path: '/', redirect: '/login' },
  { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { guestOnly: true } },
  ...workspaceRoutes('PATIENT', 'patient'), ...workspaceRoutes('DOCTOR', 'doctor'),
  ...workspaceRoutes('PHARMACIST', 'pharmacist'), ...workspaceRoutes('ADMIN', 'admin'),
  { path: '/403', name: 'forbidden', component: () => import('@/views/ForbiddenView.vue') },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFoundView.vue') },
] })

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.guestOnly && auth.isLoggedIn) return roleHome[auth.user.role] || '/login'
  if (to.meta.requiresAuth && !auth.isLoggedIn) return { name: 'login', query: { redirect: to.fullPath } }
  if (to.meta.role && auth.user?.role !== to.meta.role) return { name: 'forbidden' }
  return true
})
export default router
