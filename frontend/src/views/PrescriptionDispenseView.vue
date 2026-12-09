<script setup>
import { computed, onMounted, ref } from 'vue'
import { prescriptionApi } from '@/services/api'
import { buildTransferSlip, downloadPrescriptionPng } from '@/services/slip'

const items = ref([])
const selected = ref(null)
const cursor = ref(-1)
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const confirmed = ref(false)
const voucherNo = ref('')
const slipOpen = ref(false)
const slipSvg = ref('')

const PAGE_SIZE = 20
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))

async function load(next = page.value) {
  busy.value = true
  error.value = ''
  try {
    const data = await prescriptionApi.pharmacyQueue({ status: 'PENDING_DISPENSING', page: next, size: PAGE_SIZE })
    items.value = data.items || []
    page.value = data.page
    total.value = data.total
    if (items.value.length) await open(0)
    else { selected.value = null; cursor.value = -1 }
  } catch (e) { error.value = e.message } finally { busy.value = false }
}

async function open(index) {
  if (!items.value.length) return
  cursor.value = Math.min(Math.max(index, 0), items.value.length - 1)
  const row = items.value[cursor.value]
  busy.value = true
  error.value = ''
  notice.value = ''
  confirmed.value = false
  voucherNo.value = ''
  selected.value = null
  try { selected.value = await prescriptionApi.detail(row.id) } catch (e) { error.value = e.message } finally { busy.value = false }
}

async function dispense() {
  if (busy.value || !confirmed.value || selected.value?.status !== 'PENDING_DISPENSING') return
  busy.value = true
  error.value = ''
  try {
    selected.value = await prescriptionApi.dispense(
      selected.value.id, selected.value.version, voucherNo.value.trim(),
    )
    // 幂等：重复提交时后端返回首次结果，状态仍是已核销，这里如实提示
    notice.value = selected.value.status === 'DISPENSED'
      ? '已核销（重复提交时返回首次结果，不会产生第二条核销记录）'
      : `核销结果：${selected.value.status}`
    confirmed.value = false
    await load(page.value)
  } catch (e) {
    error.value = e.status === 409 ? `核销失败，请刷新后重试：${e.message}` : e.message
  } finally { busy.value = false }
}

function openSlip() {
  if (!selected.value) return
  slipSvg.value = buildTransferSlip(selected.value, { pharmacy: '合作药房（线下）' })
  slipOpen.value = true
}
async function saveSlip() {
  if (!slipSvg.value || !selected.value) return
  await downloadPrescriptionPng(slipSvg.value, `流转单-${selected.value.prescriptionNo}.png`)
}
function printSlip() { window.print() }
function shortTime(value) { return value ? String(value).replace('T', ' ').slice(5, 16) : '—' }
onMounted(() => load())
</script>

<template>
  <div>
    <div class="page-header">
      <div>
        <p class="eyebrow">DISPENSING</p>
        <h1>处方核销</h1>
        <p>处方审核通过后以流转单出站给药房，药房实际发药后由药师在这里代录核销。</p>
      </div>
      <div class="actions">
        <button class="btn btn-outline" :disabled="busy" @click="load(page)">刷新队列</button>
      </div>
    </div>

    <p v-if="error" class="form-error" role="alert">{{ error }}</p>

    <div class="wb">
      <section class="card wb-side">
        <div class="card-head">
          <div><h2>待核销</h2><p>共 {{ total }} 张</p></div>
          <span class="badge badge-info">{{ total }} 待处理</span>
        </div>

        <div v-if="busy && !items.length" class="empty-state"><p>正在加载…</p></div>
        <div v-else-if="!items.length" class="empty-state">
          <b>没有待核销的处方</b>
          <p>审方通过的处方会出现在这里。</p>
        </div>

        <div v-else class="wb-list">
          <button
            v-for="(item, index) in items" :key="String(item.id)"
            class="wb-item" :class="{ active: index === cursor }"
            @click="open(index)"
          >
            <div class="wb-item-top">
              <span class="badge badge-plain badge-info">待核销</span>
              <span class="wb-clock">{{ shortTime(item.validUntil) }} 止</span>
            </div>
            <b>{{ item.prescriptionNo }}</b>
            <p>{{ item.diagnosis || '未填写诊断' }}</p>
            <div class="wb-item-foot"><small>患者 {{ item.patientId }} · 医生 {{ item.doctorId }}</small></div>
          </button>
        </div>

        <div class="card-foot rv-pager">
          <button class="btn btn-outline btn-sm" :disabled="page <= 1 || busy" @click="load(page - 1)">上一页</button>
          <span>{{ page }} / {{ totalPages }}</span>
          <button class="btn btn-outline btn-sm" :disabled="page >= totalPages || busy" @click="load(page + 1)">下一页</button>
        </div>
      </section>

      <section class="card wb-main">
        <div v-if="!selected" class="empty-state"><b>没有选中的处方</b><p>左边选一张待核销处方。</p></div>
        <template v-else>
          <header class="wb-head">
            <div>
              <span class="badge badge-plain badge-info">待核销</span>
              <h2>{{ selected.prescriptionNo }}</h2>
              <p>患者 {{ selected.patientId }} · 开方医生 {{ selected.doctorId }} · 有效期至 {{ shortTime(selected.validUntil) }}</p>
            </div>
            <div class="wb-head-actions">
              <button class="btn btn-outline btn-sm" @click="openSlip">流转单</button>
            </div>
          </header>

          <p v-if="notice" class="wb-notice">{{ notice }}</p>

          <div class="wb-body">
            <dl class="kv">
              <dt>诊断</dt><dd>{{ selected.diagnosis || '未填写' }}</dd>
              <dt>总额</dt><dd><b>¥{{ selected.totalAmount }}</b></dd>
            </dl>

            <h3 class="wb-sub">药品明细</h3>
            <table class="data-table">
              <thead><tr><th>药品</th><th>规格</th><th class="right">数量</th><th>用法用量</th><th class="right">天数</th></tr></thead>
              <tbody>
                <tr v-for="(item, index) in selected.items" :key="index">
                  <td><b>{{ item.drugNameSnapshot }}</b></td>
                  <td class="mono">{{ item.specificationSnapshot }}</td>
                  <td class="right num">{{ item.quantity }}</td>
                  <td>{{ item.dosage }}</td>
                  <td class="right num">{{ item.days }}</td>
                </tr>
              </tbody>
            </table>

            <h3 class="wb-sub">核销登记</h3>
            <div class="grid grid-2">
              <label class="field">药房发药单号（核销凭证）
                <input v-model="voucherNo" maxlength="64" placeholder="例如 PH-2026-0001" />
              </label>
              <label class="field">确认
                <span class="wb-check">
                  <input v-model="confirmed" type="checkbox" />已核对患者身份、处方与实发药品
                </span>
              </label>
            </div>
            <div class="drawer-actions">
              <button class="btn btn-primary" :disabled="busy || !confirmed" @click="dispense">确认核销</button>
            </div>
          </div>
        </template>
      </section>
    </div>

    <div v-if="slipOpen" class="modal-mask" @click.self="slipOpen = false">
      <div class="modal-card">
        <header class="slip-head">
          <div><h2>处方流转单</h2><p>药房凭单发药，实际发药后回来代录核销</p></div>
          <button class="drawer-close" style="position:static" @click="slipOpen = false">×</button>
        </header>
        <div class="slip-wrap" v-html="slipSvg"></div>
        <footer class="slip-actions">
          <button class="btn btn-primary" @click="saveSlip">保存为图片</button>
          <button class="btn btn-outline" @click="printSlip">打印 / 存 PDF</button>
        </footer>
      </div>
    </div>
  </div>
</template>
