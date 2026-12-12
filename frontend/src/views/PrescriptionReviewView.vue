<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { prescriptionApi } from '@/services/api'

const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const busy = ref(false)
const submitting = ref(false)
const confirming = ref(false)
const selected = ref(null)
const cursor = ref(-1)
const timeline = ref([])
const risks = ref([])
const approveComment = ref('')
const reason = ref('')
const error = ref('')
const detailError = ref('')
const reasonBox = ref(null)
const approveBox = ref(null)
let selectionVersion = 0

const PAGE_SIZE = 20
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))
/** 机器预审是否命中高风险项：命中则「通过」必须填放行理由（后端同样校验）。 */
const hasRedRisk = computed(() => risks.value.some((risk) => risk.level === 'RED'))
const canReview = computed(() => selected.value?.status === 'PENDING_REVIEW')

/** 后端枚举的中文展示（与处方笺、流转单上的写法一致）。 */
const STATUS_LABEL = {
  DRAFT: '待提交',
  PENDING_REVIEW: '待审核',
  REJECTED: '已驳回',
  PENDING_DISPENSING: '待核销',
  DISPENSED: '已核销',
  CANCELLED: '已作废',
}
const ACTION_LABEL = {
  SUBMIT: '提交审核',
  WITHDRAW: '撤回',
  APPROVE: '审核通过',
  REJECT: '审核驳回',
  RESUBMIT: '修改后重提',
  ABANDON: '废弃处方',
  DISCARD: '作废草稿',
  DISPENSE: '核销',
  EXPIRE: '过期作废',
}

const itemColumns = [
  { title: '药品', dataIndex: 'drugNameSnapshot', key: 'drug' },
  { title: '规格', dataIndex: 'specificationSnapshot', key: 'specification', width: 150 },
  { title: '数量', dataIndex: 'quantity', key: 'quantity', align: 'right', width: 80 },
  { title: '用法用量', dataIndex: 'dosage', key: 'dosage' },
  { title: '天数', dataIndex: 'days', key: 'days', align: 'right', width: 80 },
  { title: '单价', dataIndex: 'unitPriceSnapshot', key: 'unitPrice', align: 'right', width: 96 },
  { title: '小计', dataIndex: 'subtotal', key: 'subtotal', align: 'right', width: 96 },
]

async function load(nextPage = page.value, keepId = null) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    const data = await prescriptionApi.pharmacyQueue({
      status: 'PENDING_REVIEW',
      page: nextPage,
      size: PAGE_SIZE,
    })
    items.value = data.items
    total.value = data.total
    page.value = data.page
    const index = keepId ? items.value.findIndex((it) => String(it.id) === String(keepId)) : -1
    await open(index >= 0 ? index : 0)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function open(index) {
  if (!items.value.length) {
    selected.value = null
    cursor.value = -1
    timeline.value = []
    risks.value = []
    approveComment.value = ''
    detailError.value = ''
    return
  }
  cursor.value = Math.min(Math.max(index, 0), items.value.length - 1)
  const item = items.value[cursor.value]
  const token = ++selectionVersion
  timeline.value = []
  risks.value = []
  approveComment.value = ''
  detailError.value = ''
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
  } catch (e) {
    if (token === selectionVersion) {
      selected.value = null
      detailError.value = e.message
    }
  } finally {
    if (token === selectionVersion) busy.value = false
  }
}

function move(delta) {
  if (!items.value.length || busy.value) return
  const next = Math.min(Math.max(cursor.value + delta, 0), items.value.length - 1)
  if (next !== cursor.value) open(next)
}

/** 驳回理由至少 10 字；命中 RED 时通过必须写放行理由（不少于 5 字）。 */
function requestReview(approve) {
  if (busy.value || submitting.value || confirming.value || !canReview.value) return
  if (!approve && reason.value.trim().length < 10) {
    detailError.value = '驳回理由至少需要 10 个字'
    focusReason()
    return
  }
  if (approve && hasRedRisk.value && approveComment.value.trim().length < 5) {
    detailError.value = '机器预审命中高风险项，请先填写放行理由（不少于 5 字）'
    approveBox.value?.focus?.()
    return
  }
  const current = selected.value
  const redCount = risks.value.filter((risk) => risk.level === 'RED').length
  detailError.value = ''
  confirming.value = true
  Modal.confirm({
    title: approve
      ? `确认通过 ${current.prescriptionNo}？`
      : `确认驳回 ${current.prescriptionNo}？`,
    content: approve
      ? redCount
        ? `该处方命中 ${redCount} 条高风险项，放行理由会写入审计记录；通过后处方进入待核销。`
        : '通过后处方进入待核销，由药房发药。'
      : '驳回后医生可以修改诊断与明细并重新提交。',
    okText: approve ? '确认通过' : '确认驳回',
    okType: approve ? 'primary' : 'danger',
    cancelText: '取消',
    onOk: () => review(approve),
    afterClose: () => {
      confirming.value = false
    },
  })
}

async function review(approve) {
  if (submitting.value || !canReview.value) return
  const current = selected.value
  const nextId = items.value[cursor.value + 1]?.id
  submitting.value = true
  detailError.value = ''
  try {
    if (approve)
      await prescriptionApi.approve(current.id, current.version, approveComment.value.trim())
    else await prescriptionApi.reject(current.id, current.version, reason.value.trim())
    approveComment.value = ''
    message.success(approve ? '已通过，处方进入待核销' : '已驳回，医生可修改后重新提交')
    await load(page.value, nextId)
  } catch (e) {
    detailError.value = e.status === 409 ? '处方状态或版本已变化，请重新加载后再操作' : e.message
  } finally {
    submitting.value = false
  }
}

function focusReason() {
  const box = reasonBox.value
  if (!box) return
  if (typeof box.focus === 'function') box.focus()
  else box.$el?.querySelector?.('textarea')?.focus()
}

function onKey(event) {
  if (confirming.value) return
  if (['INPUT', 'TEXTAREA', 'SELECT'].includes(event.target.tagName)) return
  if (event.metaKey || event.ctrlKey || event.altKey || event.isComposing) return
  const key = event.key.toLowerCase()
  if (key === 'j' || key === 'arrowdown') {
    event.preventDefault()
    move(1)
  }
  if (key === 'k' || key === 'arrowup') {
    event.preventDefault()
    move(-1)
  }
  if (key === 'a') requestReview(true)
  if (key === 'r') focusReason()
}

function timelineColor(entry) {
  if (['REJECT', 'EXPIRE', 'ABANDON', 'DISCARD'].includes(entry.action)) return 'red'
  if (['APPROVE', 'DISPENSE'].includes(entry.action)) return 'green'
  return 'blue'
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
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">审方队列</h1>
        <p class="page-sub">
          左侧是待审核队列，右侧是处方全文与机器预审。<br />
          快捷键 <a-typography-text keyboard>J</a-typography-text> /
          <a-typography-text keyboard>K</a-typography-text> 切换，
          <a-typography-text keyboard>A</a-typography-text> 通过，
          <a-typography-text keyboard>R</a-typography-text> 聚焦驳回理由。
        </p>
      </div>
      <div class="page-actions">
        <a-button :loading="loading" @click="load(page)">
          <template #icon><ReloadOutlined /></template>
          刷新队列
        </a-button>
      </div>
    </div>

    <a-alert v-if="error" type="error" show-icon :message="error">
      <template #action>
        <a-button size="small" @click="load(page)">重试</a-button>
      </template>
    </a-alert>

    <a-row :gutter="[16, 16]">
      <a-col :xs="24" :lg="9" :xl="8">
        <a-card :bordered="false">
          <template #title>
            <a-space :size="8">
              <span>待审核</span>
              <a-tag color="orange">{{ total }} 张</a-tag>
            </a-space>
          </template>
          <template #extra>
            <a-typography-text type="secondary"
              >第 {{ page }} / {{ totalPages }} 页</a-typography-text
            >
          </template>

          <a-spin :spinning="loading && !items.length">
            <a-empty
              v-if="!items.length && !loading"
              description="队列已清空，没有待审核的处方了"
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
                    <a-tag color="orange">待审核</a-tag>
                    <a-typography-text type="secondary">{{
                      shortTime(item.submittedAt)
                    }}</a-typography-text>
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
              <a-button
                size="small"
                :disabled="page <= 1 || loading || busy"
                @click="load(page - 1)"
              >
                上一页
              </a-button>
              <span class="muted">{{ page }} / {{ totalPages }}</span>
              <a-button
                size="small"
                :disabled="page >= totalPages || loading || busy"
                @click="load(page + 1)"
              >
                下一页
              </a-button>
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
                <a-tag color="orange">{{ STATUS_LABEL[selected.status] || selected.status }}</a-tag>
              </a-space>
              <small class="mono detail-rx-no">处方 {{ selected.prescriptionNo }}</small>
            </a-space>
            <span v-else>处方详情</span>
          </template>
          <template #extra>
            <a-space v-if="selected" :size="8">
              <a-button
                type="primary"
                :disabled="!canReview || busy || submitting"
                :loading="submitting"
                @click="requestReview(true)"
              >
                通过
              </a-button>
              <a-button :disabled="!canReview || busy || submitting" @click="requestReview(false)">
                驳回
              </a-button>
            </a-space>
          </template>

          <a-spin :spinning="busy">
            <a-alert
              v-if="detailError"
              type="error"
              show-icon
              :message="detailError"
              class="block-alert"
            />
            <a-empty v-if="!selected" description="队列为空，没有可审核的处方" />

            <template v-else>
              <a-descriptions :column="{ xs: 1, sm: 2 }" size="small" bordered>
                <a-descriptions-item label="诊断">{{
                  selected.diagnosis || '未填写'
                }}</a-descriptions-item>
                <a-descriptions-item label="总额">
                  <strong>¥{{ selected.totalAmount }}</strong>
                </a-descriptions-item>
                <a-descriptions-item label="提交时间">{{
                  shortTime(selected.submittedAt)
                }}</a-descriptions-item>
                <a-descriptions-item label="处方版本">v{{ selected.version }}</a-descriptions-item>
                <a-descriptions-item label="患者">{{
                  selected.patientName || `ID ${selected.patientId}`
                }}</a-descriptions-item>
                <a-descriptions-item label="开方医生">{{
                  selected.doctorName || `ID ${selected.doctorId}`
                }}</a-descriptions-item>
                <a-descriptions-item label="订单">ID {{ selected.orderId }}</a-descriptions-item>
                <a-descriptions-item label="有效期至">{{
                  shortTime(selected.validUntil)
                }}</a-descriptions-item>
              </a-descriptions>

              <a-typography-title :level="5" class="section-title">药品明细</a-typography-title>
              <a-table
                :columns="itemColumns"
                :data-source="selected.items || []"
                :pagination="false"
                :row-key="(record) => record.sortNo ?? record.drugId"
                :scroll="{ x: 760 }"
                size="small"
              >
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'drug'">
                    <strong>{{ record.drugNameSnapshot }}</strong>
                  </template>
                  <template v-else-if="column.key === 'specification'">
                    <span class="mono">{{ record.specificationSnapshot }}</span>
                  </template>
                  <template v-else-if="column.key === 'unitPrice'">
                    ¥{{ record.unitPriceSnapshot }}
                  </template>
                  <template v-else-if="column.key === 'subtotal'">
                    ¥{{ record.subtotal }}
                  </template>
                </template>
              </a-table>

              <a-typography-title :level="5" class="section-title">机器预审</a-typography-title>
              <a-alert v-if="!risks.length" type="success" show-icon message="未命中风险项" />
              <template v-else>
                <a-alert
                  v-for="(risk, index) in risks"
                  :key="`${risk.code}-${index}`"
                  :type="risk.level === 'RED' ? 'error' : 'warning'"
                  show-icon
                  :message="risk.level === 'RED' ? '高风险' : '提示'"
                  :description="risk.message"
                  class="risk-alert"
                />
              </template>

              <div v-if="hasRedRisk" class="field-block">
                <a-typography-text strong
                  >放行理由（命中高风险项时必填，不少于 5 字）</a-typography-text
                >
                <a-textarea
                  ref="approveBox"
                  v-model:value="approveComment"
                  class="field-control"
                  :maxlength="255"
                  :rows="2"
                  placeholder="例如：已电话核对患者既往使用无不良反应，知情同意后放行"
                />
              </div>

              <a-typography-title :level="5" class="section-title">
                驳回理由（至少 10 字，按 R 可直接跳到输入框）
              </a-typography-title>
              <a-textarea
                ref="reasonBox"
                v-model:value="reason"
                :rows="3"
                placeholder="例如：阿莫西林用量超出成人常规剂量，请核对后重新开具。"
              />
              <div class="reason-count">
                <a-typography-text
                  :type="
                    reason.trim().length > 0 && reason.trim().length < 10 ? 'danger' : 'secondary'
                  "
                >
                  {{ reason.trim().length }}/10
                  <span v-if="reason.trim().length > 0 && reason.trim().length < 10">
                    · 还差 {{ 10 - reason.trim().length }} 字
                  </span>
                </a-typography-text>
              </div>

              <a-typography-title :level="5" class="section-title">流转历史</a-typography-title>
              <a-typography-text v-if="!timeline.length" type="secondary"
                >暂无流转记录</a-typography-text
              >
              <a-timeline v-else>
                <a-timeline-item
                  v-for="(entry, index) in timeline"
                  :key="index"
                  :color="timelineColor(entry)"
                >
                  <div>
                    <strong>{{ ACTION_LABEL[entry.action] || entry.action }}</strong>
                    · {{ STATUS_LABEL[entry.fromStatus] || entry.fromStatus }} →
                    {{ STATUS_LABEL[entry.toStatus] || entry.toStatus }}
                  </div>
                  <a-typography-text type="secondary" class="queue-meta">
                    {{ shortTime(entry.createdAt) }}
                    <span v-if="entry.reason"> · {{ entry.reason }}</span>
                  </a-typography-text>
                </a-timeline-item>
              </a-timeline>
            </template>
          </a-spin>
        </a-card>
      </a-col>
    </a-row>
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
  font-size: 12px;
  opacity: 0.75;
}

.detail-rx-no {
  color: var(--muted);
  font-size: 12px;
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

.block-alert {
  margin-bottom: 12px;
}

.risk-alert {
  margin-bottom: 8px;
}

.field-block {
  margin-top: 12px;
}

.field-control {
  width: 100%;
  margin-top: 6px;
}

.reason-count {
  display: flex;
  justify-content: flex-end;
  margin-top: 4px;
}

@media (max-width: 991px) {
  .queue {
    max-height: 300px;
    min-height: 0;
  }
}
</style>
