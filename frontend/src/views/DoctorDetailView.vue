<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { catalogApi, reviewApi } from '@/services/api'

const route = useRoute()
const router = useRouter()
const doctorId = String(route.params.doctorId || '')
const doctor = ref(null)
const reviews = ref([])
const reviewTotal = ref(0)
const reviewPage = ref(1)
const reviewSize = 10
const loading = ref(true)
const error = ref('')
const reviewsLoading = ref(false)
const reviewsError = ref('')

const ratingAverage = computed(() => Number(doctor.value?.ratingAverage || 0))
const ratingCount = computed(() => Number(doctor.value?.ratingCount || 0))
const hasMoreReviews = computed(() => reviews.value.length < reviewTotal.value)

function withTimeout(promise, message, ms = 8000) {
  return new Promise((resolve, reject) => {
    const timer = window.setTimeout(() => reject(new Error(message)), ms)
    Promise.resolve(promise).then(
      (value) => { window.clearTimeout(timer); resolve(value) },
      (reason) => { window.clearTimeout(timer); reject(reason) },
    )
  })
}

async function load() {
  loading.value = true
  error.value = ''
  if (!doctorId) {
    error.value = '缺少医生 ID，请从医生目录重新进入'
    loading.value = false
    return
  }
  try {
    const [detailResult, reviewResult] = await Promise.allSettled([
      withTimeout(catalogApi.doctorDetail(doctorId), '加载医生详情超时，请确认后端已重启到最新版'),
      withTimeout(reviewApi.byDoctor(doctorId, { page: 1, size: reviewSize }), '加载评价超时'),
    ])
    if (detailResult.status === 'rejected') throw detailResult.reason
    doctor.value = detailResult.value
    if (reviewResult.status === 'fulfilled') {
      reviews.value = reviewResult.value.items || []
      reviewTotal.value = reviewResult.value.total || 0
      reviewPage.value = reviewResult.value.page || 1
    } else {
      reviews.value = []
      reviewTotal.value = 0
      reviewsError.value = reviewResult.reason?.message || '评价加载失败'
    }
  } catch (e) {
    error.value = e.status === 404
      ? '医生不存在或已停用；如果刚更新代码，请重启后端确认 /api/v1/doctors/{id} 已生效'
      : e.message
  } finally {
    loading.value = false
  }
}

async function loadMoreReviews() {
  if (reviewsLoading.value || !hasMoreReviews.value) return
  reviewsLoading.value = true
  reviewsError.value = ''
  try {
    const data = await reviewApi.byDoctor(doctorId, { page: reviewPage.value + 1, size: reviewSize })
    reviews.value = [...reviews.value, ...(data.items || [])]
    reviewTotal.value = data.total || reviewTotal.value
    reviewPage.value = data.page || reviewPage.value + 1
  } catch (e) {
    reviewsError.value = e.message
  } finally {
    reviewsLoading.value = false
  }
}

function consult() {
  if (!doctor.value?.online) return
  router.push({ name: 'patient-orders', query: { doctorId: doctorId } })
}

function shortDate(value) {
  return value ? String(value).replace('T', ' ').slice(0, 10) : '—'
}

onMounted(load)
</script>

<template>
  <div class="page doctor-detail-page">
    <div class="page-head">
      <a-space direction="vertical" :size="4" align="start">
        <a-button type="link" class="back-link" @click="router.push({ name: 'patient-doctors' })">
          ← 返回医生列表
        </a-button>
        <a-tag color="blue">医生详情</a-tag>
        <h1 class="page-title">选择合适的医生</h1>
        <p class="page-sub">查看医生擅长、简介、评分与真实问诊评价，再决定是否发起问诊。</p>
      </a-space>
    </div>

    <a-spin v-if="loading" tip="正在加载医生信息…">
      <div class="detail-loading" />
    </a-spin>

    <a-alert
      v-else-if="error"
      type="error"
      show-icon
      :message="error"
      description="可以返回医生列表重新选择，或稍后重试。"
    >
      <template #action>
        <a-button size="small" @click="load">重试</a-button>
      </template>
    </a-alert>

    <template v-else-if="doctor">
      <a-card :bordered="false" class="doctor-hero">
        <div class="hero-main">
          <a-avatar :size="76" class="hero-avatar">{{ doctor.name?.slice(0, 1) }}</a-avatar>
          <div class="hero-copy">
            <div class="hero-title">
              <h2>{{ doctor.name }}</h2>
              <a-tag color="blue">{{ doctor.title || '医师' }}</a-tag>
              <a-tag :color="doctor.online ? 'green' : 'default'">
                {{ doctor.online ? '在线' : '离线' }}
              </a-tag>
            </div>
            <p class="hero-dept">
              <a-tag v-if="doctor.hospitalLevel" color="blue">{{ doctor.hospitalLevel }}</a-tag>
              {{ doctor.hospital || '云诊方互联网医院' }} · {{ doctor.departmentName || '未分科' }} · {{ doctor.title || '医师' }}
            </p>
            <div class="hero-rating">
              <a-rate :value="ratingAverage" disabled allow-half />
              <strong>{{ ratingAverage.toFixed(1) }}</strong>
              <span>{{ ratingCount }} 条评价</span>
            </div>
          </div>
        </div>

        <a-row :gutter="[16, 16]" class="hero-stats">
          <a-col :xs="12" :sm="8">
            <a-statistic title="综合评分" :value="ratingAverage.toFixed(1)" suffix="/ 5" />
          </a-col>
          <a-col :xs="12" :sm="8">
            <a-statistic title="问诊评价" :value="ratingCount" suffix="条" />
          </a-col>
          <a-col :xs="24" :sm="8">
            <a-statistic title="图文问诊" :value="Number(doctor.consultationFee)" prefix="¥" />
          </a-col>
        </a-row>
      </a-card>

      <a-row :gutter="[16, 16]">
        <a-col :xs="24" :lg="15">
          <a-card title="专业擅长" :bordered="false">
            <p class="long-text">{{ doctor.specialty || '暂无擅长领域介绍' }}</p>
          </a-card>
          <a-card title="医生简介" :bordered="false" class="section-card">
            <p class="long-text">{{ doctor.introduction || '这位医生还没有填写医生简介。' }}</p>
          </a-card>

          <a-card :bordered="false" class="section-card">
            <template #title>
              <a-space>
                <span>问诊评价</span>
                <a-tag>{{ reviewTotal }} 条</a-tag>
              </a-space>
            </template>
            <a-spin :spinning="reviewsLoading && !reviews.length">
              <a-empty v-if="!reviews.length" description="这位医生还没有收到评价" />
              <a-list v-else :data-source="reviews" item-layout="vertical" class="review-list">
                <template #renderItem="{ item }">
                  <a-list-item>
                    <div class="review-head">
                      <a-avatar class="review-avatar">患</a-avatar>
                      <div class="review-meta">
                        <strong>{{ item.anonymous ? '匿名患者' : '患者' }}</strong>
                        <span>{{ shortDate(item.createdAt) }}</span>
                      </div>
                      <a-rate :value="Number(item.rating)" disabled />
                    </div>
                    <a-space v-if="item.tags?.length" wrap class="review-tags">
                      <a-tag v-for="tag in item.tags" :key="tag">{{ tag }}</a-tag>
                    </a-space>
                    <p v-if="item.comment" class="review-comment">{{ item.comment }}</p>
                    <p v-else class="review-comment muted">未填写文字评价</p>
                  </a-list-item>
                </template>
              </a-list>
              <a-alert
                v-if="reviewsError"
                type="error"
                show-icon
                :message="reviewsError"
                class="review-error"
              />
              <a-button
                v-if="hasMoreReviews"
                block
                :loading="reviewsLoading"
                class="load-more"
                @click="loadMoreReviews"
              >
                {{ reviewsLoading ? '正在加载…' : '加载更多评价' }}
              </a-button>
            </a-spin>
          </a-card>
        </a-col>

        <a-col :xs="24" :lg="9">
          <a-card :bordered="false" class="consult-card">
            <template #title>在线问诊</template>
            <div class="consult-price">
              <span>图文咨询</span>
              <strong>¥{{ doctor.consultationFee }}</strong>
            </div>
            <p class="muted consult-note">
              24 小时内图文沟通，医生接诊后进入问诊；未接诊可取消，已支付取消进入待退款。
            </p>
            <a-button
              type="primary"
              block
              size="large"
              :disabled="!doctor.online"
              @click="consult"
            >
              {{ doctor.online ? '去咨询' : '医生当前离线' }}
            </a-button>
          </a-card>

          <a-card :bordered="false" class="section-card">
            <template #title>问诊提示</template>
            <ul class="consult-tips">
              <li>请如实描述症状、持续时间和既往病史。</li>
              <li>问诊为图文沟通，不能替代线下急诊。</li>
              <li>处方需经药师审核，审核通过后 3 天内有效。</li>
              <li>评价会在问诊完成后开放，一单一评。</li>
            </ul>
          </a-card>
        </a-col>
      </a-row>
    </template>
  </div>
</template>

<style scoped>
.back-link {
  padding: 0;
}

.detail-loading {
  height: 220px;
}

.doctor-hero {
  margin-bottom: 16px;
}

.hero-main {
  display: flex;
  align-items: center;
  gap: 18px;
}

.hero-avatar {
  flex: none;
  background: var(--mint);
  color: var(--green);
  font-size: 26px;
  font-weight: 800;
}

.hero-copy {
  min-width: 0;
}

.hero-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.hero-title h2 {
  margin: 0;
}

.hero-dept {
  margin: 6px 0;
  color: var(--muted);
}

.hero-rating {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--muted);
  font-size: 13px;
}

.hero-rating strong {
  color: #b26a00;
  font-size: 18px;
}

.hero-stats {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}

.section-card {
  margin-top: 16px;
}

.long-text {
  margin: 0;
  color: var(--muted);
  line-height: 1.9;
  white-space: pre-wrap;
}

.review-list :deep(.ant-list-item) {
  padding: 14px 0;
}

.review-head {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.review-avatar {
  background: var(--mint);
  color: var(--green);
}

.review-meta {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.review-meta span {
  color: var(--muted);
  font-size: 12px;
}

.review-tags {
  margin-top: 8px;
}

.review-comment {
  margin: 8px 0 0;
  color: var(--ink);
  line-height: 1.7;
}

.review-error {
  margin-top: 12px;
}

.load-more {
  margin-top: 12px;
}

.consult-card {
  position: sticky;
  top: 96px;
}

.consult-price {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;
}

.consult-price span {
  color: var(--muted);
}

.consult-price strong {
  color: #c36b35;
  font-size: 28px;
}

.consult-note {
  line-height: 1.7;
}

.consult-tips {
  margin: 0;
  padding-left: 18px;
  color: var(--muted);
  line-height: 1.9;
}

@media (max-width: 767px) {
  .hero-main {
    align-items: flex-start;
  }
}
</style>
