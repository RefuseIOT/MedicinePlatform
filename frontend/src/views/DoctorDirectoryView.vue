<script setup>
import { onMounted, reactive, ref } from 'vue'
import { catalogApi } from '@/services/api'

const departments = ref([]), doctors = ref([]), loading = ref(true), error = ref('')
const pagination = reactive({ page: 1, size: 8, total: 0 })
const filter = reactive({ departmentId: '' })
async function loadDepartments() {
  try { departments.value = await catalogApi.departments() || [] } catch (e) { error.value = e.message }
}
async function loadDoctors(page = 1) {
  loading.value = true; error.value = ''
  try {
    const data = await catalogApi.doctors({ departmentId: filter.departmentId, page, size: pagination.size })
    doctors.value = data?.items || []; pagination.page = data?.page || page; pagination.total = data?.total || 0
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
function money(value) { return value == null ? '待定' : `¥${String(value)}` }
onMounted(async () => { await Promise.all([loadDepartments(), loadDoctors()]) })
</script>

<template>
  <div>
    <div class="page-heading"><div><p class="kicker green">医生目录</p><h1>选择合适的医生</h1><p>按科室筛选，查看医生擅长领域与在线状态。</p></div></div>
    <section class="filter-bar"><label>科室<select v-model="filter.departmentId" @change="loadDoctors(1)"><option value="">全部科室</option><option v-for="item in departments" :key="String(item.id)" :value="String(item.id)">{{ item.name }}</option></select></label><span>共 {{ pagination.total }} 位医生</span></section>
    <div v-if="error" class="notice error-notice"><b>加载失败</b><span>{{ error }}</span><button @click="loadDoctors()">重新加载</button></div>
    <div v-else-if="loading" class="loading-state"><i></i><p>正在加载医生信息…</p></div>
    <div v-else-if="!doctors.length" class="empty-state"><span>+</span><h2>暂无可问诊医生</h2><p>请切换科室或稍后再试。</p></div>
    <section v-else class="doctor-grid"><article v-for="doctor in doctors" :key="String(doctor.id)" class="doctor-card"><div class="doctor-top"><div class="doctor-avatar">{{ doctor.name?.slice(0,1) }}</div><span class="online" :class="{ off: !doctor.online }">{{ doctor.online ? '在线' : '离线' }}</span></div><h3>{{ doctor.name }} <small>{{ doctor.title }}</small></h3><p class="department">{{ doctor.departmentName }}</p><p class="specialty">{{ doctor.specialty || '暂无擅长领域介绍' }}</p><div class="doctor-bottom"><div><small>问诊费用</small><b>{{ money(doctor.consultationFee) }}</b></div><RouterLink :to="{ name: 'patient-orders', query: { doctorId: String(doctor.id) } }" :class="['primary-button','small', { disabled: !doctor.online }]">发起问诊</RouterLink></div></article></section>
    <div v-if="pagination.total > pagination.size" class="pager"><button :disabled="pagination.page <= 1" @click="loadDoctors(pagination.page - 1)">上一页</button><span>第 {{ pagination.page }} 页</span><button :disabled="pagination.page * pagination.size >= pagination.total" @click="loadDoctors(pagination.page + 1)">下一页</button></div>
  </div>
</template>
