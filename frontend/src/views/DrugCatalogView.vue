<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { drugApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore(), drugs = ref([]), loading = ref(true), error = ref(''), busy = ref(false), notice = ref('')
const keyword = ref(''), status = ref(''), page = ref(1), total = ref(0), size = 10, editing = ref(null), creating = ref(false)
const form = reactive({ code: '', name: '', specification: '', unitPrice: '', prescriptionRequired: true })
const canMaintain = computed(() => ['ADMIN', 'PHARMACIST'].includes(auth.user?.role))
const pages = computed(() => Math.max(1, Math.ceil(total.value / size)))
async function load() {
  loading.value = true; error.value = ''
  try { const data = await drugApi.list({ keyword: keyword.value, status: status.value, page: page.value, size }); drugs.value = data?.items || []; total.value = Number(data?.total || 0) }
  catch (e) { error.value = e.status === 403 ? `无权访问药品目录：${e.message}` : e.message }
  finally { loading.value = false }
}
function resetForm(drug) {
  Object.assign(form, drug ? { name: drug.name, specification: drug.specification, prescriptionRequired: drug.prescriptionRequired, unitPrice: String(drug.unitPrice) } : { code: '', name: '', specification: '', unitPrice: '', prescriptionRequired: true })
}
function edit(drug) { editing.value = drug; creating.value = false; resetForm(drug) }
function validate() { return form.name.trim() && form.specification.trim() && /^\d+(\.\d{1,2})?$/.test(form.unitPrice) }
async function save() {
  if (!validate() || (creating.value && !form.code.trim())) return (error.value = '请完整填写编码、名称、规格和最多两位小数的非负价格')
  busy.value = true; error.value = ''; notice.value = ''
  try {
    if (creating.value) await drugApi.create({ code: form.code.trim(), name: form.name.trim(), specification: form.specification.trim(), unitPrice: form.unitPrice, prescriptionRequired: form.prescriptionRequired })
    else {
      const updated = await drugApi.update(editing.value.id, { name: form.name.trim(), specification: form.specification.trim(), prescriptionRequired: form.prescriptionRequired, version: editing.value.version })
      if (String(form.unitPrice) !== String(editing.value.unitPrice)) await drugApi.changePrice(editing.value.id, { unitPrice: form.unitPrice, version: updated.version })
    }
    notice.value = '药品信息已保存'; editing.value = null; creating.value = false; await load()
  } catch (e) { error.value = e.status === 409 ? `版本冲突，请刷新后重试：${e.message}` : e.message }
  finally { busy.value = false }
}
async function toggle(drug) {
  busy.value = true; error.value = ''
  try { await drugApi.changeStatus(drug.id, { status: drug.status === 'ENABLED' ? 'DISABLED' : 'ENABLED', version: drug.version }); await load() }
  catch (e) { error.value = e.message }
  finally { busy.value = false }
}
onMounted(load)
</script>

<template>
  <div>
    <div class="page-heading split"><div><p class="kicker green">药品基础数据</p><h1>药品目录</h1><p>仅展示后端真实字段，不展示库存、库存预警或生产企业。</p></div><button v-if="canMaintain" class="primary-button" @click="creating = true; editing = null; resetForm()">＋ 新增药品</button></div>
    <div class="business-toolbar"><div class="search-box"><span>⌕</span><input v-model="keyword" placeholder="搜索编码、名称或规格" @keyup.enter="page = 1; load()" /></div><select v-model="status" @change="page = 1; load()"><option value="">全部状态</option><option value="ENABLED">已启用</option><option value="DISABLED">已停用</option></select><button class="secondary-button" @click="page = 1; load()">查询</button><span class="result-count">共 {{ total }} 条</span></div>
    <div v-if="notice" class="toast-success">✓ {{ notice }}</div><div v-if="error" class="notice error-notice"><b>{{ error }}</b><button @click="load">重试</button></div>
    <div v-if="loading" class="loading-state"><i></i><p>正在加载药品…</p></div>
    <section v-else class="drug-grid"><article v-for="drug in drugs" :key="String(drug.id)"><div><i class="status-pill" :class="drug.status === 'ENABLED' ? 'success' : 'muted'">{{ drug.status }}</i><h3>{{ drug.name }}</h3><p>{{ drug.code }} · {{ drug.specification }}</p></div><b>¥{{ String(drug.unitPrice) }}</b><small>{{ drug.prescriptionRequired ? '处方药' : '非处方药' }} · ID {{ drug.id }} · version {{ drug.version }}</small><div v-if="canMaintain"><button class="secondary-button" @click="edit(drug)">编辑/调价</button><button class="secondary-button" :disabled="busy" @click="toggle(drug)">{{ drug.status === 'ENABLED' ? '停用' : '启用' }}</button></div></article><div v-if="!drugs.length" class="empty-state"><span>⌕</span><p>没有匹配的药品。</p></div></section>
    <div class="pager"><button :disabled="page <= 1" @click="page--; load()">上一页</button><span>{{ page }} / {{ pages }}</span><button :disabled="page >= pages" @click="page++; load()">下一页</button></div>
    <div v-if="creating || editing" class="drawer-mask" @click.self="creating = false; editing = null"><aside class="detail-drawer"><button class="drawer-close" @click="creating = false; editing = null">×</button><p class="kicker green">{{ creating ? '新增药品' : '编辑药品' }}</p><h2>{{ creating ? '录入目录' : editing.name }}</h2><div class="drug-form"><label v-if="creating">药品编码<input v-model="form.code" /></label><label>名称<input v-model="form.name" /></label><label>规格<input v-model="form.specification" /></label><label>价格（字符串安全传输）<input v-model="form.unitPrice" inputmode="decimal" /></label><label class="check"><input v-model="form.prescriptionRequired" type="checkbox" />处方药</label><button class="primary-button" :disabled="busy" @click="save">{{ busy ? '保存中…' : '保存' }}</button></div></aside></div>
  </div>
</template>
