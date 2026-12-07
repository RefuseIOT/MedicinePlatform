<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { adminApi, catalogApi } from '@/services/api'

const users = ref([]), departments = ref([]), loading = ref(true), error = ref(''), keyword = ref(''), role = ref(''), status = ref('')
const creating = ref(false), submitting = ref(false), formError = ref(''), notice = ref('')
const form = reactive({ phone: '', password: '123456', name: '', role: 'DOCTOR', departmentId: '', title: '', specialty: '', consultationFee: '30.00', introduction: '', online: true })
const counts = computed(() => ({ DOCTOR: users.value.filter((u) => u.role === 'DOCTOR').length, PHARMACIST: users.value.filter((u) => u.role === 'PHARMACIST').length, ADMIN: users.value.filter((u) => u.role === 'ADMIN').length }))
const roleLabel = { PATIENT: '患者', DOCTOR: '医生', PHARMACIST: '药师', ADMIN: '管理员' }

async function load() { loading.value = true; error.value = ''; try { const data = await adminApi.users({ keyword: keyword.value, role: role.value, status: status.value, page: 1, size: 50 }); users.value = data?.items || [] } catch (e) { error.value = e.message } finally { loading.value = false } }
async function loadDepartments() { try { const data = await catalogApi.departments(); departments.value = data?.items || data || [] } catch { departments.value = [] } }
async function createUser() {
  formError.value = ''; notice.value = ''
  if (!/^1[3-9]\d{9}$/.test(form.phone)) return (formError.value = '请输入正确的 11 位手机号')
  if (form.password.length < 6) return (formError.value = '密码至少 6 位')
  if (!form.name.trim()) return (formError.value = '请输入姓名')
  if (form.role === 'DOCTOR' && !form.departmentId) return (formError.value = '医生必须选择科室')
  submitting.value = true
  try { const body = { ...form, departmentId: form.role === 'DOCTOR' ? form.departmentId : null, consultationFee: form.role === 'DOCTOR' ? form.consultationFee : null }; await adminApi.createUser(body); notice.value = '账号创建成功，数据已保存到后端。'; creating.value = false; await load() } catch (e) { formError.value = e.message } finally { submitting.value = false }
}
async function toggle(user) { try { await adminApi.updateUserStatus(user.id, user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'); notice.value = '账号状态已更新。'; await load() } catch (e) { error.value = e.message } }
async function reset(user) { const password = window.prompt(`为 ${user.name} 设置新密码（至少 6 位）`, '123456'); if (!password) return; try { await adminApi.resetPassword(user.id, password); notice.value = '密码已重置。' } catch (e) { error.value = e.message } }
onMounted(() => { load(); loadDepartments() })
</script>

<template>
  <div><div class="page-heading split"><div><p class="kicker green">真实接口联调</p><h1>账号管理</h1><p>医生、药师和管理员账号只能由管理员创建。</p></div><button class="primary-button" @click="creating = !creating">{{ creating ? '取消' : '＋ 新增人员账号' }}</button></div>
    <div class="live-banner"><b>已连接真实接口</b><span>创建医生时，后端会在同一事务中写入用户和医生档案。</span></div>
    <section class="metric-strip"><article><b>{{ counts.DOCTOR }}</b><span>当前页医生</span></article><article><b>{{ counts.PHARMACIST }}</b><span>当前页药师</span></article><article><b>{{ counts.ADMIN }}</b><span>当前页管理员</span></article></section>
    <section v-if="creating" class="form-card"><h2>新增人员账号</h2><p>患者不在此创建；患者使用公开注册功能。</p><form class="admin-form" @submit.prevent="createUser"><label>角色<select v-model="form.role"><option value="DOCTOR">医生</option><option value="PHARMACIST">药师</option><option value="ADMIN">管理员</option></select></label><label>姓名<input v-model="form.name" placeholder="真实姓名" /></label><label>手机号<input v-model="form.phone" maxlength="11" placeholder="11 位手机号" /></label><label>初始密码<input v-model="form.password" type="password" /></label><template v-if="form.role === 'DOCTOR'"><label>科室<select v-model="form.departmentId"><option value="">请选择</option><option v-for="item in departments" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select></label><label>职称<input v-model="form.title" placeholder="如：主治医师" /></label><label>擅长领域<input v-model="form.specialty" placeholder="如：呼吸系统常见病" /></label><label>问诊费<input v-model="form.consultationFee" inputmode="decimal" /></label></template><p v-if="formError" class="form-error">{{ formError }}</p><button class="primary-button" :disabled="submitting">{{ submitting ? '正在创建…' : '创建账号' }}</button></form></section>
    <div v-if="notice" class="toast-success">✓ {{ notice }}</div>
    <div class="business-toolbar standalone"><div class="search-box"><span>⌕</span><input v-model="keyword" placeholder="搜索姓名或手机号" @keyup.enter="load" /></div><select v-model="role" @change="load"><option value="">全部角色</option><option value="DOCTOR">医生</option><option value="PHARMACIST">药师</option><option value="ADMIN">管理员</option></select><select v-model="status" @change="load"><option value="">全部状态</option><option value="ACTIVE">正常</option><option value="DISABLED">已停用</option></select><button class="secondary-button" @click="load">查询</button></div>
    <div v-if="error" class="notice error-notice"><b>账号接口暂不可用</b><span>{{ error }}</span><button @click="load">重试</button></div><div v-else-if="loading" class="loading-state"><i></i><p>正在读取账号…</p></div><div v-else-if="!users.length" class="empty-state"><span>+</span><h2>没有匹配账号</h2></div>
    <section v-else class="user-list"><article v-for="user in users" :key="String(user.id)"><div class="user-main"><span class="doctor-avatar">{{ user.name?.slice(0,1) }}</span><div><h3>{{ user.name }}</h3><p>{{ roleLabel[user.role] }} · {{ user.phoneMasked }}</p></div></div><span class="status-pill" :class="user.status === 'ACTIVE' ? 'success' : 'muted'">{{ user.status === 'ACTIVE' ? '正常' : '已停用' }}</span><div class="inline-actions"><button class="secondary-button" @click="reset(user)">重置密码</button><button class="secondary-button" @click="toggle(user)">{{ user.status === 'ACTIVE' ? '停用' : '启用' }}</button></div></article></section>
  </div>
</template>
