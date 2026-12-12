<script setup>
import { computed, ref } from 'vue'
import { onReachBottom } from '@dcloudio/uni-app'
import DoctorCard from '../../components/DoctorCard.vue'
import LoadState from '../../components/LoadState.vue'
import { useApi } from '../../services/api.js'
import { usePatientPage, useList, useDetail, openPage } from '../../services/page.js'

const api = useApi()
const keyword = ref('')
const search = ref('')
const department = ref(0)
const online = ref(false)
const sort = ref(0)
const sorts = ['综合排序', '评分优先', '价格从低到高', '价格从高到低']
const sortKeys = ['comprehensive', 'ratingDesc', 'priceAsc', 'priceDesc']
const { data: departments, error: deptError, refresh: loadDepartments } = useDetail(api.departments)
const options = computed(() => [{ name: '全部科室' }, ...(departments.value || [])])
const { items, loading, error, more, refresh, next } = useList(page => api.doctors({
  ...page,
  keyword: search.value,
  departmentId: options.value[department.value]?.id,
  online: online.value || undefined,
  sort: sortKeys[sort.value],
}))

function apply() {
  search.value = keyword.value.trim()
  items.value = []
  refresh()
}

usePatientPage(() => Promise.all([departments.value ? null : loadDepartments(), refresh()]))
onReachBottom(next)
</script>

<template>
  <view class="page">
    <view class="row search">
      <input v-model="keyword" class="grow" maxlength="60" confirm-type="search" placeholder="搜索医生姓名、科室或擅长" @confirm="apply" />
      <button v-if="keyword || search" class="link" @tap="keyword = ''; apply()">清空</button>
      <button class="link" @tap="apply">搜索</button>
    </view>
    <view class="between filters">
      <picker :range="options" range-key="name" :value="department" @change="department = Number($event.detail.value); apply()">
        <view class="pill">{{ options[department].name }} ﹀</view>
      </picker>
      <picker :range="sorts" :value="sort" @change="sort = Number($event.detail.value); apply()">
        <view class="pill">{{ sorts[sort] }} ﹀</view>
      </picker>
      <view class="pill" :class="{ active: online }" @tap="online = !online; apply()">仅在线</view>
    </view>
    <LoadState v-if="deptError" :error="deptError" @retry="loadDepartments" />
    <view v-for="doctor in items" :key="doctor.id" class="card" @tap="openPage('doctors/detail', doctor.id)">
      <DoctorCard :doctor="doctor" />
      <view class="between divider">
        <text class="subtitle">查看详情 ›</text>
        <button v-if="doctor.online" class="primary small" @tap.stop="openPage('doctors/create', doctor.id)">去问诊</button>
      </view>
    </view>
    <LoadState :loading="loading" :error="error" :empty="!items.length" empty-text="没有符合条件的医生" :more="more"
      @retry="items.length ? next() : refresh()" @more="next" />
  </view>
</template>

<style scoped>
.search { background: white; border-radius: 22rpx; padding: 14rpx 24rpx; margin-bottom: 24rpx; }
.search input { height: 64rpx; font-size: 28rpx; }
.filters { gap: 8rpx; }
.pill { padding-inline: 18rpx; }
</style>
