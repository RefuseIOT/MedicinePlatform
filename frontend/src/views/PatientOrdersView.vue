<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { orderApi } from '@/services/api'

const route = useRoute(), orders = ref([]), loading = ref(true), error = ref(''), creating = ref(Boolean(route.query.doctorId))
const form = reactive({ doctorId: String(route.query.doctorId || ''), illnessDescription: '' })
const submitting = ref(false), formError = ref('')
const statusLabel = { PENDING_PAYMENT: '待支付', PENDING_ACCEPT: '待接诊', IN_CONSULTATION: '问诊中', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退款' }
async function load() { loading.value = true; error.value = ''; try { const data = await orderApi.listMine({ page: 1, size: 20 }); orders.value = data?.items || [] } catch (e) { error.value = e.message } finally { loading.value = false } }
async function createOrder() {
  formError.value = ''
  if (!form.doctorId) return (formError.value = '请选择医生后再发起问诊')
  if (form.illnessDescription.trim().length < 10 || form.illnessDescription.trim().length > 500) return (formError.value = '病情描述需要 10–500 字')
  submitting.value = true
  try { await orderApi.create({ doctorId: form.doctorId, illnessDescription: form.illnessDescription.trim() }); creating.value = false; form.illnessDescription = ''; await load() } catch (e) { formError.value = e.message } finally { submitting.value = false }
}
onMounted(load)
</script>

<template>
  <div><div class="page-heading split"><div><p class="kicker green">问诊订单</p><h1>我的问诊</h1><p>查看从支付、接诊到完成的全过程。</p></div><button class="primary-button" @click="creating = !creating">{{ creating ? '取消' : '发起问诊' }}</button></div>
    <section v-if="creating" class="form-card"><h2>填写问诊信息</h2><p>医生 ID 来自医生目录；病情信息仅用于本次问诊。</p><form @submit.prevent="createOrder"><label>医生 ID<input v-model="form.doctorId" placeholder="请先从医生目录选择医生" /></label><label>病情描述<textarea v-model="form.illnessDescription" maxlength="500" rows="5" placeholder="请描述主要症状、持续时间及相关病史（10–500 字）"></textarea><small>{{ form.illnessDescription.length }}/500</small></label><p v-if="formError" class="form-error">{{ formError }}</p><button class="primary-button" :disabled="submitting">{{ submitting ? '正在提交…' : '创建待支付订单' }}</button></form></section>
    <div v-if="error" class="notice error-notice"><b>订单接口暂不可用</b><span>{{ error }}</span><button @click="load">重试</button></div>
    <div v-else-if="loading" class="loading-state"><i></i><p>正在加载订单…</p></div>
    <div v-else-if="!orders.length" class="empty-state"><span>+</span><h2>还没有问诊记录</h2><p>从医生目录选择在线医生，开始第一次问诊。</p><RouterLink class="primary-button link-button" to="/patient/doctors">去找医生</RouterLink></div>
    <section v-else class="order-list"><article v-for="order in orders" :key="String(order.id)"><div><span class="status-chip">{{ statusLabel[order.status] || order.status }}</span><h3>{{ order.doctorName || '在线问诊' }}</h3><p>{{ order.illnessDescription }}</p></div><div class="order-meta"><small>订单号 {{ order.orderNo || order.id }}</small><b>¥{{ String(order.consultationFee || order.amount || '0.00') }}</b></div></article></section>
  </div>
</template>
