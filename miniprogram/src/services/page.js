import { ref } from 'vue'
import { onLoad, onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { useSession } from '../stores/session.js'

export function openPage(path, id) {
  uni.navigateTo({ url: '/pages/' + path + '?id=' + encodeURIComponent(id) })
}

export function switchTab(name) {
  uni.switchTab({ url: '/pages/' + name + '/index' })
}

export function toast(title) {
  uni.showToast({ title, icon: 'none' })
}

export function usePatientPage(refresh) {
  const session = useSession()
  const id = ref('')
  onLoad(options => {
    id.value = options?.id || ''
  })
  onShow(() => {
    if (!session.user) {
      uni.reLaunch({ url: '/pages/login/index' })
      return
    }
    refresh?.()
  })
  onPullDownRefresh(async () => {
    try {
      if (session.user) await refresh?.()
    } finally {
      uni.stopPullDownRefresh()
    }
  })
  return id
}

// 筛选、下拉刷新和翻页可能交错，过期请求不能覆盖新结果。
export function useList(fetchPage) {
  const size = 12
  const items = ref([])
  const error = ref('')
  const loading = ref(false)
  const more = ref(false)
  let page = 0
  let generation = 0
  async function load(reset = false) {
    if (!reset && (!more.value || loading.value)) return
    const current = ++generation
    const next = reset ? 1 : page + 1
    loading.value = true
    error.value = ''
    try {
      const data = await fetchPage({ page: next, size })
      if (generation !== current) return
      const rows = reset ? [] : items.value
      const byId = new Map(rows.map(item => [item.id, item]))
      for (const item of data.items) byId.set(item.id, item)
      items.value = [...byId.values()]
      page = next
      more.value = next * size < Number(data.total)
    } catch (e) {
      if (generation !== current) return
      if (reset) items.value = []
      error.value = e.message
    } finally {
      if (generation === current) loading.value = false
    }
  }
  return { items, loading, error, more, refresh: () => load(true), next: () => load(false) }
}

export function useDetail(fetchDetail) {
  const data = ref(null)
  const error = ref('')
  const loading = ref(false)
  let version = 0
  async function refresh() {
    const current = ++version
    error.value = ''
    loading.value = true
    try {
      const result = await fetchDetail()
      if (current === version) data.value = result
    } catch (e) {
      if (current === version) error.value = e.message
    } finally {
      if (current === version) loading.value = false
    }
  }
  return { data, error, loading, refresh }
}
