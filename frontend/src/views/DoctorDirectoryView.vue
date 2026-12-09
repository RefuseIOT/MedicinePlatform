<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { catalogApi, orderApi } from '@/services/api'

const router = useRouter()

const departments = ref([])
const doctors = ref([])
const loading = ref(true)
const error = ref('')
const keyword = ref('')
const pagination = reactive({ page: 1, size: 8, total: 0 })
const filter = reactive({ departmentId: undefined })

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

/** 后端只支持按科室分页，关键字仅在已加载的当前页内过滤。 */
const visibleDoctors = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  if (!query) return doctors.value
  return doctors.value.filter((doctor) =>
    [doctor.name, doctor.title, doctor.specialty, doctor.departmentName]
      .filter(Boolean)
      .some((value) => String(value).toLowerCase().includes(query)),
  )
})

async function loadDepartments() {
  try {
    departments.value = (await catalogApi.departments()) || []
  } catch (e) {
    error.value = e.message
  }
}

async function loadDoctors(page = 1) {
  loading.value = true
  error.value = ''
  try {
    const data = await catalogApi.doctors({
      departmentId: filter.departmentId,
      page,
      size: pagination.size,
    })
    doctors.value = data?.items || []
    pagination.page = data?.page || page
    pagination.total = data?.total || 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function money(value) {
  return value == null ? '待定' : `¥${String(value)}`
}

function onDepartmentChange() {
  keyword.value = ''
  loadDoctors(1)
}

function openOrder(doctor) {
  if (!doctor.online) return
  activeDoctor.value = doctor
  orderForm.illnessDescription = ''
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
  if (!activeDoctor.value) return
  creating.value = true
  try {
    const order = await orderApi.create({
      doctorId: String(activeDoctor.value.id),
      illnessDescription: orderForm.illnessDescription.trim(),
    })
    createdOrder.value = order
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
  await Promise.all([loadDepartments(), loadDoctors()])
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <a-space direction="vertical" :size="4" align="start">
        <a-tag color="blue">医生目录</a-tag>
        <h1 class="page-title">选择合适的医生</h1>
        <p class="page-sub">按科室筛选，查看医生擅长领域与在线状态。</p>
      </a-space>
      <div class="page-actions">
        <a-button @click="router.push({ name: 'patient-orders' })">我的问诊</a-button>
      </div>
    </div>

    <div class="toolbar">
      <a-select
        v-model:value="filter.departmentId"
        class="filter-select"
        aria-label="按科室筛选医生"
        :options="departmentOptions"
        placeholder="全部科室"
        allow-clear
        :loading="loading"
        @change="onDepartmentChange"
      />
      <a-input
        v-model:value="keyword"
        class="filter-input"
        aria-label="在当前页搜索医生"
        placeholder="搜索姓名 / 擅长（当前页）"
        title="在已加载的当前页医生中筛选"
        allow-clear
      />
      <span v-if="keyword" class="muted">
        当前页匹配 {{ visibleDoctors.length }} / {{ doctors.length }} 位
      </span>
      <span class="grow" />
      <a-typography-text type="secondary">共 {{ pagination.total }} 位医生</a-typography-text>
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
        <a-button size="small" @click="loadDoctors(pagination.page)">
          重新加载
        </a-button>
      </template>
    </a-alert>

    <div v-else-if="loading" class="spin-wrap">
      <a-spin tip="正在加载医生信息…">
        <div class="spin-body" />
      </a-spin>
    </div>

    <a-empty
      v-else-if="!visibleDoctors.length"
      :description="keyword ? '当前页没有匹配的医生' : '暂无可问诊医生'"
    >
      <a-space direction="vertical" :size="12" align="center">
        <a-typography-text type="secondary">
          {{ keyword ? '可以清空搜索词或切换科室后再试。' : '请切换科室或稍后再试。' }}
        </a-typography-text>
        <a-button v-if="keyword" @click="keyword = ''">清空搜索</a-button>
        <a-button v-else @click="loadDoctors(1)">刷新</a-button>
      </a-space>
    </a-empty>

    <template v-else>
      <a-row :gutter="[16, 16]">
        <a-col
          v-for="doctor in visibleDoctors"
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
              <a-tag color="blue">{{ doctor.departmentName || '未分科' }}</a-tag>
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
      cancel-text="取消"
      @ok="submitOrder"
      @cancel="closeOrderModal"
    >
      <a-descriptions v-if="activeDoctor" :column="{ xs: 1, sm: 2 }" size="small" bordered class="modal-block">
        <a-descriptions-item label="医生">
          {{ activeDoctor.name }} {{ activeDoctor.title }}
        </a-descriptions-item>
        <a-descriptions-item label="科室">{{ activeDoctor.departmentName }}</a-descriptions-item>
        <a-descriptions-item label="问诊费">
          {{ money(activeDoctor.consultationFee) }}
        </a-descriptions-item>
        <a-descriptions-item label="状态"><a-tag color="green">在线</a-tag></a-descriptions-item>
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
.filter-select {
  width: 220px;
}

.filter-input {
  width: 260px;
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
  min-height: 96px;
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

@media (max-width: 575px) {
  .filter-select,
  .filter-input {
    width: 100%;
  }
}
</style>