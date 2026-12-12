<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { catalogApi, orderApi } from '@/services/api'

const router = useRouter()
const route = useRoute()

const departments = ref([])
const doctors = ref([])
const loading = ref(true)
const error = ref('')
const keyword = ref('')
const pagination = reactive({ page: 1, size: 8, total: 0 })
const filter = reactive({
  departmentId: undefined,
  title: undefined,
  online: 'ALL',
  hospitalLevel: undefined,
  sort: 'comprehensive',
})

const orderOpen = ref(false)
const payOpen = ref(false)
const activeDoctor = ref(null)
const orderFormRef = ref()
const orderForm = reactive({ illnessDescription: '' })
const orderError = ref('')
const creating = ref(false)
const createdOrder = ref(null)
const payForm = reactive({ password: '' })
const payError = ref('')
const paying = ref(false)
const payDone = ref(false)

const SEARCH_HISTORY_KEY = 'medicine-doctor-search-history'
let loadSeq = 0
let searchTimer = null

const searchHistory = ref(readSearchHistory())

const titleOptions = [
  { value: '主任医师', label: '主任医师' },
  { value: '副主任医师', label: '副主任医师' },
  { value: '主治医师', label: '主治医师' },
]
const onlineOptions = [
  { value: 'ALL', label: '全部状态' },
  { value: 'ONLINE', label: '在线' },
  { value: 'OFFLINE', label: '离线' },
]
const hospitalLevelOptions = [
  { value: '三甲', label: '三甲医院' },
  { value: '三乙', label: '三乙医院' },
  { value: '互联网医院', label: '互联网医院' },
]
const sortOptions = [
  { value: 'comprehensive', label: '综合排序' },
  { value: 'ratingDesc', label: '评分优先' },
  { value: 'priceAsc', label: '价格从低到高' },
  { value: 'priceDesc', label: '价格从高到低' },
]

const orderRules = {
  illnessDescription: [
    { required: true, whitespace: true, message: '请填写病情描述', trigger: 'blur' },
    {
      validator: (_rule, value) => {
        const length = String(value || '').trim().length
        return length >= 10 && length <= 500
          ? Promise.resolve()
          : Promise.reject(new Error('病情描述需要 10–500 字'))
      },
      trigger: 'blur',
    },
  ],
}

const departmentOptions = computed(() =>
  departments.value.map((item) => ({ label: item.name, value: String(item.id) })),
)

const hasFilter = computed(() => Boolean(
  keyword.value.trim()
  || filter.departmentId
  || filter.title
  || filter.online !== 'ALL'
  || filter.hospitalLevel
  || filter.sort !== 'comprehensive',
))

/** 搜索补全：历史搜索 + 当前医生姓名/擅长 + 科室，输入几个字即可匹配。 */
const suggestionOptions = computed(() => {
  const term = keyword.value.trim().toLowerCase()
  const options = []
  const seen = new Set()
  const add = (value, label) => {
    const text = String(value || '').trim()
    if (!text || seen.has(text)) return
    if (term && !text.toLowerCase().includes(term)) return
    seen.add(text)
    options.push({ value: text, label })
  }
  searchHistory.value.forEach((item) => add(item, `${item} · 历史搜索`))
  doctors.value.forEach((doctor) => {
    add(doctor.name, `${doctor.name} · ${doctor.title || '医生'}`)
    add(doctor.specialty, `${String(doctor.specialty || '').slice(0, 24)} · 擅长`)
  })
  departments.value.forEach((department) => add(department.name, `${department.name} · 科室`))
  return options.slice(0, 12)
})

function readSearchHistory() {
  try {
    const parsed = JSON.parse(localStorage.getItem(SEARCH_HISTORY_KEY) || '[]')
    return Array.isArray(parsed) ? parsed.filter((item) => typeof item === 'string').slice(0, 8) : []
  } catch {
    return []
  }
}

function writeSearchHistory() {
  try {
    localStorage.setItem(SEARCH_HISTORY_KEY, JSON.stringify(searchHistory.value))
  } catch {
    // 浏览器禁用 localStorage 时，搜索历史退化为当前会话内数组。
  }
}

function rememberSearch(value) {
  const text = String(value || '').trim()
  if (!text) return
  searchHistory.value = [text, ...searchHistory.value.filter((item) => item !== text)].slice(0, 8)
  writeSearchHistory()
}

function clearHistory() {
  searchHistory.value = []
  writeSearchHistory()
}

function useHistory(value) {
  keyword.value = value
  rememberSearch(value)
  loadDoctors(1)
}

function onKeywordInput(value) {
  keyword.value = value
  window.clearTimeout(searchTimer)
  // 输入停顿后自动查询，做到“边输边筛”；历史只在主动搜索/选择时记录。
  searchTimer = window.setTimeout(() => loadDoctors(1), 350)
}

function onKeywordSelect(value) {
  keyword.value = value
  rememberSearch(value)
  loadDoctors(1)
}

function applySearch() {
  rememberSearch(keyword.value)
  loadDoctors(1)
}

function resetFilters() {
  keyword.value = ''
  filter.departmentId = undefined
  filter.title = undefined
  filter.online = 'ALL'
  filter.hospitalLevel = undefined
  filter.sort = 'comprehensive'
  loadDoctors(1)
}

function onFilterChange() {
  loadDoctors(1)
}

async function loadDepartments() {
  try {
    departments.value = (await catalogApi.departments()) || []
  } catch (e) {
    error.value = e.message
  }
}

async function loadDoctors(page = 1) {
  const seq = ++loadSeq
  loading.value = true
  error.value = ''
  try {
    const data = await catalogApi.doctors({
      departmentId: filter.departmentId,
      keyword: keyword.value.trim() || undefined,
      title: filter.title,
      online: filter.online === 'ONLINE' ? true : filter.online === 'OFFLINE' ? false : undefined,
      hospitalLevel: filter.hospitalLevel,
      sort: filter.sort,
      page,
      size: pagination.size,
    })
    if (seq !== loadSeq) return
    doctors.value = data?.items || []
    pagination.page = data?.page || page
    pagination.total = data?.total || 0
  } catch (e) {
    if (seq === loadSeq) error.value = e.message
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function money(value) {
  return value == null ? '待定' : `¥${String(value)}`
}

function openOrder(doctor) {
  if (!doctor.online) return
  activeDoctor.value = doctor
  orderError.value = ''
  createdOrder.value = null
  payDone.value = false
  orderOpen.value = true
  nextTick(() => orderFormRef.value?.clearValidate())
}

function closeOrderModal() {
  orderOpen.value = false
  orderError.value = ''
}

async function submitOrder() {
  orderError.value = ''
  try {
    await orderFormRef.value.validate()
  } catch {
    return
  }
  if (!activeDoctor.value || creating.value) return
  creating.value = true
  try {
    const order = await orderApi.create({
      doctorId: String(activeDoctor.value.id),
      illnessDescription: orderForm.illnessDescription.trim(),
    })
    createdOrder.value = order
    orderForm.illnessDescription = ''
    payForm.password = ''
    payError.value = ''
    payDone.value = false
    orderOpen.value = false
    payOpen.value = true
    message.success('订单已创建，请完成支付')
  } catch (e) {
    orderError.value = e.message
  } finally {
    creating.value = false
  }
}

async function submitPay() {
  if (!createdOrder.value) return
  payError.value = ''
  if (payForm.password.length < 6) {
    payError.value = '请输入登录密码（至少 6 位）'
    return
  }
  paying.value = true
  try {
    createdOrder.value = await orderApi.pay(createdOrder.value.id, {
      password: payForm.password,
      version: createdOrder.value.version,
    })
    payForm.password = ''
    payDone.value = true
    message.success('支付成功，订单已进入待接诊')
  } catch (e) {
    payError.value = e.message
  } finally {
    paying.value = false
  }
}

function goOrders() {
  payOpen.value = false
  router.push({ name: 'patient-orders' })
}

onMounted(async () => {
  const doctorId = route.query.doctorId
  const directory = Promise.all([loadDepartments(), loadDoctors()])
  if (doctorId) {
    try {
      const doctor = await catalogApi.doctorDetail(doctorId)
      if (doctor.online) openOrder(doctor)
      else message.info('医生已离线，请选择其他医生')
    } catch (e) {
      message.error(e.message)
    }
    if (route.name === 'patient-doctors') await router.replace({ query: {} })
  }
  await directory
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <a-space direction="vertical" :size="4" align="start">
        <a-tag color="blue">医生目录</a-tag>
        <h1 class="page-title">选择合适的医生</h1>
        <p class="page-sub">按科室、职称、医院和在线状态筛选，结合搜索建议与历史记录快速找到医生。</p>
      </a-space>
      <div class="page-actions">
        <a-button @click="router.push({ name: 'patient-orders' })">我的问诊</a-button>
      </div>
    </div>

    <div class="toolbar filter-toolbar">
      <a-select
        v-model:value="filter.departmentId"
        class="filter-select"
        aria-label="按科室筛选医生"
        :options="departmentOptions"
        placeholder="全部科室"
        allow-clear
        :loading="loading"
        @change="onFilterChange"
      />
      <a-auto-complete
        v-model:value="keyword"
        class="filter-input"
        placeholder="搜索姓名 / 擅长 / 科室 / 医院"
        :options="suggestionOptions"
        allow-clear
        aria-label="搜索医生"
        @search="onKeywordInput"
        @select="onKeywordSelect"
        @press-enter="applySearch"
      />
      <a-button type="primary" class="search-button" @click="applySearch">搜索</a-button>
      <a-select
        v-model:value="filter.title"
        class="filter-select small"
        :options="titleOptions"
        placeholder="全部职称"
        allow-clear
        @change="onFilterChange"
      />
      <a-select
        v-model:value="filter.online"
        class="filter-select small"
        :options="onlineOptions"
        @change="onFilterChange"
      />
      <a-select
        v-model:value="filter.hospitalLevel"
        class="filter-select small"
        :options="hospitalLevelOptions"
        placeholder="医院等级"
        allow-clear
        @change="onFilterChange"
      />
      <a-select
        v-model:value="filter.sort"
        class="filter-select small"
        :options="sortOptions"
        @change="onFilterChange"
      />
      <a-button @click="resetFilters">重置</a-button>
      <span class="grow" />
      <a-typography-text type="secondary">共 {{ pagination.total }} 位医生</a-typography-text>
    </div>

    <div v-if="searchHistory.length" class="search-history">
      <span>最近搜索</span>
      <a-tag
        v-for="item in searchHistory"
        :key="item"
        color="blue"
        class="history-tag"
        @click="useHistory(item)"
      >
        {{ item }}
      </a-tag>
      <a-button type="link" size="small" @click="clearHistory">清空历史</a-button>
    </div>

    <a-alert
      v-if="error"
      type="error"
      show-icon
      message="加载失败"
      :description="error"
      class="block-alert"
    >
      <template #action>
        <a-button size="small" @click="loadDoctors(pagination.page)">重新加载</a-button>
      </template>
    </a-alert>

    <div v-else-if="loading" class="spin-wrap">
      <a-spin tip="正在加载医生信息…">
        <div class="spin-body" />
      </a-spin>
    </div>

    <a-empty
      v-else-if="!doctors.length"
      :description="hasFilter ? '没有匹配的医生' : '暂无可问诊医生'"
    >
      <a-space direction="vertical" :size="12" align="center">
        <a-typography-text type="secondary">
          {{ hasFilter ? '试试更少的关键字，或放宽科室/职称/医院筛选。' : '请切换科室或稍后再试。' }}
        </a-typography-text>
        <a-button v-if="hasFilter" @click="resetFilters">重置筛选</a-button>
        <a-button v-else @click="loadDoctors(1)">刷新</a-button>
      </a-space>
    </a-empty>

    <template v-else>
      <a-row :gutter="[16, 16]">
        <a-col
          v-for="doctor in doctors"
          :key="String(doctor.id)"
          :xs="24"
          :sm="12"
          :lg="8"
          :xl="6"
        >
          <a-card class="doctor-card">
            <template #title>
              <div class="doctor-head">
                <a-avatar>{{ doctor.name?.slice(0, 1) }}</a-avatar>
                <RouterLink
                  class="doctor-name"
                  :to="{ name: 'patient-doctor-detail', params: { doctorId: String(doctor.id) } }"
                >
                  {{ doctor.name }}
                </RouterLink>
                <a-tag>{{ doctor.title || '医师' }}</a-tag>
              </div>
            </template>
            <template #extra>
              <a-tag :color="doctor.online ? 'green' : 'default'">
                {{ doctor.online ? '在线' : '离线' }}
              </a-tag>
            </template>

            <div class="doctor-body">
              <div class="doctor-hospital">
                <a-tag v-if="doctor.hospitalLevel" color="blue">{{ doctor.hospitalLevel }}</a-tag>
                <span>{{ doctor.hospital || '云诊方互联网医院' }}</span>
                <span class="muted">· {{ doctor.departmentName || '未分科' }}</span>
              </div>
              <a-typography-paragraph
                class="doctor-specialty"
                :ellipsis="{ rows: 3 }"
                :content="doctor.specialty || '暂无擅长领域介绍'"
                :title="doctor.specialty || '暂无擅长领域介绍'"
              />
              <div class="doctor-rating">
                <template v-if="Number(doctor.ratingCount) > 0">
                  <a-rate :value="Number(doctor.ratingAverage)" disabled allow-half />
                  <span>{{ Number(doctor.ratingAverage).toFixed(1) }} 分 · {{ doctor.ratingCount }} 条评价</span>
                </template>
                <span v-else class="muted">暂无评价</span>
                <RouterLink
                  class="doctor-detail-link"
                  :to="{ name: 'patient-doctor-detail', params: { doctorId: String(doctor.id) } }"
                >
                  查看详情
                </RouterLink>
              </div>
            </div>

            <a-divider class="doctor-divider" />

            <div class="doctor-foot">
              <div class="doctor-fee">
                <span class="muted">问诊费用</span>
                <a-typography-text strong>{{ money(doctor.consultationFee) }}</a-typography-text>
              </div>
              <a-button
                type="primary"
                :disabled="!doctor.online"
                :title="doctor.online ? undefined : '医生当前离线，暂不可发起问诊'"
                @click="openOrder(doctor)"
              >
                发起问诊
              </a-button>
            </div>
          </a-card>
        </a-col>
      </a-row>

      <div v-if="pagination.total > pagination.size" class="pager">
        <a-pagination
          :current="pagination.page"
          :page-size="pagination.size"
          :total="pagination.total"
          :show-size-changer="false"
          show-quick-jumper
          :show-total="(count) => `共 ${count} 位医生`"
          @change="loadDoctors"
        />
      </div>
    </template>

    <a-modal
      v-model:open="orderOpen"
      title="发起图文问诊"
      :width="560"
      :confirm-loading="creating"
      ok-text="创建待支付订单"
      cancel-text="更换医生"
      @ok="submitOrder"
      @cancel="closeOrderModal"
    >
      <a-descriptions v-if="activeDoctor" :column="{ xs: 1, sm: 2 }" size="small" bordered class="modal-block">
        <a-descriptions-item label="医生">
          {{ activeDoctor.name }} {{ activeDoctor.title }}
        </a-descriptions-item>
        <a-descriptions-item label="科室">{{ activeDoctor.departmentName }}</a-descriptions-item>
        <a-descriptions-item label="医院">{{ activeDoctor.hospital || '云诊方互联网医院' }}</a-descriptions-item>
        <a-descriptions-item label="问诊费">
          {{ money(activeDoctor.consultationFee) }}
        </a-descriptions-item>
      </a-descriptions>

      <a-alert v-if="orderError" type="error" show-icon :message="orderError" class="modal-block" />

      <a-form ref="orderFormRef" :model="orderForm" :rules="orderRules" layout="vertical">
        <a-form-item label="病情描述（10–500 字）" name="illnessDescription">
          <a-textarea
            v-model:value="orderForm.illnessDescription"
            :rows="4"
            :maxlength="500"
            show-count
            placeholder="主要症状、持续时间、既往用药"
          />
        </a-form-item>
      </a-form>

      <a-alert
        type="info"
        show-icon
        message="问诊费由后端按医生档案读取，前端无法修改。"
      />
    </a-modal>

    <a-modal
      v-model:open="payOpen"
      title="支付问诊费"
      :width="520"
      :footer="null"
      :closable="!paying"
      :mask-closable="!paying"
      :keyboard="!paying"
    >
      <a-result
        v-if="payDone"
        status="success"
        title="支付成功"
        :sub-title="`订单 ${createdOrder?.orderNo || ''} 已进入待接诊`"
      >
        <template #extra>
          <a-space>
            <a-button type="primary" @click="goOrders">查看我的问诊</a-button>
            <a-button @click="payOpen = false">继续找医生</a-button>
          </a-space>
        </template>
      </a-result>

      <template v-else>
        <a-descriptions v-if="createdOrder" :column="{ xs: 1, sm: 2 }" size="small" bordered class="modal-block">
          <a-descriptions-item label="订单号" :span="2">
            <span class="mono">{{ createdOrder.orderNo }}</span>
          </a-descriptions-item>
          <a-descriptions-item label="医生">{{ activeDoctor?.name }}</a-descriptions-item>
          <a-descriptions-item label="问诊费">¥{{ createdOrder.consultationFee }}</a-descriptions-item>
        </a-descriptions>

        <a-alert v-if="payError" type="error" show-icon :message="payError" class="modal-block" />

        <a-form layout="vertical">
          <a-form-item label="登录密码（模拟支付）">
            <a-input-password
              v-model:value="payForm.password"
              placeholder="输入登录密码确认支付"
              @press-enter="submitPay"
            />
          </a-form-item>
        </a-form>

        <div class="pay-actions">
          <a-button :disabled="paying" @click="payOpen = false">稍后支付</a-button>
          <a-button type="primary" :loading="paying" @click="submitPay">确认支付</a-button>
        </div>
      </template>
    </a-modal>
  </div>
</template>

<style scoped>
.filter-toolbar {
  align-items: center;
  flex-wrap: wrap;
}

.filter-select {
  width: 150px;
}

.filter-select.small {
  width: 132px;
}

.filter-input {
  width: 280px;
}

.search-button {
  flex: none;
}

.search-history {
  display: flex;
  margin: -0.5rem 0 1rem;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  color: var(--muted);
  font-size: 12px;
}

.history-tag {
  cursor: pointer;
  user-select: none;
}

.block-alert {
  margin-bottom: 0;
}

.spin-wrap {
  display: grid;
  min-height: 240px;
  place-items: center;
}

.spin-body {
  height: 160px;
}

.doctor-card {
  height: 100%;
}

.doctor-head {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.doctor-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.doctor-body {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 112px;
}

.doctor-hospital {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  color: var(--ink);
  font-size: 12px;
  line-height: 1.5;
}

.doctor-hospital .muted {
  color: var(--muted);
}

.doctor-specialty {
  margin-bottom: 0;
}

.doctor-divider {
  margin: 12px 0;
}

.doctor-rating {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 22px;
  color: var(--muted);
  font-size: 12px;
}

.doctor-rating :deep(.ant-rate) {
  font-size: 14px;
}

.doctor-detail-link {
  margin-left: auto;
  color: var(--green);
  font-size: 12px;
  font-weight: 700;
}

.doctor-name:hover,
.doctor-detail-link:hover {
  color: var(--green-dark);
}

.doctor-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.doctor-fee {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.pager {
  display: flex;
  justify-content: flex-end;
}

.modal-block {
  margin-bottom: 16px;
}

.pay-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}

@media (max-width: 900px) {
  .filter-select,
  .filter-select.small,
  .filter-input {
    width: calc(50% - 6px);
  }
}

@media (max-width: 575px) {
  .filter-select,
  .filter-select.small,
  .filter-input {
    width: 100%;
  }

  .search-button {
    width: 100%;
  }
}
</style>
