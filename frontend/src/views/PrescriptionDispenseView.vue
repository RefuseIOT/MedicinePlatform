<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { prescriptionApi } from '@/services/api'
import { buildTransferSlip, downloadPrescriptionPng } from '@/services/slip'

const items = ref([])
const selected = ref(null)
const cursor = ref(-1)
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const submitting = ref(false)
const error = ref('')
const conflict = ref(false)
const confirmed = ref(false)
const voucherNo = ref('')
const slipOpen = ref(false)
const slipSvg = ref('')

const PAGE_SIZE = 20
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))
let requestVersion = 0
const now = ref(Date.now())
let clock
const expired = computed(() => selected.value?.validUntil && new Date(selected.value.validUntil).getTime() < now.value)
const canDispense = computed(() => selected.value?.status === 'PENDING_DISPENSING'
  && Boolean(selected.value.validUntil && selected.value.patientName && selected.value.patientPhoneSuffix) && !expired.value)
const statusLabels = { PENDING_DISPENSING: '待核销', DISPENSED: '已核销', CANCELLED: '已作废',
  REJECTED: '已驳回', DRAFT: '草稿', PENDING_REVIEW: '待审核' }

const itemColumns = [
  { title: '药品', dataIndex: 'drugNameSnapshot', key: 'drug' },
  { title: '规格', dataIndex: 'specificationSnapshot', key: 'specification', width: 150 },
  { title: '数量', dataIndex: 'quantity', key: 'quantity', align: 'right', width: 80 },
  { title: '用法用量', dataIndex: 'dosage', key: 'dosage' },
  { title: '天数', dataIndex: 'days', key: 'days', align: 'right', width: 80 },
  { title: '单价', dataIndex: 'unitPriceSnapshot', key: 'unitPrice', align: 'right', width: 96 },
]

async function load(next = page.value) {
  const version = ++requestVersion
  selected.value = null
  confirmed.value = false
  busy.value = true
  error.value = ''
  conflict.value = false
  try {
    const data = await prescriptionApi.pharmacyQueue({
      status: 'PENDING_DISPENSING',
      page: next,
      size: PAGE_SIZE,
    })
    if (version !== requestVersion) return
    if (next > 1 && !data.items.length) return load(Math.max(1, Math.ceil(data.total / PAGE_SIZE)))
    items.value = data.items || []
    page.value = data.page
    total.value = data.total
    if (items.value.length) await open(0)
    else {
      selected.value = null
      cursor.value = -1
    }
  } catch (e) {
    if (version === requestVersion) error.value = e.message
  } finally {
    if (version === requestVersion) busy.value = false
  }
}

async function open(index) {
  if (!items.value.length) return
  cursor.value = Math.min(Math.max(index, 0), items.value.length - 1)
  const version = ++requestVersion
  const row = items.value[cursor.value]
  busy.value = true
  error.value = ''
  conflict.value = false
  confirmed.value = false
  voucherNo.value = ''
  selected.value = null
  try {
    const detail = await prescriptionApi.detail(row.id)
    if (version === requestVersion) selected.value = detail
  } catch (e) {
    if (version === requestVersion) error.value = e.message
  } finally {
    if (version === requestVersion) busy.value = false
  }
}

/** 核销不可撤销：必须勾选核对并二次确认后提交。 */
function confirmDispense() {
  if (busy.value || submitting.value || !confirmed.value || !canDispense.value) return
  const current = selected.value
  const version = requestVersion
  const voucher = voucherNo.value.trim()
  Modal.confirm({
    title: `确认核销 ${current.prescriptionNo}？`,
    content: `患者：${current.patientName}，手机尾号 ${current.patientPhoneSuffix}。发药单号：${voucher || '未填写'}。确认后无法撤销。`,
    okText: '确认核销',
    okType: 'primary',
    cancelText: '再检查一下',
    onOk: () => version === requestVersion && dispense(current, voucher, version),
  })
}

async function dispense(current, voucher, version) {
  if (submitting.value || !confirmed.value || !canDispense.value) return
  submitting.value = true
  error.value = ''
  conflict.value = false
  try {
    const result = await prescriptionApi.dispense(
      current.id, current.version, voucher,
    )
    if (version !== requestVersion) return
    selected.value = result
    message.success(
      result?.status === 'DISPENSED'
        ? '已核销'
        : `核销结果：${result?.status ?? '未知'}`,
    )
    confirmed.value = false
    await load(page.value)
  } catch (e) {
    if (version !== requestVersion) return
    if (e.status === 409) {
      conflict.value = true
      error.value = `核销失败：处方状态或版本已变化（${e.message}），请重新加载后再操作`
    } else {
      error.value = e.message
    }
  } finally {
    submitting.value = false
  }
}

function openSlip() {
  if (!selected.value) return
  slipSvg.value = buildTransferSlip(selected.value, { pharmacy: '合作药房（线下）' })
  slipOpen.value = true
}

async function saveSlip() {
  if (!slipSvg.value || !selected.value) return
  try {
    await downloadPrescriptionPng(slipSvg.value, `流转单-${selected.value.prescriptionNo}.png`)
  } catch (e) {
    message.error(e.message || '流转单导出失败')
  }
}

function printSlip() {
  window.print()
}

function shortTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : '—'
}

onMounted(() => {
  load()
  clock = setInterval(() => { now.value = Date.now() }, 1000)
})
onUnmounted(() => clearInterval(clock))
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">处方核销</h1>
        <p class="page-sub">
          处方审核通过后以流转单出站给药房，药房实际发药后由药师在这里代录核销。
        </p>
      </div>
      <div class="page-actions">
        <a-button :loading="busy" @click="load(page)">
          <template #icon><ReloadOutlined /></template>
          刷新队列
        </a-button>
      </div>
    </div>

    <a-alert v-if="error" type="error" show-icon :message="error">
      <template #action>
        <a-button size="small" @click="load(page)">{{ conflict ? '重新加载' : '重试' }}</a-button>
      </template>
    </a-alert>

    <a-row :gutter="[16, 16]">
      <a-col :xs="24" :lg="9" :xl="8">
        <a-card :bordered="false">
          <template #title>
            <a-space :size="8">
              <span>待核销</span>
              <a-tag color="blue">{{ total }} 张</a-tag>
            </a-space>
          </template>
          <template #extra>
            <a-typography-text type="secondary"
              >第 {{ page }} / {{ totalPages }} 页</a-typography-text
            >
          </template>

          <a-spin :spinning="busy && !items.length">
            <a-empty
              v-if="!items.length && !busy"
              description="没有待核销的处方，审方通过的处方会出现在这里"
            />
            <a-list v-else :data-source="items" item-layout="vertical" class="queue">
              <template #renderItem="{ item, index }">
                <a-list-item
                  class="queue-item"
                  :class="{ active: index === cursor }"
                  role="button"
                  tabindex="0"
                  :aria-current="index === cursor ? 'true' : undefined"
                  @click="open(index)"
                  @keydown.enter.prevent="open(index)"
                  @keydown.space.prevent="open(index)"
                >
                  <div class="queue-top">
                    <a-tag color="blue">待核销</a-tag>
                    <a-typography-text type="secondary"
                      >{{ shortTime(item.validUntil) }} 止</a-typography-text
                    >
                  </div>
                  <div class="queue-patient">{{ item.patientName || `患者 ${item.patientId}` }}</div>
                  <div class="queue-diagnosis">{{ item.diagnosis || '未填写诊断' }}</div>
                  <a-typography-text type="secondary" class="queue-meta">
                    开方医生：{{ item.doctorName || `ID ${item.doctorId}` }}
                    <span class="queue-rx-no mono"> · 处方 {{ item.prescriptionNo }}</span>
                  </a-typography-text>
                </a-list-item>
              </template>
            </a-list>

            <div class="toolbar queue-pager">
              <a-button size="small" :disabled="page <= 1 || busy" @click="load(page - 1)"
                >上一页</a-button
              >
              <span class="muted">{{ page }} / {{ totalPages }}</span>
              <a-button size="small" :disabled="page >= totalPages || busy" @click="load(page + 1)"
                >下一页</a-button
              >
            </div>
          </a-spin>
        </a-card>
      </a-col>

      <a-col :xs="24" :lg="15" :xl="16">
        <a-card :bordered="false">
          <template #title>
            <a-space v-if="selected" direction="vertical" :size="0">
              <a-space :size="8">
                <span>{{ selected.patientName || `患者 ${selected.patientId}` }}</span>
                <a-tag>{{ expired && selected.status === 'PENDING_DISPENSING' ? '已过期' : statusLabels[selected.status] }}</a-tag>
              </a-space>
              <small class="mono detail-rx-no">处方 {{ selected.prescriptionNo }}</small>
            </a-space>
            <span v-else>处方详情</span>
          </template>
          <template #extra>
            <a-button v-if="selected" :disabled="busy" @click="openSlip">流转单</a-button>
          </template>

          <a-spin :spinning="busy">
            <a-empty v-if="!selected" description="没有选中的处方，在左侧队列里选一张待核销处方" />

            <template v-else>
              <a-descriptions :column="{ xs: 1, sm: 2 }" size="small" bordered>
                <a-descriptions-item label="诊断">{{
                  selected.diagnosis || '未填写'
                }}</a-descriptions-item>
                <a-descriptions-item label="总额">
                  <strong>¥{{ selected.totalAmount }}</strong>
                </a-descriptions-item>
                <a-descriptions-item label="有效期至">
                  <a-typography-text :type="canDispense ? undefined : 'danger'">
                    {{ shortTime(selected.validUntil) }}
                  </a-typography-text>
                </a-descriptions-item>
                <a-descriptions-item label="手机后四位">{{ selected.patientPhoneSuffix || '无法核对，请刷新' }}</a-descriptions-item>
                <a-descriptions-item label="患者">{{
                  selected.patientName || `ID ${selected.patientId}`
                }}</a-descriptions-item>
                <a-descriptions-item label="开方医生">{{
                  selected.doctorName || `ID ${selected.doctorId}`
                }}</a-descriptions-item>
              </a-descriptions>

              <a-typography-title :level="5" class="section-title"
                >药品明细（处方快照）</a-typography-title
              >
              <a-table
                :columns="itemColumns"
                :data-source="selected.items || []"
                :pagination="false"
                :row-key="(record) => record.sortNo ?? record.drugId"
                :scroll="{ x: 700 }"
                size="small"
              >
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'drug'">
                    <strong>{{ record.drugNameSnapshot }}</strong>
                  </template>
                  <template v-else-if="column.key === 'specification'">
                    <span class="mono">{{ record.specificationSnapshot }}</span>
                  </template>
                  <template v-else-if="column.key === 'unitPrice'"
                    >¥{{ record.unitPriceSnapshot }}</template
                  >
                </template>
              </a-table>

              <a-typography-title :level="5" class="section-title">核销登记</a-typography-title>
              <a-form layout="vertical" class="dispense-form">
                <a-form-item label="药房发药单号（核销凭证）">
                  <a-input
                    v-model:value="voucherNo"
                    :maxlength="64"
                    placeholder="例如 PH-2026-0001"
                    allow-clear
                  />
                </a-form-item>
                <a-form-item>
                  <a-checkbox v-model:checked="confirmed">
                    已与取药人核对患者姓名、手机后四位及实发药品
                  </a-checkbox>
                </a-form-item>
                <a-form-item>
                  <a-space :size="12" wrap>
                    <a-button
                      type="primary"
                      :disabled="!confirmed || busy || !canDispense"
                      :loading="submitting"
                      @click="confirmDispense"
                    >
                      确认核销
                    </a-button>
                    <a-typography-text type="secondary">
                      核销后处方进入终态，不可撤销；发药单号会写入审计日志。
                    </a-typography-text>
                  </a-space>
                </a-form-item>
              </a-form>
            </template>
          </a-spin>
        </a-card>
      </a-col>
    </a-row>

    <a-modal
      v-model:open="slipOpen"
      title="处方流转单"
      :width="820"
      centered
      :footer="null"
      destroy-on-close
    >
      <a-typography-paragraph type="secondary">
        药房凭单发药，实际发药后回到本页代录核销。
      </a-typography-paragraph>
      <div class="slip-wrap" v-html="slipSvg"></div>
      <div class="slip-actions">
        <a-button type="primary" @click="saveSlip">保存为图片</a-button>
        <a-button @click="printSlip">打印 / 存 PDF</a-button>
        <a-button @click="slipOpen = false">关闭</a-button>
      </div>
    </a-modal>
  </div>
</template>

<style scoped>
.queue {
  max-height: calc(100vh - 400px);
  min-height: 240px;
  overflow-y: auto;
}

.queue-item {
  display: block;
  padding: 8px 12px;
  border-inline-start: 3px solid transparent;
  cursor: pointer;
}

.queue-item.active {
  border-inline-start-color: var(--brand);
  background: var(--surface-muted);
}

.queue-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.queue-patient {
  margin-top: 4px;
  color: var(--ink);
  font-size: 17px;
  font-weight: 800;
  line-height: 1.35;
}

.queue-rx-no {
  font-size: 11px;
  opacity: 0.75;
}

.detail-rx-no {
  color: var(--muted);
  font-size: 11px;
  opacity: 0.8;
}

.queue-diagnosis {
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.queue-meta {
  font-size: 12px;
}

.queue-pager {
  justify-content: space-between;
  margin-top: 8px;
}

.section-title {
  margin: 20px 0 8px;
}

.dispense-form {
  max-width: 520px;
}

.slip-wrap {
  max-height: 60vh;
  overflow: auto;
}

.slip-wrap :deep(svg) {
  width: 100%;
  height: auto;
}

.slip-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
}

@media (max-width: 991px) {
  .queue {
    max-height: 300px;
    min-height: 0;
  }
}
</style>
