<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { PlusOutlined } from '@ant-design/icons-vue'
import { drugApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const drugs = ref([])
const loading = ref(true)
const error = ref('')
const keyword = ref('')
const status = ref('')
const page = ref(1)
const total = ref(0)
const size = 10

const editing = ref(null)
const creating = ref(false)
const formOpen = ref(false)
const formRef = ref(null)
const saving = ref(false)
const formError = ref('')
const togglingId = ref(null)

const form = reactive({
  code: '',
  name: '',
  specification: '',
  unitPrice: null,
  prescriptionRequired: true,
})

const safetyLoadingId = ref(null)
const safetySaving = ref(false)
const safetyError = ref('')
const safety = reactive({
  open: false,
  drug: null,
  version: 0,
  strength: null,
  doseUnit: '',
  maxDailyDose: null,
  maxDays: null,
  allergen: '',
  antibioticLevel: 'NONE',
})

const canMaintain = computed(() => ['ADMIN', 'PHARMACIST'].includes(auth.user?.role))

const columns = computed(() => {
  const base = [
    { title: '编码', dataIndex: 'code', key: 'code', width: 150 },
    { title: '药品名称', dataIndex: 'name', key: 'name' },
    { title: '规格', dataIndex: 'specification', key: 'specification', width: 170 },
    { title: '单价', dataIndex: 'unitPrice', key: 'unitPrice', align: 'right', width: 110 },
    { title: '类型', dataIndex: 'prescriptionRequired', key: 'prescriptionRequired', width: 110 },
    { title: '状态', dataIndex: 'status', key: 'status', width: 110 },
  ]
  if (canMaintain.value) base.push({ title: '操作', key: 'actions', width: 260 })
  return base
})

const pagination = computed(() => ({
  current: page.value,
  pageSize: size,
  total: total.value,
  showSizeChanger: false,
  showTotal: (count) => `共 ${count} 条`,
}))

const rules = computed(() => ({
  code: creating.value ? [{ required: true, message: '请输入药品编码', trigger: 'blur' }] : [],
  name: [{ required: true, message: '请输入药品名称', trigger: 'blur' }],
  specification: [{ required: true, message: '请输入药品规格', trigger: 'blur' }],
  unitPrice: [
    { required: true, message: '请输入药品价格', trigger: 'blur' },
    {
      validator: (_rule, value) =>
        /^\d+(\.\d{1,2})?$/.test(String(value ?? ''))
          ? Promise.resolve()
          : Promise.reject(new Error('价格需为最多两位小数的非负数字')),
      trigger: 'blur',
    },
  ],
}))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await drugApi.list({
      keyword: keyword.value,
      status: status.value,
      page: page.value,
      size,
    })
    drugs.value = data?.items || []
    total.value = Number(data?.total || 0)
  } catch (e) {
    error.value = e.status === 403 ? `无权访问药品目录：${e.message}` : e.message
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  load()
}

function onStatusChange() {
  page.value = 1
  load()
}

function onTableChange(pager) {
  page.value = pager.current || 1
  load()
}

function resetForm(drug) {
  Object.assign(
    form,
    drug
      ? {
          code: drug.code,
          name: drug.name,
          specification: drug.specification,
          prescriptionRequired: drug.prescriptionRequired,
          unitPrice: String(drug.unitPrice),
        }
      : { code: '', name: '', specification: '', unitPrice: null, prescriptionRequired: true },
  )
}

function openCreate() {
  creating.value = true
  editing.value = null
  formError.value = ''
  resetForm()
  formOpen.value = true
}

function openEdit(drug) {
  editing.value = drug
  creating.value = false
  formError.value = ''
  resetForm(drug)
  formOpen.value = true
}

async function save() {
  if (!formRef.value || saving.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  saving.value = true
  formError.value = ''
  const unitPrice = String(form.unitPrice ?? '')
  try {
    if (creating.value) {
      await drugApi.create({
        code: form.code.trim(),
        name: form.name.trim(),
        specification: form.specification.trim(),
        unitPrice,
        prescriptionRequired: form.prescriptionRequired,
      })
    } else {
      const updated = await drugApi.update(editing.value.id, {
        name: form.name.trim(),
        specification: form.specification.trim(),
        prescriptionRequired: form.prescriptionRequired,
        version: editing.value.version,
      })
      if (unitPrice !== String(editing.value.unitPrice)) {
        await drugApi.changePrice(editing.value.id, { unitPrice, version: updated.version })
      }
    }
    message.success('药品信息已保存')
    formOpen.value = false
    editing.value = null
    creating.value = false
    await load()
  } catch (e) {
    formError.value = e.status === 409 ? `版本冲突，请刷新后重试：${e.message}` : e.message
  } finally {
    saving.value = false
  }
}

function toggle(drug) {
  const next = drug.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  if (next === 'DISABLED') {
    Modal.confirm({
      title: `确认停用 ${drug.name}？`,
      content: '停用后医生开方时无法再选择该药品，已开具的处方不受影响。',
      okText: '确认停用',
      okType: 'danger',
      cancelText: '取消',
      onOk: () => changeStatus(drug, next),
    })
    return
  }
  changeStatus(drug, next)
}

async function changeStatus(drug, next) {
  togglingId.value = drug.id
  error.value = ''
  try {
    await drugApi.changeStatus(drug.id, { status: next, version: drug.version })
    message.success(next === 'ENABLED' ? '药品已启用' : '药品已停用')
    await load()
  } catch (e) {
    error.value =
      e.status === 409 ? `操作失败：药品版本已变化，请刷新后重试（${e.message}）` : e.message
  } finally {
    togglingId.value = null
  }
}

async function openSafety(drug) {
  safetyLoadingId.value = drug.id
  error.value = ''
  safetyError.value = ''
  try {
    const data = await drugApi.safety(drug.id)
    Object.assign(safety, {
      open: true,
      drug,
      version: data?.version ?? 0,
      strength: data?.strength ?? null,
      doseUnit: data?.doseUnit ?? '',
      maxDailyDose: data?.maxDailyDose ?? null,
      maxDays: data?.maxDays ?? null,
      allergen: data?.allergen ?? '',
      antibioticLevel: data?.antibioticLevel || 'NONE',
    })
  } catch (e) {
    error.value = e.status === 403 ? '只有药师或管理员能维护安全参数' : e.message
  } finally {
    safetyLoadingId.value = null
  }
}

const optionalText = (value) =>
  value === '' || value === null || value === undefined ? null : String(value)

async function saveSafety() {
  if (safetySaving.value || !safety.drug) return
  safetySaving.value = true
  safetyError.value = ''
  try {
    await drugApi.updateSafety(safety.drug.id, {
      version: safety.version,
      strength: optionalText(safety.strength),
      doseUnit: safety.doseUnit || null,
      maxDailyDose: optionalText(safety.maxDailyDose),
      maxDays:
        safety.maxDays === '' || safety.maxDays === null || safety.maxDays === undefined
          ? null
          : Number(safety.maxDays),
      allergen: safety.allergen || null,
      antibioticLevel: safety.antibioticLevel,
    })
    message.success('安全参数已保存，之后审方按新阈值判断')
    safety.open = false
    await load()
  } catch (e) {
    if (e.status === 409) {
      safety.open = false
      error.value = '安全参数已被其他人修改，请重新打开后再保存'
      message.error('安全参数已被其他人修改，请重新打开后再保存')
    } else if (e.status === 400) {
      safetyError.value = `参数不合法：${e.message}`
    } else {
      safetyError.value = e.message
    }
  } finally {
    safetySaving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">药品目录</h1>
        <p class="page-sub">仅展示后端真实字段，不展示库存、库存预警或生产企业。</p>
      </div>
      <div class="page-actions">
        <a-button v-if="canMaintain" type="primary" @click="openCreate">
          <template #icon><PlusOutlined /></template>
          新增药品
        </a-button>
      </div>
    </div>

    <a-alert v-if="error" type="error" show-icon :message="error">
      <template #action>
        <a-button size="small" @click="load">重试</a-button>
      </template>
    </a-alert>

    <a-card :bordered="false">
      <div class="toolbar table-toolbar">
        <a-input-search
          v-model:value="keyword"
          class="search"
          placeholder="搜索编码、名称或规格"
          allow-clear
          @search="onSearch"
        />
        <a-select v-model:value="status" class="status-select" @change="onStatusChange">
          <a-select-option value="">全部状态</a-select-option>
          <a-select-option value="ENABLED">已启用</a-select-option>
          <a-select-option value="DISABLED">已停用</a-select-option>
        </a-select>
        <a-button @click="onSearch">查询</a-button>
        <span class="grow" />
        <a-typography-text type="secondary">共 {{ total }} 条</a-typography-text>
      </div>

      <a-table
        :columns="columns"
        :data-source="drugs"
        :loading="loading"
        :pagination="pagination"
        :scroll="{ x: 900 }"
        row-key="id"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'code'">
            <span class="mono">{{ record.code }}</span>
          </template>
          <template v-else-if="column.key === 'name'">
            <strong>{{ record.name }}</strong>
          </template>
          <template v-else-if="column.key === 'unitPrice'">¥{{ record.unitPrice }}</template>
          <template v-else-if="column.key === 'prescriptionRequired'">
            <a-tag :color="record.prescriptionRequired ? 'blue' : undefined">
              {{ record.prescriptionRequired ? '处方药' : '非处方药' }}
            </a-tag>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="record.status === 'ENABLED' ? 'green' : undefined">
              {{ record.status === 'ENABLED' ? '已启用' : '已停用' }}
            </a-tag>
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-space :size="0">
              <a-button type="link" size="small" @click="openEdit(record)">编辑/调价</a-button>
              <a-button
                type="link"
                size="small"
                :loading="safetyLoadingId === record.id"
                @click="openSafety(record)"
              >
                安全参数
              </a-button>
              <a-button
                type="link"
                size="small"
                :danger="record.status === 'ENABLED'"
                :loading="togglingId === record.id"
                @click="toggle(record)"
              >
                {{ record.status === 'ENABLED' ? '停用' : '启用' }}
              </a-button>
            </a-space>
          </template>
        </template>
        <template #emptyText>
          <a-empty description="没有匹配的药品，试试更换关键词或清空筛选" />
        </template>
      </a-table>
    </a-card>

    <a-modal
      v-model:open="formOpen"
      :title="creating ? '新增药品' : '编辑药品'"
      :width="640"
      :confirm-loading="saving"
      ok-text="保存"
      cancel-text="取消"
      destroy-on-close
      @ok="save"
    >
      <a-alert v-if="formError" type="error" show-icon :message="formError" class="modal-alert" />
      <a-form ref="formRef" :model="form" :rules="rules" layout="vertical" @submit.prevent>
        <a-row :gutter="16">
          <a-col :xs="24" :sm="12">
            <a-form-item label="药品编码" name="code" extra="编码创建后不可修改">
              <a-input
                v-model:value="form.code"
                :disabled="!creating"
                placeholder="如 AMX-0250"
                allow-clear
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="药品名称" name="name">
              <a-input v-model:value="form.name" placeholder="如 阿莫西林胶囊" allow-clear />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="规格" name="specification">
              <a-input
                v-model:value="form.specification"
                placeholder="如 0.25g × 24 粒"
                allow-clear
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="单价（元）" name="unitPrice">
              <a-input-number
                v-model:value="form.unitPrice"
                class="field-control"
                string-mode
                min="0"
                :precision="2"
                placeholder="0.00"
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24">
            <a-form-item label="处方药标记">
              <a-switch
                v-model:checked="form.prescriptionRequired"
                checked-children="处方药"
                un-checked-children="非处方药"
              />
            </a-form-item>
          </a-col>
        </a-row>
      </a-form>
    </a-modal>

    <a-modal
      v-model:open="safety.open"
      :title="`安全参数 · ${safety.drug?.name || ''}`"
      :width="720"
      :confirm-loading="safetySaving"
      ok-text="保存"
      cancel-text="取消"
      destroy-on-close
      @ok="saveSafety"
    >
      <a-alert
        v-if="safetyError"
        type="error"
        show-icon
        :message="safetyError"
        class="modal-alert"
      />
      <a-typography-paragraph type="secondary">
        机器预审用；留空的字段表示该药不参与对应规则。当前版本 v{{ safety.version }}。
      </a-typography-paragraph>
      <a-form layout="vertical">
        <a-row :gutter="16">
          <a-col :xs="24" :sm="12">
            <a-form-item label="单次含量">
              <a-input-number
                v-model:value="safety.strength"
                class="field-control"
                string-mode
                :precision="3"
                placeholder="如 0.25"
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="剂量单位">
              <a-input
                v-model:value="safety.doseUnit"
                :maxlength="10"
                placeholder="g / mg / ml"
                allow-clear
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="每日最大剂量">
              <a-input-number
                v-model:value="safety.maxDailyDose"
                class="field-control"
                string-mode
                :precision="3"
                placeholder="如 1.5"
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="最长疗程（天）">
              <a-input-number
                v-model:value="safety.maxDays"
                class="field-control"
                :min="1"
                :max="365"
                :precision="0"
                placeholder="如 7"
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="成分标记">
              <a-input
                v-model:value="safety.allergen"
                :maxlength="32"
                placeholder="PENICILLIN / NSAID"
                allow-clear
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="抗菌药分级">
              <a-select v-model:value="safety.antibioticLevel" class="field-control">
                <a-select-option value="NONE">普通药品</a-select-option>
                <a-select-option value="RESTRICTED">限制使用级</a-select-option>
                <a-select-option value="SPECIAL">特殊使用级（禁止线上开具）</a-select-option>
              </a-select>
            </a-form-item>
          </a-col>
        </a-row>
        <a-alert
          type="info"
          show-icon
          message="单次含量与每日上限要同单位；分级为特殊使用级的药品，审方时会被标红并禁止线上开具。"
        />
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
.table-toolbar {
  margin-bottom: 16px;
}

.search {
  width: 280px;
}

.status-select {
  width: 140px;
}

.field-control {
  width: 100%;
}

.modal-alert {
  margin-bottom: 16px;
}

@media (max-width: 575px) {
  .search,
  .status-select {
    width: 100%;
  }
}
</style>
