<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { prescriptionApi } from '@/services/api'

const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const busy = ref(false)
const selected = ref(null)
const cursor = ref(-1)
const timeline = ref([])
const risks = ref([])
const approveComment = ref('')
const reason = ref('')
const error = ref('')
const detailError = ref('')
const notice = ref('')
const reasonBox = ref(null)
let selectionVersion = 0

const PAGE_SIZE = 20
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))
/** 机器预审是否命中高风险项：命中则「通过」必须填放行理由（后端同样校验）。 */
const hasRedRisk = computed(() => risks.value.some((risk) => risk.level === 'RED'))

async function load(nextPage = page.value, keepId = null) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    const data = await prescriptionApi.pharmacyQueue({ status: 'PENDING_REVIEW', page: nextPage, size: PAGE_SIZE })
    items.value = data.items
    total.value = data.total
    page.value = data.page
    const index = keepId ? items.value.findIndex((it) => String(it.id) === String(keepId)) : -1
    await open(index >= 0 ? index : 0)
  } catch (e) { error.value = e.message } finally { loading.value = false }
}

async function open(index) {
  if (!items.value.length) { selected.value = null; cursor.value = -1; return }
  cursor.value = Math.min(Math.max(index, 0), items.value.length - 1)
  const item = items.value[cursor.value]
  const token = ++selectionVersion
  selected.value = null
  timeline.value = []
  risks.value = []
  approveComment.value = ''
  detailError.value = ''
  notice.value = ''
  busy.value = true
  try {
    const detail = await prescriptionApi.detail(item.id)
    if (token !== selectionVersion) return
    selected.value = detail
    reason.value = detail.rejectReason || ''
    const [history, riskList] = await Promise.all([
      prescriptionApi.timeline(item.id),
      prescriptionApi.risks(item.id),
    ])
    if (token !== selectionVersion) return
    timeline.value = history
    risks.value = riskList || []
  } catch (e) { detailError.value = e.message } finally { if (token === selectionVersion) busy.value = false }
}

function move(delta) {
  if (!items.value.length || busy.value) return
  const next = Math.min(Math.max(cursor.value + delta, 0), items.value.length - 1)
  if (next !== cursor.value) open(next)
}

async function review(approve) {
  if (busy.value || selected.value?.status !== 'PENDING_REVIEW') return
  if (!approve && reason.value.trim().length < 10) {
    detailError.value = '驳回理由至少需要 10 个字'
    reasonBox.value?.focus()
    return
  }
  if (approve && hasRedRisk.value && approveComment.value.trim().length < 5) {
    detailError.value = '机器预审命中高风险项，请先填写放行理由（不少于 5 字）'
    return
  }
  const current = selected.value
  const nextId = items.value[cursor.value + 1]?.id
  busy.value = true
  detailError.value = ''
  notice.value = ''
  try {
    if (approve) await prescriptionApi.approve(current.id, current.version, approveComment.value.trim())
    else await prescriptionApi.reject(current.id, current.version, reason.value.trim())
    approveComment.value = ''
    notice.value = approve ? '已通过，处方进入待核销' : '已驳回，医生可修改后重新提交'
    await load(page.value, nextId)
  } catch (e) {
    detailError.value = e.status === 409 ? '处方状态或版本已变化，请重新加载后再操作' : e.message
  } finally { busy.value = false }
}

function onKey(event) {
  if (['INPUT', 'TEXTAREA', 'SELECT'].includes(event.target.tagName)) return
  if (event.metaKey || event.ctrlKey || event.altKey) return
  const key = event.key.toLowerCase()
  if (key === 'j' || key === 'arrowdown') { event.preventDefault(); move(1) }
  if (key === 'k' || key === 'arrowup') { event.preventDefault(); move(-1) }
  if (key === 'a') review(true)
  if (key === 'r') reasonBox.value?.focus()
}

function shortTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : '—'
}

onMounted(() => {
  load()
  window.addEventListener('keydown', onKey)
})
onUnmounted(() => window.removeEventListener('keydown', onKey))
</script>

<template>
  <div>
    <div class="page-header">
      <div>
        <p class="eyebrow">PHARMACY REVIEW</p>
        <h1>审方队列</h1>
        <p>左边是待审核队列，右边是处方全文；键盘 <kbd>J</kbd>/<kbd>K</kbd> 切换，<kbd>A</kbd> 通过，<kbd>R</kbd> 驳回。</p>
      </div>
      <div class="actions">
        <button class="btn btn-outline" :disabled="loading || busy" @click="load(page)">刷新队列</button>
      </div>
    </div>

    <p v-if="error" class="form-error" role="alert">{{ error }}</p>

    <div class="wb">
      <section class="card wb-side">
        <div class="card-head">
          <div><h2>待审核</h2><p>共 {{ total }} 张</p></div>
          <span class="badge badge-warn">{{ total }} 待处理</span>
        </div>

        <div v-if="loading && !items.length" class="empty-state"><p>正在加载处方…</p></div>
        <div v-else-if="!items.length" class="empty-state">
          <b>队列已清空</b>
          <p>没有待审核的处方了，去核销队列看看。</p>
        </div>

        <div v-else class="wb-list">
          <button
            v-for="(item, index) in items" :key="String(item.id)"
            class="wb-item" :class="{ active: index === cursor }"
            @click="open(index)"
          >
            <div class="wb-item-top">
              <span class="badge badge-plain badge-warn">待审核</span>
              <span class="wb-clock">{{ shortTime(item.submittedAt) }}</span>
            </div>
            <b>{{ item.prescriptionNo }}</b>
            <p>{{ item.diagnosis || '未填写诊断' }}</p>
            <div class="wb-item-foot">
              <small>患者 {{ item.patientId }} · 医生 {{ item.doctorId }}</small>
            </div>
          </button>
        </div>

        <div class="card-foot rv-pager">
          <button class="btn btn-outline btn-sm" :disabled="page <= 1 || loading || busy" @click="load(page - 1)">上一页</button>
          <span>{{ page }} / {{ totalPages }}</span>
          <button class="btn btn-outline btn-sm" :disabled="page >= totalPages || loading || busy" @click="load(page + 1)">下一页</button>
        </div>
      </section>

      <section class="card wb-main">
        <div v-if="!selected" class="empty-state">
          <b>队列为空</b>
          <p>没有可审核的处方。</p>
        </div>

        <template v-else>
          <header class="wb-head">
            <div>
              <span class="badge badge-plain badge-warn">{{ selected.status === 'PENDING_REVIEW' ? '待审核' : selected.status }}</span>
              <h2>{{ selected.prescriptionNo }}</h2>
              <p>订单 {{ selected.orderId }} · 患者 {{ selected.patientId }} · 医生 {{ selected.doctorId }} · 版本 v{{ selected.version }}</p>
            </div>
            <div class="wb-head-actions">
              <button class="btn btn-primary btn-sm" :disabled="busy" @click="review(true)">通过 <kbd>A</kbd></button>
              <button class="btn btn-outline btn-sm" :disabled="busy" @click="review(false)">驳回 <kbd>R</kbd></button>
            </div>
          </header>

          <p v-if="detailError" class="form-error" style="margin:0;padding:.7rem 1.4rem">{{ detailError }}</p>
          <p v-if="notice" class="wb-notice">{{ notice }}</p>

          <div class="wb-body">
            <dl class="kv">
              <dt>诊断</dt><dd>{{ selected.diagnosis || '未填写' }}</dd>
              <dt>总额</dt><dd><b>¥{{ selected.totalAmount }}</b></dd>
              <dt>提交时间</dt><dd>{{ shortTime(selected.submittedAt) }}</dd>
            </dl>

            <h3 class="wb-sub">药品明细</h3>
            <table class="data-table">
              <thead>
                <tr><th>药品</th><th>规格</th><th class="right">数量</th><th>用法用量</th><th class="right">天数</th><th class="right">单价</th><th class="right">小计</th></tr>
              </thead>
              <tbody>
                <tr v-for="(item, index) in selected.items" :key="index">
                  <td><b>{{ item.drugNameSnapshot }}</b></td>
                  <td class="mono">{{ item.specificationSnapshot }}</td>
                  <td class="right num">{{ item.quantity }}</td>
                  <td>{{ item.dosage }}</td>
                  <td class="right num">{{ item.days }}</td>
                  <td class="right num">¥{{ item.unitPriceSnapshot }}</td>
                  <td class="right num">¥{{ item.subtotal }}</td>
                </tr>
              </tbody>
            </table>

            <h3 class="wb-sub">机器预审</h3>
            <div v-if="!risks.length" class="risk-ok">未命中风险项</div>
            <ul v-else class="risk-list">
              <li v-for="risk in risks" :key="risk.code" :class="risk.level === 'RED' ? 'risk-red' : 'risk-amber'">
                <b>{{ risk.level === 'RED' ? '高风险' : '提示' }}</b>
                <span>{{ risk.message }}</span>
              </li>
            </ul>

            <label v-if="hasRedRisk" class="field" style="margin-top:.9rem">
              放行理由（命中高风险项时必填，不少于 5 字）
              <input v-model="approveComment" maxlength="255"
                     placeholder="例如：已电话核对患者既往使用无不良反应，知情同意后放行" />
            </label>

            <h3 class="wb-sub">驳回理由（至少 10 字，<kbd>R</kbd> 可直接跳到输入框）</h3>
            <textarea
              ref="reasonBox" v-model="reason" rows="3" class="rv-reason"
              placeholder="例如：阿莫西林用量超出成人常规剂量，请核对后重新开具。"
            ></textarea>
            <p class="rv-count" :class="{ bad: reason.trim().length > 0 && reason.trim().length < 10 }">{{ reason.trim().length }}/10</p>

            <h3 class="wb-sub">流转历史</h3>
            <div v-if="!timeline.length" class="rv-empty">暂无流转记录</div>
            <div v-else class="timeline">
              <div v-for="(entry, index) in timeline" :key="index" class="timeline-item">
                <b>{{ entry.action }} · {{ entry.fromStatus }} → {{ entry.toStatus }}</b>
                <small>{{ shortTime(entry.createdAt) }}<span v-if="entry.reason"> · {{ entry.reason }}</span></small>
              </div>
            </div>
          </div>
        </template>
      </section>
    </div>
  </div>
</template>
