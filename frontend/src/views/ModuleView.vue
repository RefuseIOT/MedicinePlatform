<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const search = ref('')
const filter = ref('ALL')
const selected = ref(null)
const toast = ref('')

const modules = {
  'PATIENT:prescriptions': {
    eyebrow: '用药记录', title: '我的处方', description: '查看医生开具的处方、审核进度和用药说明。',
    stats: [['2', '全部处方'], ['1', '待药师审核'], ['1', '已通过']],
    filters: [['ALL', '全部状态'], ['PENDING_REVIEW', '待审核'], ['APPROVED', '已通过']],
    columns: ['处方信息', '诊断 / 医生', '金额', '状态'],
    rows: [
      { id: 'RX20261206001', name: '在线问诊处方', meta: '2026-12-06 10:32', detail: '上呼吸道感染 · 李医生', amount: '¥46.80', status: 'PENDING_REVIEW', statusText: '待药师审核', tone: 'warning', note: '阿莫西林胶囊 0.5g，每日3次；复方氨酚烷胺片，每日2次。' },
      { id: 'RX20261201018', name: '复诊处方', meta: '2026-12-01 15:08', detail: '过敏性鼻炎 · 周医生', amount: '¥32.50', status: 'APPROVED', statusText: '审核通过', tone: 'success', note: '氯雷他定片 10mg，每晚1次；如有不适请及时复诊。' },
    ], actions: ['查看用药说明'], actionLabel: '查看处方',
  },
  'DOCTOR:orders': {
    eyebrow: '接诊中心', title: '接诊队列', description: '处理患者提交的待接诊订单，查看病情摘要并决定是否接诊。',
    stats: [['3', '待处理'], ['2', '今日已接诊'], ['8分', '平均响应']],
    filters: [['ALL', '全部订单'], ['PENDING', '待接诊'], ['ACCEPTED', '已接诊']],
    columns: ['患者 / 订单号', '病情摘要', '提交时间', '状态'],
    rows: [
      { id: 'OD20261206031', name: '张患者', meta: '38岁 · 男', detail: '夜间呼吸不畅，持续约一周，偶有胸闷。', amount: '10:28', status: 'PENDING', statusText: '待接诊', tone: 'warning', note: '患者自述无药物过敏史，近期未服用相关药物。' },
      { id: 'OD20261206027', name: '陈患者', meta: '26岁 · 女', detail: '咽痛、低热两天，伴轻微咳嗽。', amount: '09:46', status: 'PENDING', statusText: '待接诊', tone: 'warning', note: '体温最高 37.8℃，无基础疾病。' },
      { id: 'OD20261206018', name: '刘患者', meta: '51岁 · 男', detail: '血压近期波动，希望调整用药建议。', amount: '08:35', status: 'ACCEPTED', statusText: '已接诊', tone: 'success', note: '既往高血压病史 6 年，需进一步询问当前用药。' },
    ], actions: ['接诊', '拒绝'], actionLabel: '处理订单',
  },
  'DOCTOR:consultations': {
    eyebrow: '在线诊室', title: '进行中问诊', description: '继续患者沟通、补充问诊记录，并在信息完整后形成诊断。',
    stats: [['2', '进行中'], ['5', '未读消息'], ['12分', '平均问诊']],
    filters: [['ALL', '全部会话'], ['UNREAD', '有新消息'], ['ACTIVE', '进行中']],
    columns: ['患者 / 会话', '最后一条消息', '更新时间', '状态'],
    rows: [
      { id: 'CS20261206009', name: '张患者', meta: '订单 OD20261206031', detail: '患者：晚上躺下以后会更明显。', amount: '刚刚', status: 'UNREAD', statusText: '3条新消息', tone: 'danger', note: '问诊记录：夜间呼吸不畅，持续约一周。建议进一步询问既往心肺疾病及近期检查结果。' },
      { id: 'CS20261206006', name: '陈患者', meta: '订单 OD20261206027', detail: '医生：请测量并告知目前体温。', amount: '8分钟前', status: 'ACTIVE', statusText: '等待回复', tone: 'info', note: '问诊记录：咽痛、低热两天，暂未形成诊断。' },
    ], actions: ['进入问诊'], actionLabel: '打开会话',
  },
  'DOCTOR:prescriptions': {
    eyebrow: '电子处方', title: '处方管理', description: '管理处方草稿、提交药师审核并追踪审核结果。',
    stats: [['1', '草稿'], ['2', '待审核'], ['12', '本月已通过']],
    filters: [['ALL', '全部处方'], ['DRAFT', '草稿'], ['REVIEWING', '审核中'], ['APPROVED', '已通过']],
    columns: ['处方号 / 患者', '诊断', '创建时间', '状态'],
    rows: [
      { id: 'RX20261206008', name: '张患者', meta: '处方草稿', detail: '待补充诊断和药品明细', amount: '10:46', status: 'DRAFT', statusText: '草稿', tone: 'muted', note: '尚未提交。完成诊断、药品、剂量、频次和疗程后可提交药师审核。' },
      { id: 'RX20261206003', name: '陈患者', meta: '在线问诊处方', detail: '急性上呼吸道感染', amount: '09:58', status: 'REVIEWING', statusText: '药师审核中', tone: 'warning', note: '阿莫西林胶囊 0.5g，每日3次，共3天。' },
      { id: 'RX20261205021', name: '赵患者', meta: '复诊处方', detail: '过敏性鼻炎', amount: '昨天', status: 'APPROVED', statusText: '审核通过', tone: 'success', note: '氯雷他定片 10mg，每晚1次，共7天。' },
    ], actions: ['编辑处方', '提交审核'], actionLabel: '查看详情',
  },
  'PHARMACIST:review': {
    eyebrow: '处方审核', title: '审方队列', description: '核对诊断、药品剂量及相互作用，记录专业审核意见。',
    stats: [['4', '待审核'], ['7分', '平均用时'], ['98.2%', '本月通过率']],
    filters: [['ALL', '全部处方'], ['PENDING', '待审核'], ['HIGH_RISK', '风险提示']],
    columns: ['处方 / 患者', '诊断与药品', '提交医生', '风险状态'],
    rows: [
      { id: 'RX20261206003', name: '陈患者', meta: '09:58 提交', detail: '急性上呼吸道感染 · 2种药品', amount: '李医生', status: 'PENDING', statusText: '待审核', tone: 'warning', note: '阿莫西林胶囊 0.5g，每日3次；复方氨酚烷胺片，每日2次。患者无已知药物过敏。' },
      { id: 'RX20261206001', name: '张患者', meta: '09:42 提交', detail: '支气管炎 · 3种药品', amount: '周医生', status: 'HIGH_RISK', statusText: '剂量需核对', tone: 'danger', note: '系统规则提示：其中一项药品剂量高于常用范围，请重点复核。' },
      { id: 'RX20261205026', name: '王患者', meta: '昨天提交', detail: '过敏性鼻炎 · 1种药品', amount: '赵医生', status: 'PENDING', statusText: '待审核', tone: 'warning', note: '氯雷他定片 10mg，每晚1次，共7天。' },
    ], actions: ['审核通过', '填写驳回意见'], actionLabel: '开始审核',
  },
  'PHARMACIST:dispense': {
    eyebrow: '发药登记', title: '处方核销', description: '核验处方有效状态和患者信息，完成发药及核销登记。',
    stats: [['3', '待核销'], ['8', '今日已发药'], ['0', '异常记录']],
    filters: [['ALL', '全部记录'], ['APPROVED', '待核销'], ['DISPENSED', '已核销']],
    columns: ['处方 / 患者', '药品明细', '有效期', '状态'],
    rows: [
      { id: 'RX20261205021', name: '赵患者', meta: '手机号 138****8017', detail: '氯雷他定片 × 1盒', amount: '至 12-12', status: 'APPROVED', statusText: '待核销', tone: 'warning', note: '核销前请核验患者身份、处方号和实发药品数量。' },
      { id: 'RX20261205018', name: '孙患者', meta: '手机号 138****8032', detail: '布洛芬缓释胶囊 × 1盒', amount: '至 12-10', status: 'APPROVED', statusText: '待核销', tone: 'warning', note: '处方审核已通过，目前在有效期内。' },
      { id: 'RX20261204009', name: '钱患者', meta: '手机号 138****8051', detail: '蒙脱石散 × 2盒', amount: '已完成', status: 'DISPENSED', statusText: '已核销', tone: 'success', note: '核销时间：2026-12-05 16:20；操作药师：王药师。' },
    ], actions: ['确认核销'], actionLabel: '核验处方',
  },
  'PHARMACIST:drugs': {
    eyebrow: '基础数据', title: '药品目录', description: '查询药品规格、库存状态和使用说明，维护可开具状态。',
    stats: [['128', '药品总数'], ['116', '正常启用'], ['5', '库存预警']],
    filters: [['ALL', '全部药品'], ['ENABLED', '正常启用'], ['LOW_STOCK', '库存预警'], ['DISABLED', '已停用']],
    columns: ['药品名称 / 编码', '规格与生产企业', '参考库存', '状态'],
    rows: [
      { id: 'DRUG00031', name: '阿莫西林胶囊', meta: '处方药 · 西药', detail: '0.25g×24粒 · XX制药有限公司', amount: '286盒', status: 'ENABLED', statusText: '正常启用', tone: 'success', note: '用法参考：口服。实际剂量和疗程应由医生根据患者情况确定。' },
      { id: 'DRUG00052', name: '氯雷他定片', meta: '非处方药 · 西药', detail: '10mg×12片 · XX药业', amount: '18盒', status: 'LOW_STOCK', statusText: '库存预警', tone: 'warning', note: '当前库存低于预警阈值 20 盒，建议及时补充。' },
      { id: 'DRUG00087', name: '复方氨酚烷胺片', meta: '非处方药 · 西药', detail: '12片/盒 · XX制药', amount: '0盒', status: 'DISABLED', statusText: '暂不可用', tone: 'muted', note: '因库存为零暂时停止开具。' },
    ], actions: ['编辑药品'], actionLabel: '查看药品',
  },
  'ADMIN:users': {
    eyebrow: '人员与权限', title: '账号管理', description: '新增医生、药师和管理员账号，维护启停状态及角色权限。',
    stats: [['24', '医生账号'], ['6', '药师账号'], ['2', '管理员账号']],
    filters: [['ALL', '全部角色'], ['DOCTOR', '医生'], ['PHARMACIST', '药师'], ['ADMIN', '管理员'], ['DISABLED', '已停用']],
    columns: ['姓名 / 手机号', '角色与所属', '最近登录', '账号状态'],
    rows: [
      { id: 'U2001', name: '李医生', meta: '138****8002', detail: '医生 · 呼吸内科', amount: '今天 09:12', status: 'DOCTOR', statusText: '正常', tone: 'success', note: '工号 DOC-2001；账号由管理员创建，用户不能自行注册医生身份。' },
      { id: 'U3001', name: '王药师', meta: '138****8003', detail: '药师 · 中心药房', amount: '今天 08:45', status: 'PHARMACIST', statusText: '正常', tone: 'success', note: '工号 PHA-3001；具备审方和处方核销权限。' },
      { id: 'U2008', name: '周医生', meta: '138****8028', detail: '医生 · 全科医学科', amount: '12-03 16:20', status: 'DISABLED', statusText: '已停用', tone: 'muted', note: '账号停用后不能登录，历史业务数据仍保留。' },
    ], actions: ['重置密码', '启用/停用'], actionLabel: '管理账号', primary: '新增人员账号',
  },
  'ADMIN:prescriptions': {
    eyebrow: '业务监管', title: '处方查询', description: '按条件查询平台处方及流转记录，敏感字段按权限脱敏展示。',
    stats: [['36', '今日新增'], ['4', '审核中'], ['2', '今日驳回']],
    filters: [['ALL', '全部状态'], ['REVIEWING', '审核中'], ['APPROVED', '已通过'], ['REJECTED', '已驳回']],
    columns: ['处方号 / 患者', '医生与诊断', '更新时间', '流转状态'],
    rows: [
      { id: 'RX20261206003', name: '陈患者', meta: '手机号已脱敏', detail: '李医生 · 急性上呼吸道感染', amount: '10:06', status: 'REVIEWING', statusText: '审核中', tone: 'warning', note: '流转：医生提交 → 等待药师审核。管理员仅查看，不参与业务审批。' },
      { id: 'RX20261205021', name: '赵患者', meta: '手机号已脱敏', detail: '周医生 · 过敏性鼻炎', amount: '昨天', status: 'APPROVED', statusText: '审核通过', tone: 'success', note: '流转：医生提交 → 药师审核通过 → 等待核销。' },
      { id: 'RX20261205014', name: '刘患者', meta: '手机号已脱敏', detail: '赵医生 · 胃肠功能紊乱', amount: '昨天', status: 'REJECTED', statusText: '已驳回', tone: 'danger', note: '驳回原因：药品用量信息不完整；医生已收到修改提醒。' },
    ], actions: ['查看流转记录'], actionLabel: '查看详情',
  },
  'ADMIN:statistics': {
    eyebrow: '运行分析', title: '统计与日志', description: '查看核心业务指标和关键操作日志，辅助系统运行审计。',
    stats: [['126', '今日问诊'], ['92.4%', '接诊率'], ['96.8%', '处方通过率']],
    filters: [['ALL', '全部日志'], ['ACCOUNT', '账号操作'], ['PRESCRIPTION', '处方操作'], ['SECURITY', '安全事件']],
    columns: ['操作人 / 日志编号', '操作内容', '发生时间', '类型'],
    rows: [
      { id: 'LOG20261206091', name: '管理员', meta: 'IP 192.168.*.*', detail: '创建医生账号 DOC-2012', amount: '10:35:22', status: 'ACCOUNT', statusText: '账号操作', tone: 'info', note: '记录目标账号、操作人、时间、结果和 traceId；密码等敏感信息不写入日志。' },
      { id: 'LOG20261206086', name: '王药师', meta: 'IP 192.168.*.*', detail: '审核通过处方 RX20261205021', amount: '10:18:07', status: 'PRESCRIPTION', statusText: '处方操作', tone: 'success', note: '处方状态由 REVIEWING 变更为 APPROVED。' },
      { id: 'LOG20261206072', name: '系统', meta: '登录安全策略', detail: '账号连续登录失败触发限制', amount: '09:42:31', status: 'SECURITY', statusText: '安全事件', tone: 'danger', note: '手机号和网络地址均已脱敏，完整信息仅限授权审计人员查看。' },
    ], actions: ['查看日志详情'], actionLabel: '查看详情',
  },
}

const key = computed(() => `${String(route.meta.role || '')}:${String(route.params.module || '')}`)
const config = computed(() => modules[key.value] || modules['PATIENT:prescriptions'])
const rows = computed(() => config.value.rows.filter((row) => {
  const matchesFilter = filter.value === 'ALL' || row.status === filter.value
  const term = search.value.trim().toLowerCase()
  return matchesFilter && (!term || [row.id, row.name, row.meta, row.detail].some((value) => String(value).toLowerCase().includes(term)))
}))

watch(key, () => { search.value = ''; filter.value = 'ALL'; selected.value = null; toast.value = '' }, { immediate: true })
function showDetail(row) { selected.value = row; toast.value = '' }
function perform(action) {
  toast.value = `${action}已在前端演示环境完成；接入后端后将保存真实结果。`
  if (action === '接诊' && selected.value) Object.assign(selected.value, { status: 'ACCEPTED', statusText: '已接诊', tone: 'success' })
  if (action === '审核通过' && selected.value) Object.assign(selected.value, { status: 'APPROVED', statusText: '审核通过', tone: 'success' })
  if (action === '确认核销' && selected.value) Object.assign(selected.value, { status: 'DISPENSED', statusText: '已核销', tone: 'success' })
}
</script>

<template>
  <div class="module-page">
    <div class="page-heading split">
      <div><p class="kicker green">{{ config.eyebrow }}</p><h1>{{ config.title }}</h1><p>{{ config.description }}</p></div>
      <button v-if="config.primary" class="primary-button" @click="toast = '新增账号表单将在后端账号接口完成后正式保存。'">＋ {{ config.primary }}</button>
    </div>
    <div class="demo-banner"><b>前端功能预览</b><span>当前展示演示数据，不会读取或写入数据库；后端接口完成后统一切换真实数据。</span></div>
    <section class="metric-strip"><article v-for="item in config.stats" :key="item[1]"><b>{{ item[0] }}</b><span>{{ item[1] }}</span></article></section>
    <section class="business-card">
      <div class="business-toolbar">
        <div class="search-box"><span>⌕</span><input v-model="search" :placeholder="`搜索${config.title}…`" /></div>
        <select v-model="filter"><option v-for="item in config.filters" :key="item[0]" :value="item[0]">{{ item[1] }}</option></select>
        <span class="result-count">共 {{ rows.length }} 条</span>
      </div>
      <div class="data-table">
        <div class="table-row table-head"><span v-for="column in config.columns" :key="column">{{ column }}</span><span>操作</span></div>
        <button v-for="row in rows" :key="row.id" class="table-row table-body" @click="showDetail(row)">
          <span><b>{{ row.name }}</b><small>{{ row.id }} · {{ row.meta }}</small></span>
          <span class="cell-detail">{{ row.detail }}</span><span>{{ row.amount }}</span>
          <span><i class="status-pill" :class="row.tone">{{ row.statusText }}</i></span><span class="row-action">{{ config.actionLabel }} →</span>
        </button>
        <div v-if="!rows.length" class="table-empty"><span>⌕</span><b>没有匹配的记录</b><p>请调整搜索词或筛选条件。</p></div>
      </div>
    </section>
    <div v-if="selected" class="drawer-mask" @click.self="selected = null">
      <aside class="detail-drawer">
        <button class="drawer-close" @click="selected = null">×</button>
        <p class="kicker green">详情预览</p><h2>{{ selected.name }}</h2><p class="drawer-id">{{ selected.id }} · {{ selected.meta }}</p>
        <div class="drawer-status"><span>当前状态</span><i class="status-pill" :class="selected.tone">{{ selected.statusText }}</i></div>
        <section><h3>业务摘要</h3><p>{{ selected.detail }}</p></section>
        <section><h3>补充信息</h3><p>{{ selected.note }}</p></section>
        <div v-if="toast" class="toast-success">✓ {{ toast }}</div>
        <div class="drawer-actions"><button v-for="(action, index) in config.actions" :key="action" :class="index === 0 ? 'primary-button' : 'secondary-button'" @click="perform(action)">{{ action }}</button></div>
        <small class="drawer-tip">此处操作仅更新当前页面的演示状态，刷新后会恢复。</small>
      </aside>
    </div>
  </div>
</template>
