<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { Modal, message } from 'ant-design-vue'
import { adminApi, catalogApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const SIZE = 20
const users = ref([])
const departments = ref([])
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const role = ref('')
const status = ref('')
const page = ref(1)
const total = ref(0)
const togglingId = ref(null)

const createOpen = ref(false)
const submitting = ref(false)
const formError = ref('')
const createFormRef = ref()
const createModel = reactive({
  phone: '',
  password: '123456',
  name: '',
  role: 'DOCTOR',
  departmentId: undefined,
  title: '',
  specialty: '',
  consultationFee: 30,
  introduction: '',
  online: true,
})

const resetOpen = ref(false)
const resetting = ref(false)
const resetTarget = ref(null)
const resetFormRef = ref()
const resetModel = reactive({ password: '123456' })

const roleLabel = { PATIENT: '患者', DOCTOR: '医生', PHARMACIST: '药师', ADMIN: '管理员' }
const ROLE_COLOR = { PATIENT: 'default', DOCTOR: 'blue', PHARMACIST: 'cyan', ADMIN: 'purple' }
const ROLE_FILTER_OPTIONS = [
  { value: '', label: '全部角色' },
  { value: 'DOCTOR', label: '医生' },
  { value: 'PHARMACIST', label: '药师' },
  { value: 'ADMIN', label: '管理员' },
]
const STATUS_FILTER_OPTIONS = [
  { value: '', label: '全部状态' },
  { value: 'ACTIVE', label: '正常' },
  { value: 'DISABLED', label: '已停用' },
]
const CREATE_ROLE_OPTIONS = [
  { value: 'DOCTOR', label: '医生' },
  { value: 'PHARMACIST', label: '药师' },
  { value: 'ADMIN', label: '管理员' },
]

const columns = [
  { title: '账号', key: 'account', width: 280 },
  { title: '角色', dataIndex: 'role', key: 'role', width: 120 },
  { title: '手机号', dataIndex: 'phoneMasked', key: 'phoneMasked', width: 170 },
  { title: '状态', key: 'status', width: 180 },
  { title: '操作', key: 'actions', width: 120 },
]

const counts = computed(() => ({
  DOCTOR: users.value.filter((u) => u.role === 'DOCTOR').length,
  PHARMACIST: users.value.filter((u) => u.role === 'PHARMACIST').length,
  ADMIN: users.value.filter((u) => u.role === 'ADMIN').length,
}))
const departmentOptions = computed(() => departments.value.map((item) => ({
  value: String(item.id),
  label: item.name,
})))
const pagination = computed(() => ({
  current: page.value,
  pageSize: SIZE,
  total: total.value,
  showSizeChanger: false,
  showTotal: (count) => `共 ${count} 个账号`,
}))
const createRules = computed(() => {
  const isDoctor = createModel.role === 'DOCTOR'
  return {
    phone: [
      { required: true, message: '请输入 11 位手机号', trigger: 'blur' },
      { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的 11 位手机号', trigger: 'blur' },
    ],
    password: [
      { required: true, message: '密码至少 6 位', trigger: 'blur' },
      { min: 6, max: 64, message: '密码长度需在 6~64 位之间', trigger: 'blur' },
    ],
    name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
    departmentId: isDoctor ? [{ required: true, message: '医生必须选择科室', trigger: 'change' }] : [],
    title: isDoctor ? [{ required: true, message: '请填写职称', trigger: 'blur' }] : [],
    specialty: isDoctor ? [{ required: true, message: '请填写擅长领域', trigger: 'blur' }] : [],
    consultationFee: isDoctor ? [{ required: true, message: '请填写问诊费', trigger: 'change' }] : [],
  }
})
const resetRules = {
  password: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6~64 位之间', trigger: 'blur' },
  ],
}

function isSelf(user) { return String(user.id) === String(auth.user?.id) }

async function load(next = page.value) {
  loading.value = true
  error.value = ''
  try {
    const data = await adminApi.users({
      keyword: keyword.value,
      role: role.value,
      status: status.value,
      page: next,
      size: SIZE,
    })
    users.value = data?.items || []
    total.value = data?.total || 0
    page.value = data?.page || next
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function loadDepartments() {
  try {
    const data = await catalogApi.departments()
    departments.value = data?.items || data || []
  } catch {
    departments.value = []
  }
}

function search() { load(1) }

function resetFilters() {
  keyword.value = ''
  role.value = ''
  status.value = ''
  load(1)
}

function onTableChange(nextPagination) {
  if (nextPagination.current !== page.value) load(nextPagination.current)
}

function openCreate() {
  Object.assign(createModel, {
    phone: '',
    password: '123456',
    name: '',
    role: 'DOCTOR',
    departmentId: undefined,
    title: '',
    specialty: '',
    consultationFee: 30,
    introduction: '',
    online: true,
  })
  formError.value = ''
  createOpen.value = true
  nextTick(() => createFormRef.value?.clearValidate())
}

function onRoleChange() {
  nextTick(() => createFormRef.value?.clearValidate())
}

async function createUser() {
  formError.value = ''
  try {
    await createFormRef.value.validate()
  } catch {
    return
  }
  if (submitting.value) return
  submitting.value = true
  try {
    const isDoctor = createModel.role === 'DOCTOR'
    const body = {
      ...createModel,
      name: createModel.name.trim(),
      departmentId: isDoctor ? createModel.departmentId : null,
      consultationFee: isDoctor ? createModel.consultationFee : null,
    }
    await adminApi.createUser(body)
    message.success('账号创建成功，数据已保存到后端。')
    createOpen.value = false
    await load(1)
  } catch (e) {
    formError.value = e.message
  } finally {
    submitting.value = false
  }
}

async function changeStatus(user, nextStatus) {
  togglingId.value = user.id
  try {
    await adminApi.updateUserStatus(user.id, nextStatus)
    message.success('账号状态已更新。')
    await load(page.value)
  } catch (e) {
    message.error(e.message)
  } finally {
    togglingId.value = null
  }
}

function toggleStatus(user, checked) {
  if (!checked && isSelf(user)) {
    message.warning('不能停用自己的账号')
    return
  }
  if (checked) {
    changeStatus(user, 'ACTIVE')
    return
  }
  Modal.confirm({
    title: '停用账号',
    content: `停用后「${user.name}」将无法登录，确定继续？`,
    okText: '停用',
    okType: 'danger',
    cancelText: '取消',
    onOk: () => changeStatus(user, 'DISABLED'),
  })
}

function openReset(user) {
  resetTarget.value = user
  resetModel.password = '123456'
  resetOpen.value = true
  nextTick(() => resetFormRef.value?.clearValidate())
}

async function submitReset() {
  try {
    await resetFormRef.value.validate()
  } catch {
    return
  }
  if (resetting.value) return
  resetting.value = true
  try {
    await adminApi.resetPassword(resetTarget.value.id, resetModel.password)
    message.success('密码已重置。')
    resetOpen.value = false
  } catch (e) {
    message.error(e.message)
  } finally {
    resetting.value = false
  }
}

onMounted(() => {
  load()
  loadDepartments()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">账号管理</h1>
        <p class="page-sub">医生、药师和管理员账号只能由管理员创建。</p>
      </div>
      <div class="page-actions">
        <a-button type="primary" @click="openCreate">＋ 新增人员账号</a-button>
      </div>
    </div>

    <a-alert type="info" show-icon message="账号数据来自真实接口">
      <template #description>创建医生时，后端会在同一事务中写入用户和医生档案。</template>
    </a-alert>

    <a-row :gutter="[16, 16]">
      <a-col :xs="24" :sm="8">
        <a-card>
          <a-statistic title="当前页医生" :value="counts.DOCTOR" />
        </a-card>
      </a-col>
      <a-col :xs="24" :sm="8">
        <a-card>
          <a-statistic title="当前页药师" :value="counts.PHARMACIST" />
        </a-card>
      </a-col>
      <a-col :xs="24" :sm="8">
        <a-card>
          <a-statistic title="当前页管理员" :value="counts.ADMIN" />
        </a-card>
      </a-col>
    </a-row>

    <a-card>
      <a-form layout="inline" @finish="search">
        <a-form-item label="关键字">
          <a-input
            v-model:value="keyword"
            placeholder="搜索姓名或手机号"
            allow-clear
            class="keyword-input"
            @press-enter="search"
          />
        </a-form-item>
        <a-form-item label="角色">
          <a-select
            v-model:value="role"
            :options="ROLE_FILTER_OPTIONS"
            class="select"
            @change="search"
          />
        </a-form-item>
        <a-form-item label="状态">
          <a-select
            v-model:value="status"
            :options="STATUS_FILTER_OPTIONS"
            class="select"
            @change="search"
          />
        </a-form-item>
        <a-form-item>
          <a-space>
            <a-button type="primary" html-type="submit" :loading="loading">查询</a-button>
            <a-button :disabled="loading" @click="resetFilters">重置</a-button>
          </a-space>
        </a-form-item>
      </a-form>
    </a-card>

    <a-alert v-if="error" type="error" show-icon :message="error">
      <template #action>
        <a-button size="small" :loading="loading" @click="load(page)">重试</a-button>
      </template>
    </a-alert>

    <a-card title="账号列表" :body-style="{ padding: 0 }">
      <template #extra>
        <span class="muted">共 {{ total }} 个账号</span>
      </template>
      <a-table
        :columns="columns"
        :data-source="users"
        :loading="loading"
        :pagination="pagination"
        :scroll="{ x: 900 }"
        :locale="{ emptyText: '没有匹配账号' }"
        row-key="id"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'account'">
            <a-space>
              <a-avatar>{{ record.name?.slice(0, 1) }}</a-avatar>
              <div class="account-cell">
                <b>{{ record.name }}</b>
                <a-tag v-if="isSelf(record)" color="blue">当前账号</a-tag>
              </div>
            </a-space>
          </template>
          <template v-else-if="column.key === 'role'">
            <a-tag :color="ROLE_COLOR[record.role]">{{ roleLabel[record.role] || record.role }}</a-tag>
          </template>
          <template v-else-if="column.key === 'phoneMasked'">
            <span class="mono">{{ record.phoneMasked }}</span>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-space>
              <a-switch
                :checked="record.status === 'ACTIVE'"
                :loading="String(togglingId) === String(record.id)"
                :aria-label="record.status === 'ACTIVE' ? `停用 ${record.name} 的账号` : `启用 ${record.name} 的账号`"
                @change="(checked) => toggleStatus(record, checked)"
              />
              <span class="muted">{{ record.status === 'ACTIVE' ? '正常' : '已停用' }}</span>
            </a-space>
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-button type="link" size="small" @click="openReset(record)">重置密码</a-button>
          </template>
        </template>
      </a-table>
    </a-card>

    <a-modal
      v-model:open="createOpen"
      title="新增人员账号"
      ok-text="创建账号"
      cancel-text="取消"
      :width="640"
      :confirm-loading="submitting"
      @ok="createUser"
    >
      <a-alert type="info" show-icon message="患者不在此创建；患者使用公开注册功能。" class="modal-alert" />
      <a-alert v-if="formError" type="error" show-icon :message="formError" class="modal-alert" />
      <a-form
        ref="createFormRef"
        :model="createModel"
        :rules="createRules"
        layout="vertical"
        @finish="createUser"
      >
        <a-row :gutter="16">
          <a-col :xs="24" :sm="12">
            <a-form-item label="角色" name="role">
              <a-select v-model:value="createModel.role" :options="CREATE_ROLE_OPTIONS" @change="onRoleChange" />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="姓名" name="name">
              <a-input v-model:value="createModel.name" placeholder="真实姓名" :maxlength="50" />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="手机号" name="phone">
              <a-input v-model:value="createModel.phone" placeholder="11 位手机号" :maxlength="11" />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="初始密码" name="password">
              <a-input-password v-model:value="createModel.password" placeholder="至少 6 位" :maxlength="64" />
            </a-form-item>
          </a-col>
          <template v-if="createModel.role === 'DOCTOR'">
            <a-col :xs="24" :sm="12">
              <a-form-item label="科室" name="departmentId">
                <a-select
                  v-model:value="createModel.departmentId"
                  :options="departmentOptions"
                  placeholder="请选择科室"
                />
              </a-form-item>
            </a-col>
            <a-col :xs="24" :sm="12">
              <a-form-item label="职称" name="title">
                <a-input v-model:value="createModel.title" placeholder="如：主治医师" :maxlength="50" />
              </a-form-item>
            </a-col>
            <a-col :xs="24" :sm="12">
              <a-form-item label="擅长领域" name="specialty">
                <a-input v-model:value="createModel.specialty" placeholder="如：呼吸系统常见病" :maxlength="500" />
              </a-form-item>
            </a-col>
            <a-col :xs="24" :sm="12">
              <a-form-item label="问诊费（元）" name="consultationFee">
                <a-input-number
                  v-model:value="createModel.consultationFee"
                  :min="0"
                  :precision="2"
                  class="field-full"
                />
              </a-form-item>
            </a-col>
          </template>
        </a-row>
      </a-form>
    </a-modal>

    <a-modal
      v-model:open="resetOpen"
      :title="`重置「${resetTarget?.name || ''}」的密码`"
      ok-text="重置密码"
      cancel-text="取消"
      :width="480"
      :confirm-loading="resetting"
      @ok="submitReset"
    >
      <a-alert
        type="warning"
        show-icon
        message="重置后该账号的旧登录态将失效，请把新密码告知本人。"
        class="modal-alert"
      />
      <a-form ref="resetFormRef" :model="resetModel" :rules="resetRules" layout="vertical" @finish="submitReset">
        <a-form-item label="新密码" name="password">
          <a-input-password v-model:value="resetModel.password" placeholder="至少 6 位" :maxlength="64" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
.keyword-input {
  width: 220px;
}

.select {
  width: 150px;
}

.account-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  line-height: 1.4;
}

.field-full {
  width: 100%;
}

.modal-alert {
  margin-bottom: 16px;
}
</style>
