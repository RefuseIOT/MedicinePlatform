<script setup>
import { computed, ref } from 'vue'
import { useApi } from '../../services/api.js'
import { useDetail, usePatientPage, toast } from '../../services/page.js'
import LoadState from '../../components/LoadState.vue'
import Stars from '../../components/Stars.vue'

const api = useApi()
const dimensions = {
  patience: '耐心亲和', clarity: '解答清晰', professionalism: '方案专业',
  medicationGuidance: '用药指导', purchaseConvenience: '购药便捷',
  helpfulness: '建议有帮助', efficacy: '药品疗效',
}
const tags = ['耐心细致', '讲解清楚', '用药指导详细', '回复及时', '专业可靠', '建议有帮助']
const draft = ref({ rating: 0, dimensions: {}, tags: [], comment: '', anonymous: false })
const busy = ref(false)
const failure = ref('')
const { data: existing, loading, error, refresh } = useDetail(async () => {
  try {
    return await api.review(id.value)
  } catch (e) {
    if (e.status === 404) return null
    throw e
  }
})
const id = usePatientPage(() => {
  if (!busy.value) return refresh()
})
const form = computed(() => {
  const review = existing.value
  if (!review) return draft.value
  return { ...review, dimensions: review.dimensions || {}, tags: review.tags || [] }
})

function setDimension(key, score) {
  const scores = draft.value.dimensions
  if (scores[key] === score) delete scores[key]
  else scores[key] = score
}

function toggle(tag) {
  if (busy.value) return
  const selected = draft.value.tags
  const index = selected.indexOf(tag)
  if (index >= 0) selected.splice(index, 1)
  else if (selected.length < 5) selected.push(tag)
  else toast('最多选择 5 个标签')
}

async function submit() {
  if (busy.value || !form.value.rating || existing.value) return
  busy.value = true
  failure.value = ''
  try {
    existing.value = await api.submitReview(id.value, { ...draft.value, comment: draft.value.comment.trim() })
    toast('评价已提交')
  } catch (e) {
    failure.value = e.message
    if (!e.status || e.status === 409) await refresh()
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <view class="page">
    <LoadState :loading="loading" :error="error" @retry="refresh" />
    <template v-if="!loading && !error">
      <view class="card">
        <view class="between">
          <text class="title">{{ existing ? '我的评分' : '总体评分' }}</text>
          <Stars :score="form.rating" :readonly="!!existing || busy" @rate="draft.rating = $event" />
        </view>
        <view v-if="!existing || Object.keys(form.dimensions).length" class="divider caption">
          {{ existing ? '分项评分' : '分项评分（选填）' }}
        </view>
        <view v-for="(label, key) in dimensions" :key="key">
          <view v-if="!existing || form.dimensions[key]" class="between">
            <text>{{ label }}</text>
            <Stars :score="form.dimensions[key] || 0" :readonly="!!existing || busy" @rate="setDimension(key, $event)" />
          </view>
        </view>
      </view>
      <view v-if="existing" class="card">
        <view class="filters"><text v-for="tag in form.tags" :key="tag" class="chip">{{ tag }}</text></view>
        <view class="wrap">{{ form.comment || '未填写文字评价' }}</view>
        <view class="space caption">{{ form.anonymous ? '匿名评价' : '实名评价' }}</view>
      </view>
      <template v-else>
        <view class="card">
          <view class="filters">
            <view v-for="tag in tags" :key="tag" class="pill" :class="{ active: form.tags.includes(tag) }" @tap="toggle(tag)">{{ tag }}</view>
          </view>
          <view class="field">
            <textarea v-model="draft.comment" :disabled="busy" maxlength="500" placeholder="补充评价（选填，最多 500 字）" />
          </view>
          <view class="between">匿名评价<switch :checked="draft.anonymous" :disabled="busy" color="#303aa6" @change="draft.anonymous = $event.detail.value" /></view>
        </view>
        <view v-if="failure" class="error">{{ failure }}</view>
        <button class="primary" :disabled="busy || !form.rating" :loading="busy" @tap="submit">提交评价</button>
      </template>
    </template>
  </view>
</template>
