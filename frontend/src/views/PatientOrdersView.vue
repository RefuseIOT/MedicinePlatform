<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { orderApi, prescriptionApi } from '@/services/api'
import { buildPrescriptionSlip, downloadPrescriptionPng } from '@/services/slip'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const orders = ref([])
const loading = ref(true)
const error = ref('')
const page = ref(Number(route.query.page) || 1)
const status = ref(typeof route.query.status === 'string' ? route.query.status : '')
const total = ref(0)
const size = 10
const creating = ref(Boolean(route.query.doctorId))
const form = reactive({ doctorId: String(route.query.doctorId || ''), illnessDescription: '' })
const submitting = ref(false)
const formError = ref('')
const actionError = ref('')
const notice = ref('')
const selected = ref(null)
const payPassword = ref('')
const cancelReason = ref('')

const slipOpen = ref(false)
const slip = ref(null)
const slipSvg = ref('')
const slipLoading = ref(false)
const slipError = ref('')

const STATUS = [
  { value: '', label: '全部' },
  { value: 'PENDING_PAYMENT', label: '待支付' },
  { value: 'PENDING_ACCEPT', label: '待接诊' },
  { value: 'IN_CONSULTATION', label: '问诊中' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' },
]
const statusLabel = Object.fromEntries(STATUS.map((s) => [s.value, s.label]))
const statusTone = {
  PENDING_PAYMENT: 'badge-warn', PENDING_ACCEPT: 'badge-warn', IN_CONSULTATION: 'badge-info',
  COMPLETED: 'badge-ok', CANCELLED: 'badge-danger',
}
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size)))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await orderApi.listMine({ status: status.value || undefined, page: page.value, size })
    orders.value = data?.items || []
    total.value = data?.total || 0
  } catch (e) { error.value = e.message } finally { loading.value = false }
}

function applyFilter(next) {
  status.value = next
  page.value = 1
  syncQuery()
}
function goPage(next) {
  page.value = Math.min(Math.max(next, 1), totalPages.value)
  syncQuery()
}
function syncQuery() {
  const query = { ...route.query }
  if (status.value) query.status = status.value
  else delete query.status
  if (page.value > 1) query.page = String(page.value)
  else delete query.page
  router.replace({ query })
}

async function createOrder() {
  formError.value = ''
  if (!form.doctorId) return (formError.value = '请选择医生后再发起问诊')
  const text = form.illnessDescription.trim()
  if (text.length < 10 || text.length > 500) return (formError.value = '病情描述需要 10–500 字')
  submitting.value = true
  try {
    const result = await orderApi.create({ doctorId: form.doctorId, illnessDescription: text })
    creating.value = false
    form.illnessDescription = ''
    selected.value = result
    notice.value = '订单已创建，请在右侧完成支付'
    await load()
  } catch (e) { formError.value = e.message } finally { submitting.value = false }
}

async function pay(order) {
  if (payPassword.value.length < 6) return (actionError.value = '请输入登录密码（至少 6 位）')
  submitting.value = true; actionError.value = ''; notice.value = ''
  try {
    selected.value = await orderApi.pay(order.id, { password: payPassword.value, version: order.version })
    payPassword.value = ''
    notice.value = '支付成功，订单已进入待接诊'
    await load()
  } catch (e) { actionError.value = e.message } finally { submitting.value = false }
}

async function cancel(order) {
  submitting.value = true; actionError.value = ''; notice.value = ''
  try {
    selected.value = await orderApi.cancel(order.id, { reason: cancelReason.value.trim(), version: order.version })
    cancelReason.value = ''
    notice.value = '订单已取消，已支付金额进入待退款'
    await load()
  } catch (e) { actionError.value = e.message } finally { submitting.value = false }
}

async function openSlip(order) {
  slipOpen.value = true
  slipLoading.value = true
  slipError.value = ''
  slip.value = null
  slipSvg.value = ''
  try {
    const data = await prescriptionApi.byOrder(order.id)
    slip.value = data
    slipSvg.value = buildPrescriptionSlip(data, {
      patientName: auth.user?.name,
      orderNo: order.orderNo,
      doctorName: `ID ${data.doctorId}`,
    })
  } catch (e) {
    slipError.value = e.status === 403 ? '这次问诊还没有可查看的处方' : e.message
  } finally { slipLoading.value = false }
}
async function saveSlip() {
  if (!slipSvg.value || !slip.value) return
  await downloadPrescriptionPng(slipSvg.value, `处方-${slip.value.prescriptionNo}.png`)
}
function printSlip() {
  window.print()
}

function open(order) { selected.value = order; actionError.value = ''; notice.value = ''; payPassword.value = ''; cancelReason.value = '' }
function shortTime(value) { return value ? String(value).replace('T', ' ').slice(5, 16) : '—' }

watch([status, page], load)
onMounted(load)
</script>

<template>
  <div>
    <div class="page-header">
      <div>
        <p class="eyebrow">MY CONSULTATIONS</p>
        <h1>我的问诊</h1>
        <p>从下单、支付、接诊到完成，一条时间线看全；问诊结束后可以查看并保存电子处方。</p>
      </div>
      <div class="actions">
        <RouterLink class="btn btn-outline" to="/patient/doctors">去找医生</RouterLink>
        <button class="btn btn-primary" @click="creating = !creating">{{ creating ? '收起' : '发起问诊' }}</button>
      </div>
    </div>

    <section v-if="creating" class="card" style="margin-bottom:1rem">
      <div class="card-head"><div><h2>填写问诊信息</h2><p>问诊费由后端按医生档案读取，前端改不了</p></div></div>
      <form class="card-body" @submit.prevent="createOrder">
        <div class="grid grid-2">
          <label class="field">医生 ID<input v-model="form.doctorId" placeholder="从医生目录选择后自动带过来" /></label>
          <label class="field">病情描述（10–500 字）
            <textarea v-model="form.illnessDescription" rows="3" maxlength="500" placeholder="主要症状、持续时间、既往用药"></textarea>
          </label>
        </div>
        <p v-if="formError" class="form-error">{{ formError }}</p>
        <button class="btn btn-primary" :disabled="submitting" style="margin-top:.8rem">{{ submitting ? '提交中…' : '创建待支付订单' }}</button>
      </form>
    </section>

    <div class="toolbar">
      <div class="segmented">
        <button v-for="item in STATUS" :key="item.value" :class="{ active: status === item.value }" @click="applyFilter(item.value)">{{ item.label }}</button>
      </div>
      <span class="grow"></span>
      <span class="mono">共 {{ total }} 条</span>
    </div>

    <p v-if="error" class="form-error" role="alert">{{ error }}</p>

    <section v-else-if="!loading && !orders.length" class="card">
      <div class="empty-state">
        <b>还没有问诊记录</b>
        <p>从医生目录选一位在线医生，发起第一次图文问诊。</p>
        <RouterLink class="btn btn-primary" to="/patient/doctors">去找医生</RouterLink>
      </div>
    </section>

    <section v-else class="card">
      <table class="data-table">
        <thead>
          <tr><th>订单号</th><th>病情</th><th>状态</th><th>金额</th><th>时间</th><th class="right">操作</th></tr>
        </thead>
        <tbody>
          <tr v-if="loading"><td colspan="6" class="mono">正在加载…</td></tr>
          <tr v-for="order in orders" :key="String(order.id)" @click="open(order)">
            <td><b>{{ order.orderNo }}</b><div class="mono">v{{ order.version }}</div></td>
            <td style="max-width:320px">{{ order.illnessDescription }}</td>
            <td><span class="badge badge-plain" :class="statusTone[order.status]">{{ statusLabel[order.status] || order.status }}</span></td>
            <td class="num">¥{{ order.consultationFee }}</td>
            <td class="mono">{{ shortTime(order.createdAt) }}</td>
            <td class="right">
              <button v-if="order.status === 'PENDING_PAYMENT'" class="btn btn-primary btn-sm" @click.stop="open(order)">去支付</button>
              <button v-else-if="['IN_CONSULTATION', 'COMPLETED'].includes(order.status)" class="btn btn-outline btn-sm" @click.stop="openSlip(order)">电子处方</button>
              <span v-else class="mono">—</span>
            </td>
          </tr>
        </tbody>
      </table>
      <div class="card-foot rv-pager">
        <button class="btn btn-outline btn-sm" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
        <span>{{ page }} / {{ totalPages }}</span>
        <button class="btn btn-outline btn-sm" :disabled="page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </section>

    <!-- 订单详情 -->
    <div v-if="selected" class="drawer-mask" @click.self="selected = null">
      <aside class="detail-drawer">
        <button class="drawer-close" @click="selected = null">×</button>
        <span class="badge badge-plain" :class="statusTone[selected.status]">{{ statusLabel[selected.status] || selected.status }}</span>
        <h2>{{ selected.orderNo }}</h2>
        <p class="drawer-id">订单 ID {{ selected.id }} · 版本 v{{ selected.version }}</p>

        <section><h3>病情描述</h3><p>{{ selected.illnessDescription }}</p></section>
        <section><h3>订单信息</h3>
          <dl class="kv">
            <dt>医生</dt><dd>ID {{ selected.doctorId }}</dd>
            <dt>问诊费</dt><dd>¥{{ selected.consultationFee }}</dd>
            <dt>退款</dt><dd>{{ selected.refundStatus }}</dd>
            <dt>创建</dt><dd>{{ shortTime(selected.createdAt) }}</dd>
          </dl>
        </section>

        <template v-if="selected.status === 'PENDING_PAYMENT'">
          <label class="field">登录密码（模拟支付）
            <input v-model="payPassword" type="password" placeholder="输入登录密码确认支付" />
          </label>
        </template>
        <template v-if="['PENDING_PAYMENT', 'PENDING_ACCEPT'].includes(selected.status)">
          <label class="field">取消原因（可留空）
            <input v-model="cancelReason" maxlength="255" placeholder="例如：暂时不需要了" />
          </label>
        </template>

        <p v-if="notice" class="wb-notice" style="margin:.8rem 0;padding:.7rem 1rem;border-radius:10px">{{ notice }}</p>
        <p v-if="actionError" class="form-error">{{ actionError }}</p>

        <div class="drawer-actions">
          <button v-if="selected.status === 'PENDING_PAYMENT'" class="btn btn-primary" :disabled="submitting" @click="pay(selected)">确认支付</button>
          <button v-if="['PENDING_PAYMENT', 'PENDING_ACCEPT'].includes(selected.status)" class="btn btn-outline" :disabled="submitting" @click="cancel(selected)">取消订单</button>
          <button v-if="['IN_CONSULTATION', 'COMPLETED'].includes(selected.status)" class="btn btn-outline" @click="openSlip(selected)">电子处方</button>
        </div>
      </aside>
    </div>

    <!-- 电子处方 -->
    <div v-if="slipOpen" class="modal-mask" @click.self="slipOpen = false">
      <div class="modal-card slip-modal">
        <header class="slip-head">
          <div><h2>电子处方</h2><p>可以保存成图片，或直接打印</p></div>
          <button class="drawer-close" style="position:static" @click="slipOpen = false">×</button>
        </header>
        <div v-if="slipLoading" class="empty-state"><p>正在生成处方…</p></div>
        <div v-else-if="slipError" class="empty-state"><b>{{ slipError }}</b><p>处方审核通过后这里才会有内容。</p></div>
        <div v-else class="slip-wrap" v-html="slipSvg"></div>
        <footer v-if="slipSvg" class="slip-actions">
          <button class="btn btn-primary" @click="saveSlip">保存为图片</button>
          <button class="btn btn-outline" @click="printSlip">打印 / 存 PDF</button>
        </footer>
      </div>
    </div>
  </div>
</template>
