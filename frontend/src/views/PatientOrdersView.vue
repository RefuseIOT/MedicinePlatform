<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { orderApi } from '@/services/api'

const route = useRoute()
const orders = ref([]), loading = ref(true), error = ref(''), creating = ref(Boolean(route.query.doctorId))
const form = reactive({ doctorId: String(route.query.doctorId || ''), illnessDescription: '' })
const submitting = ref(false), formError = ref(''), actionError = ref(''), notice = ref(''), selected = ref(null)
const statusLabel = { PENDING_PAYMENT: '待支付', PENDING_ACCEPT: '待接诊', IN_CONSULTATION: '问诊中', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDING: '退款中', REFUNDED: '已退款' }

async function load() {
  loading.value = true; error.value = ''
  try { const data = await orderApi.listMine({ page: 1, size: 20 }); orders.value = data?.items || [] }
  catch (e) { error.value = e.message }
  finally { loading.value = false }
}
async function createOrder() {
  formError.value = ''
  if (!form.doctorId) return (formError.value = '请选择医生后再发起问诊')
  if (form.illnessDescription.trim().length < 10 || form.illnessDescription.trim().length > 500) return (formError.value = '病情描述需要 10–500 字')
  submitting.value = true
  try { const result = await orderApi.create({ doctorId: form.doctorId, illnessDescription: form.illnessDescription.trim() }); creating.value = false; form.illnessDescription = ''; selected.value = result; notice.value = '订单创建成功，请完成支付。'; await load() }
  catch (e) { formError.value = e.message }
  finally { submitting.value = false }
}
async function pay(order) {
  const password = window.prompt('请输入登录密码确认模拟支付')
  if (password === null) return
  actionError.value = ''; notice.value = ''; submitting.value = true
  try { selected.value = await orderApi.pay(order.id, { password, version: order.version }); notice.value = '支付成功，订单已进入待接诊队列。'; await load() }
  catch (e) { actionError.value = e.message }
  finally { submitting.value = false }
}
async function cancel(order) {
  const reason = window.prompt('请输入取消原因（可留空）', '')
  if (reason === null) return
  actionError.value = ''; notice.value = ''; submitting.value = true
  try { selected.value = await orderApi.cancel(order.id, { reason: reason.trim(), version: order.version }); notice.value = '订单已取消；已支付订单将进入待退款状态。'; await load() }
  catch (e) { actionError.value = e.message }
  finally { submitting.value = false }
}
function open(order) { selected.value = order; actionError.value = ''; notice.value = '' }
onMounted(load)
</script>

<template>
  <div>
    <div class="page-heading split"><div><p class="kicker green">真实接口联调</p><h1>我的问诊</h1><p>查看从创建、支付、接诊到完成的全过程。</p></div><button class="primary-button" @click="creating = !creating">{{ creating ? '取消' : '发起问诊' }}</button></div>
    <div class="live-banner"><b>已连接真实接口</b><span>订单状态和版本来自数据库；支付与取消操作会保存真实结果。</span></div>
    <section v-if="creating" class="form-card"><h2>填写问诊信息</h2><p>医生 ID 来自医生目录；问诊费由后端读取医生档案，前端不能修改。</p><form @submit.prevent="createOrder"><label>医生 ID<input v-model="form.doctorId" placeholder="请先从医生目录选择医生" /></label><label>病情描述<textarea v-model="form.illnessDescription" maxlength="500" rows="5" placeholder="请描述主要症状、持续时间及相关病史（10–500 字）"></textarea><small>{{ form.illnessDescription.length }}/500</small></label><p v-if="formError" class="form-error">{{ formError }}</p><button class="primary-button" :disabled="submitting">{{ submitting ? '正在提交…' : '创建待支付订单' }}</button></form></section>
    <div v-if="error" class="notice error-notice"><b>订单接口暂不可用</b><span>{{ error }}</span><button @click="load">重试</button></div>
    <div v-else-if="loading" class="loading-state"><i></i><p>正在加载订单…</p></div>
    <div v-else-if="!orders.length" class="empty-state"><span>+</span><h2>还没有问诊记录</h2><p>从医生目录选择在线医生，开始第一次问诊。</p><RouterLink class="primary-button link-button" to="/patient/doctors">去找医生</RouterLink></div>
    <section v-else class="order-list"><article v-for="order in orders" :key="String(order.id)" class="clickable" @click="open(order)"><div><span class="status-chip">{{ statusLabel[order.status] || order.status }}</span><h3>{{ order.orderNo || '在线问诊' }}</h3><p>{{ order.illnessDescription || '暂无病情描述' }}</p><small>医生 ID {{ order.doctorId }} · 版本 {{ order.version }}</small></div><div class="order-meta"><small>{{ order.createdAt || '创建时间待返回' }}</small><b>¥{{ String(order.consultationFee || '0.00') }}</b></div></article></section>
    <div v-if="selected" class="drawer-mask" @click.self="selected = null"><aside class="detail-drawer"><button class="drawer-close" @click="selected = null">×</button><p class="kicker green">订单详情</p><h2>{{ selected.orderNo }}</h2><p class="drawer-id">订单 ID {{ selected.id }}</p><div class="drawer-status"><span>当前状态</span><i class="status-pill warning">{{ statusLabel[selected.status] || selected.status }}</i></div><section><h3>病情描述</h3><p>{{ selected.illnessDescription || '暂无病情描述' }}</p></section><section><h3>问诊信息</h3><p>医生 ID：{{ selected.doctorId }}<br>问诊费：¥{{ selected.consultationFee }}<br>当前版本：{{ selected.version }}<br>退款状态：{{ selected.refundStatus || '无' }}</p></section><div v-if="notice" class="toast-success">✓ {{ notice }}</div><p v-if="actionError" class="form-error">{{ actionError }}</p><div class="drawer-actions"><button v-if="selected.status === 'PENDING_PAYMENT'" class="primary-button" :disabled="submitting" @click="pay(selected)">确认支付</button><button v-if="['PENDING_PAYMENT','PENDING_ACCEPT'].includes(selected.status)" class="secondary-button" :disabled="submitting" @click="cancel(selected)">取消订单</button></div><small class="drawer-tip">写操作会携带当前 version；若其他人已更新订单，后端会返回状态冲突。</small></aside></div>
  </div>
</template>
