<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  PlusOutlined,
  ReloadOutlined,
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { drugApi, orderApi, prescriptionApi } from '@/services/api'

const route = useRoute()
const orders = ref([]), drugs = ref([]), loading = ref(true), busy = ref(false), pending = ref(''), lookupBusy = ref(false)
const error = ref(''), lookupId = ref('')
const form = reactive({ id: '', prescriptionNo: '', orderId: '', patientId: '', patientName: '', status: 'DRAFT', version: '', diagnosis: '', rejectReason: '', totalAmount: '', items: [] })
const statusLabel = { DRAFT: '草稿', PENDING_REVIEW: '待药师审核', REJECTED: '已驳回', PENDING_DISPENSING: '待发药', DISPENSED: '已核销', CANCELLED: '已作废' }
const statusColor = { DRAFT: 'default', PENDING_REVIEW: 'processing', REJECTED: 'error', PENDING_DISPENSING: 'warning', DISPENSED: 'success', CANCELLED: 'default' }
const editable = computed(() => !form.id || ['DRAFT', 'REJECTED'].includes(form.status))

const orderOptions = computed(() => {
  const options = orders.value.map((order) => ({
    value: String(order.id),
    label: `${order.patientName || `患者 ${order.patientId}`} · ${order.orderNo}`,
  }))
  // 已加载的处方可能属于已结束的订单，补一条只读回显，避免下拉框显示空白
  if (form.orderId && !options.some((item) => item.value === String(form.orderId))) {
    options.unshift({
      value: String(form.orderId),
      label: `患者 ${form.patientName || form.patientId || '—'} · 订单 #${form.orderId}`,
    })
  }
  return options
})
const drugOptions = computed(() => drugs.value.map((drug) => ({
  value: String(drug.id),
  label: `${drug.name} · ${drug.specification} · ¥${drug.unitPrice}`,
})))

/**
 * 通用异常用量提示：不按单个药品硬编码上限，只提示明显像“多输一个 0”的数字。
 * 保存仍允许（后端机器预审会给 AMBER），但医生在编辑时立刻看到，避免粗心提交。
 */
const doseWarnings = computed(() => {
  const warnings = []
  form.items.forEach((item, index) => {
    const drug = drugs.value.find((entry) => String(entry.id) === String(item.drugId))
    const name = drug?.name || `第 ${index + 1} 行`
    const quantity = Number(item.quantity)
    const frequency = item.frequencyPerDay === null || item.frequencyPerDay === ''
      ? null : Number(item.frequencyPerDay)
    const singleDose = item.singleDose === null || item.singleDose === ''
      ? null : Number(item.singleDose)
    if (quantity > 99) warnings.push(`${name}：数量 ${quantity}，疑似多输一个 0（常规不超过 99）`)
    if (frequency != null && frequency > 6) warnings.push(`${name}：每日 ${frequency} 次，常规不超过 6 次`)
    if (singleDose != null && singleDose > 100) warnings.push(`${name}：单次剂量 ${singleDose}，请核对单位和剂量`)
  })
  return warnings
})

const columns = [
  { title: '#', key: 'index', width: 56, align: 'center' },
  { title: '药品', key: 'drugId', width: 260 },
  { title: '数量', key: 'quantity', width: 100 },
  { title: '单次剂量', key: 'singleDose', width: 120 },
  { title: '单位', key: 'doseUnit', width: 96 },
  { title: '每日次数', key: 'frequencyPerDay', width: 110 },
  { title: '用法用量', key: 'dosage', width: 240 },
  { title: '天数', key: 'days', width: 96 },
  { title: '操作', key: 'actions', width: 120, fixed: 'right', align: 'center' },
]

/** 明细行没有后端 ID，用本地递增 key 保证表格行的稳定渲染（不会进入 payload）。 */
let itemSeq = 0
function nextKey() { itemSeq += 1; return itemSeq }

function addItem() {
  if (form.items.length < 5) form.items.push({ key: nextKey(), drugId: '', quantity: 1, dosage: '', days: 1, singleDose: null, doseUnit: 'g', frequencyPerDay: null })
}
/** 结构化剂量填全时，自动算数量并拼出「用法用量」文本，两者不脱节。 */
function syncItem(item) {
  const dose = Number(item.singleDose)
  const freq = Number(item.frequencyPerDay)
  const days = Number(item.days)
  if (dose > 0 && freq > 0 && days > 0) {
    item.quantity = Math.ceil(dose * freq * days)
    item.dosage = `每次 ${dose}${item.doseUnit || ''}，每日 ${freq} 次，共 ${days} 天`
  }
}
function move(index, offset) { const next = index + offset; if (next < 0 || next >= form.items.length) return; [form.items[index], form.items[next]] = [form.items[next], form.items[index]] }
function payload() { return { diagnosis: form.diagnosis.trim(), items: form.items.map((item) => ({ drugId: String(item.drugId), quantity: Number(item.quantity), dosage: item.dosage.trim(), days: Number(item.days), singleDose: item.singleDose === '' || item.singleDose === null ? null : Number(item.singleDose), doseUnit: item.doseUnit || null, frequencyPerDay: item.frequencyPerDay === '' || item.frequencyPerDay === null ? null : Number(item.frequencyPerDay) })) } }
function validate({ forSubmit = false } = {}) {
  if (!form.id && !form.orderId) return '请选择 IN_CONSULTATION 订单'
  if (form.diagnosis.length > 500) return '诊断最多 500 字'
  if (forSubmit && !form.diagnosis.trim()) return '提交审核前必须填写诊断'
  if (form.items.length < 1 || form.items.length > 5) return '处方明细需要 1–5 条'
  if (new Set(form.items.map((item) => String(item.drugId))).size !== form.items.length) return '同一药品不能重复添加'
  if (form.items.some((item) => !item.drugId || item.quantity < 1 || item.quantity > 999 || !item.dosage.trim() || item.dosage.length > 255 || item.days < 1 || item.days > 30)) return '请完整填写药品、数量 1–999、用法用量和用药天数 1–30'
  if (form.items.some((item) => item.frequencyPerDay !== null && item.frequencyPerDay !== ''
    && (Number(item.frequencyPerDay) < 1 || Number(item.frequencyPerDay) > 6))) {
    return '每日次数需在 1–6 次之间，请核对是否多输了一个 0'
  }
  return ''
}
function hydrate(data) {
  Object.assign(form, { id: String(data.id), prescriptionNo: data.prescriptionNo, orderId: String(data.orderId), patientId: String(data.patientId), patientName: data.patientName || '', status: data.status, version: data.version, diagnosis: data.diagnosis || '', rejectReason: data.rejectReason || '', totalAmount: String(data.totalAmount || '0.00'), items: (data.items || []).map((item) => ({ key: nextKey(), drugId: String(item.drugId), quantity: item.quantity, dosage: item.dosage ?? '', days: item.days, singleDose: item.singleDose ?? null, doseUnit: item.doseUnit ?? 'g', frequencyPerDay: item.frequencyPerDay ?? null })) })
  lookupId.value = String(data.id)
}
function newDraft() {
  Object.assign(form, { id: '', prescriptionNo: '', orderId: '', patientId: '', patientName: '', status: 'DRAFT', version: '', diagnosis: '', rejectReason: '', totalAmount: '', items: [] })
  error.value = ''; lookupId.value = ''; addItem()
}
async function loadExisting() {
  if (!/^\d+$/.test(lookupId.value.trim())) return (error.value = '请输入数字处方 ID')
  busy.value = true; lookupBusy.value = true; error.value = ''
  try { hydrate(await prescriptionApi.detail(lookupId.value.trim())); message.success('处方详情已加载') }
  catch (e) { error.value = e.status === 404 ? '处方不存在或不属于当前医生' : e.message }
  finally { busy.value = false; lookupBusy.value = false }
}
async function saveDraft() {
  error.value = validate()
  if (error.value) return
  busy.value = true; pending.value = 'save'
  try {
    const isUpdate = Boolean(form.id)
    const data = isUpdate
      ? await prescriptionApi.updateDraft(form.id, { ...payload(), version: form.version })
      : await prescriptionApi.createDraft(form.orderId, payload())
    hydrate(data)
    message.success(isUpdate ? '处方草稿已保存' : '处方草稿已创建')
  } catch (e) { error.value = e.status === 409 ? `处方状态或版本已变化：${e.message}` : e.message }
  finally { busy.value = false; pending.value = '' }
}
async function submit() {
  error.value = validate({ forSubmit: true })
  if (error.value) return
  if (!form.id) { error.value = '请先保存草稿，再提交审核'; return }
  busy.value = true; pending.value = 'submit'
  try { hydrate(await prescriptionApi.submit(form.id, form.version)); message.success('处方已提交药师审核') }
  catch (e) { error.value = e.status === 409 ? `处方状态或版本已变化：${e.message}` : e.message }
  finally { busy.value = false; pending.value = '' }
}
async function load() {
  loading.value = true; error.value = ''
  try { const data = await orderApi.doctorList({ status: 'IN_CONSULTATION', page: 1, size: 100 }); orders.value = data?.items || [] } catch (e) { error.value = `订单加载失败：${e.message}` }
  try { const data = await drugApi.list({ status: 'ENABLED', page: 1, size: 100 }); drugs.value = data?.items || [] } catch (e) { error.value = `药品加载失败：${e.message}` }
  finally { loading.value = false }
  if (!form.items.length) addItem()
}
onMounted(async () => {
  await load()
  // 从接诊工作台带过来的订单：自动选中，不用再在下拉里找一遍
  const fromWorkbench = route.query.orderId
  if (fromWorkbench && !form.id) form.orderId = String(fromWorkbench)
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">处方草稿</h1>
        <p class="page-sub">
          创建、编辑、查询和提交均使用最新 S2 后端接口，version 原样回传用于乐观锁。
        </p>
      </div>
      <div class="page-actions">
        <a-button :loading="loading" :disabled="loading || busy" @click="load">
          <template #icon><ReloadOutlined /></template>
          刷新数据
        </a-button>
        <a-button type="primary" @click="newDraft">
          <template #icon><PlusOutlined /></template>
          新建草稿
        </a-button>
      </div>
    </div>

    <div class="toolbar">
      <a-input-search
        v-model:value="lookupId"
        class="lookup"
        placeholder="输入处方 ID 加载已有草稿或查看状态"
        enter-button="加载处方"
        :loading="lookupBusy"
        :disabled="busy"
        @search="loadExisting"
      />
    </div>

    <a-alert v-if="error" type="error" show-icon :message="error" class="page-alert" />
    <a-alert
      v-if="doseWarnings.length"
      type="warning"
      show-icon
      message="检测到疑似异常用药参数，请核对"
      :description="doseWarnings.join('；')"
      class="page-alert"
    />

    <div v-if="loading" class="loading-block">
      <a-typography-text type="secondary">正在加载订单和药品…</a-typography-text>
      <a-skeleton active :paragraph="{ rows: 8 }" />
    </div>

    <template v-else>
      <a-alert
        v-if="form.status === 'REJECTED'"
        type="error"
        show-icon
        class="page-alert"
      >
        <template #message>处方已被药师驳回</template>
        <template #description>
          <p class="reject-reason">{{ form.rejectReason || '后端未返回驳回原因' }}</p>
          <span>可修改诊断与明细后保存草稿，再重新提交审核。</span>
        </template>
      </a-alert>

      <!-- 基本信息 -->
      <a-card :bordered="false" title="基本信息">
        <template #extra>
          <a-tag :color="statusColor[form.status] || 'default'">
            {{ statusLabel[form.status] || form.status }}
          </a-tag>
        </template>

        <a-form layout="vertical" :model="form" @submit.prevent>
          <a-form-item label="进行中订单">
            <a-select
              v-model:value="form.orderId"
              :options="orderOptions"
              placeholder="请选择订单"
              show-search
              option-filter-prop="label"
              allow-clear
              :disabled="Boolean(form.id)"
            />
          </a-form-item>

          <a-descriptions
            v-if="form.id"
            :column="{ xs: 1, sm: 2, lg: 4 }"
            size="small"
            bordered
            class="meta"
          >
            <a-descriptions-item label="处方号">
              <span class="mono">{{ form.prescriptionNo }}</span>
            </a-descriptions-item>
            <a-descriptions-item label="处方 ID">{{ form.id }}</a-descriptions-item>
            <a-descriptions-item label="状态版本">
              <span class="mono">v{{ form.version }}</span>
            </a-descriptions-item>
            <a-descriptions-item label="总额">¥{{ form.totalAmount }}</a-descriptions-item>
          </a-descriptions>

          <a-form-item label="诊断">
            <a-textarea
              v-model:value="form.diagnosis"
              :rows="4"
              :maxlength="500"
              show-count
              :disabled="!editable"
              placeholder="草稿可暂留空，提交审核前必须填写"
            />
          </a-form-item>
        </a-form>
      </a-card>

      <!-- 处方明细：1–5 条，行内可编辑 -->
      <a-card :bordered="false">
        <template #title>
          <a-space :size="12" wrap>
            <span>处方明细</span>
            <a-typography-text type="secondary" class="section-hint">
              1–5 条；名称、规格和价格快照由后端生成
            </a-typography-text>
          </a-space>
        </template>
        <template #extra>
          <a-button :disabled="!editable || form.items.length >= 5" @click="addItem">
            <template #icon><PlusOutlined /></template>
            添加药品
          </a-button>
        </template>

        <a-table
          :columns="columns"
          :data-source="form.items"
          row-key="key"
          :pagination="false"
          :scroll="{ x: 1200 }"
          size="small"
          bordered
        >
          <template #bodyCell="{ column, record, index }">
            <template v-if="column.key === 'index'">{{ index + 1 }}</template>

            <template v-else-if="column.key === 'drugId'">
              <a-select
                v-model:value="record.drugId"
                class="w-full"
                :options="drugOptions"
                show-search
                option-filter-prop="label"
                placeholder="请选择药品"
                :disabled="!editable"
              />
            </template>

            <template v-else-if="column.key === 'quantity'">
              <a-input-number
                v-model:value="record.quantity"
                class="w-full"
                :min="1"
                :max="999"
                :disabled="!editable"
              />
            </template>

            <template v-else-if="column.key === 'singleDose'">
              <a-input-number
                v-model:value="record.singleDose"
                class="w-full"
                :min="0"
                :step="0.001"
                placeholder="如 0.5"
                :disabled="!editable"
                @change="syncItem(record)"
              />
            </template>

            <template v-else-if="column.key === 'doseUnit'">
              <a-input
                v-model:value="record.doseUnit"
                class="w-full"
                :maxlength="10"
                placeholder="g / mg"
                :disabled="!editable"
                @change="syncItem(record)"
              />
            </template>

            <template v-else-if="column.key === 'frequencyPerDay'">
              <a-input-number
                v-model:value="record.frequencyPerDay"
                class="w-full"
                :min="1"
                :max="99"
                placeholder="如 3"
                :disabled="!editable"
                @change="syncItem(record)"
              />
            </template>

            <template v-else-if="column.key === 'dosage'">
              <a-input
                v-model:value="record.dosage"
                :maxlength="255"
                placeholder="用法用量"
                :disabled="!editable"
              />
            </template>

            <template v-else-if="column.key === 'days'">
              <a-input-number
                v-model:value="record.days"
                class="w-full"
                :min="1"
                :max="30"
                :disabled="!editable"
              />
            </template>

            <template v-else-if="column.key === 'actions'">
              <a-space :size="0">
                <a-button
                  type="text"
                  size="small"
                  aria-label="上移"
                  :disabled="!editable || index === 0"
                  @click="move(index, -1)"
                >
                  <template #icon><ArrowUpOutlined /></template>
                </a-button>
                <a-button
                  type="text"
                  size="small"
                  aria-label="下移"
                  :disabled="!editable || index === form.items.length - 1"
                  @click="move(index, 1)"
                >
                  <template #icon><ArrowDownOutlined /></template>
                </a-button>
                <a-button
                  type="text"
                  size="small"
                  danger
                  aria-label="删除"
                  :disabled="!editable || form.items.length === 1"
                  @click="form.items.splice(index, 1)"
                >
                  <template #icon><DeleteOutlined /></template>
                </a-button>
              </a-space>
            </template>
          </template>

          <template #emptyText>
            <a-empty description="还没有明细，先添加一条药品" />
          </template>
        </a-table>
      </a-card>

      <div class="form-actions">
        <a-button
          :disabled="!editable || busy"
          :loading="pending === 'save'"
          @click="saveDraft"
        >
          {{ form.id ? '保存草稿' : '创建草稿' }}
        </a-button>
        <a-button
          type="primary"
          :disabled="!editable || busy"
          :loading="pending === 'submit'"
          @click="submit"
        >
          提交药师审核
        </a-button>
      </div>

      <a-typography-paragraph type="secondary" class="form-tip">
        当前后端只提供按 ID 查询，尚无医生处方列表接口；已驳回处方可保存修改并重新提交审核。
      </a-typography-paragraph>
    </template>
  </div>
</template>

<style scoped>
.lookup {
  width: 100%;
  max-width: 420px;
}

.page-alert {
  margin-bottom: 0;
}

.reject-reason {
  margin: 0 0 4px;
  white-space: pre-wrap;
}

.meta {
  margin-bottom: 24px;
}

.section-hint {
  font-size: 12px;
}

.w-full {
  width: 100%;
}

.loading-block {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

.form-tip {
  margin: 0;
  font-size: 12px;
}
</style>
