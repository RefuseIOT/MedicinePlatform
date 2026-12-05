<script setup>
import { computed } from 'vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const config = computed(() => ({
  PATIENT: { eyebrow: '患者服务中心', title: '今天需要问诊吗？', copy: '按科室查找在线医生，发起图文问诊并随时跟踪处方状态。', primary: ['找医生', '/patient/doctors'], stats: [['可在线问诊', '按科室筛选'], ['我的订单', '全流程追踪'], ['电子处方', '状态可查询']], tasks: [['选择医生', '查看医生擅长领域和问诊费用'], ['提交问诊', '描述病情并完成模拟支付'], ['跟踪处方', '查看审核、核销状态与时间线']] },
  DOCTOR: { eyebrow: '医生工作台', title: '专注每一次在线接诊', copy: '集中处理待接诊订单、进行中问诊与电子处方。', primary: ['查看接诊队列', '/doctor/orders'], stats: [['待接诊', '订单队列'], ['进行中', '图文问诊'], ['处方草稿', '待提交审核']], tasks: [['接诊管理', '接受或说明理由拒绝患者订单'], ['在线问诊', '与患者进行图文沟通'], ['开具处方', '维护诊断、药品和用法用量']] },
  PHARMACIST: { eyebrow: '药师工作台', title: '严谨审核，安全用药', copy: '处理待审核处方、记录专业意见并完成处方核销。', primary: ['进入审方队列', '/pharmacist/review'], stats: [['待审核', '处方队列'], ['待核销', '有效期内'], ['药品目录', '基础数据']], tasks: [['审核处方', '核对诊断和药品明细'], ['记录意见', '通过或填写驳回理由'], ['处方核销', '有效期内完成发药登记']] },
  ADMIN: { eyebrow: '系统管理中心', title: '维护平台稳定运行', copy: '管理人员账号，查看业务统计与安全审计记录。', primary: ['账号管理', '/admin/users'], stats: [['账号管理', '医生与药师'], ['处方查询', '全量只读'], ['操作日志', '安全审计']], tasks: [['人员账号', '创建、启停及重置密码'], ['业务查询', '只读查看订单和脱敏处方'], ['运行分析', '查看订单量、驳回率与核销率']] },
})[auth.user.role])
</script>

<template>
  <div class="overview">
    <section class="hero-card"><div><p class="kicker green">{{ config.eyebrow }}</p><h1>{{ config.title }}</h1><p>{{ config.copy }}</p><RouterLink class="primary-button link-button" :to="config.primary[1]">{{ config.primary[0] }}</RouterLink></div><div class="hero-art"><div class="pulse"></div><span>+</span></div></section>
    <section class="stat-grid"><article v-for="item in config.stats" :key="item[0]"><span class="stat-icon">+</span><div><b>{{ item[0] }}</b><small>{{ item[1] }}</small></div></article></section>
    <section class="section-block"><div class="section-heading"><div><p class="kicker green">快捷入口</p><h2>常用服务</h2></div><span>数据将从后端实时获取</span></div><div class="task-grid"><article v-for="(item,index) in config.tasks" :key="item[0]"><span>0{{ index + 1 }}</span><h3>{{ item[0] }}</h3><p>{{ item[1] }}</p></article></div></section>
  </div>
</template>
