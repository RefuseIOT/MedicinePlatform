import { computed, nextTick, reactive, ref, watch } from 'vue'

const size = 50

export function useConversation(messageApi) {
  const active = ref('')
  const drafts = reactive(new Map())
  const messages = ref([])
  const viewport = ref(null)
  watch(viewport, element => {
    if (element) element.scrollTop = element.scrollHeight
  }, { flush: 'post' })

  const loading = ref(false)
  const loadingMore = ref(false)
  const hasMore = ref(false)
  const error = ref('')
  const pageError = ref('')
  const pollError = ref('')
  let generation = 0
  let newest = null
  let polling = false
  const draft = computed(() => drafts.get(active.value))
  const text = computed({
    get: () => draft.value?.text || '',
    set(value) {
      if (draft.value) {
        draft.value.text = value
        draft.value.revision++
      }
    },
  })

  async function merge(rows, prepend = false) {
    const element = viewport.value
    const height = element?.scrollHeight || 0
    const nearBottom = !element || element.scrollTop + element.clientHeight >= height - 32

    const all = new Map(messages.value.map(row => [String(row.id), row]))
    for (const row of rows) all.set(String(row.id), row)
    messages.value = [...all.values()].sort((a, b) =>
      String(a.sentAt).localeCompare(String(b.sentAt)) ||
      String(a.id).localeCompare(String(b.id), undefined, { numeric: true }))
    await nextTick()
    if (!element || element !== viewport.value) return
    if (prepend) element.scrollTop += element.scrollHeight - height
    else if (nearBottom) element.scrollTop = element.scrollHeight
  }

  async function open(id) {
    const version = ++generation
    active.value = String(id || '')
    if (!drafts.has(active.value)) drafts.set(active.value, { text: '', revision: 0 })
    messages.value = []
    newest = null
    polling = false
    loadingMore.value = false
    hasMore.value = false
    error.value = ''
    pageError.value = ''
    pollError.value = ''
    loading.value = Boolean(id)
    if (!id) return
    try {
      const rows = await messageApi.window(id, { size })
      if (version !== generation) return
      merge(rows)
      hasMore.value = rows.length === size
      newest = rows.at(-1)?.id
    } catch (e) {
      if (version === generation) error.value = e.message
    } finally {
      if (version === generation) loading.value = false
    }
  }

  async function older() {
    if (!hasMore.value || loadingMore.value) return
    const version = generation
    pageError.value = ''
    loadingMore.value = true
    try {
      const rows = await messageApi.window(active.value, { cursor: messages.value[0].id, size })
      if (version !== generation) return
      merge(rows, true)
      hasMore.value = rows.length === size
    } catch (e) {
      if (version === generation) pageError.value = e.message
    } finally {
      if (version === generation) loadingMore.value = false
    }
  }

  async function poll() {
    if (!active.value || loading.value || polling || error.value) return
    const version = generation
    polling = true
    try {
      while (version === generation) {
        const rows = await messageApi.window(active.value, { cursor: newest, forward: true, size })
        if (version !== generation) break
        pollError.value = ''
        if (!rows.length) break
        merge(rows)
        newest = rows.at(-1).id
        if (rows.length < size) break
      }
    } catch (e) {
      if (version === generation) pollError.value = e.message
    } finally {
      if (version === generation) polling = false
    }
  }

  async function deliver(file, content, revision) {
    const id = active.value
    const entry = draft.value
    if (!id || !entry || entry.busy) return false
    if (!file && (!content || content.length > 1000)) {
      entry.error = '文字消息需要 1–1000 字'
      return false
    }
    entry.busy = file ? 'image' : 'text'
    entry.error = ''
    entry.failed = null
    try {
      const row = file
        ? await messageApi.sendImage(id, (await messageApi.uploadImage(id, file)).imagePath)
        : await messageApi.sendText(id, content)
      if (active.value === id) merge([row])
      if (!file && entry.revision === revision) entry.text = ''
    } catch (e) {
      entry.failed = { file, content, revision }
      entry.error = e.message
    } finally {
      entry.busy = ''
    }
    return false
  }

  function send(file = null) {
    return deliver(file, text.value.trim(), draft.value?.revision)
  }

  function retry() {
    const failed = draft.value?.failed
    if (failed) return deliver(failed.file, failed.content, failed.revision)
  }

  return { viewport, messages, open, older, poll, send, retry, draft, text, loading, loadingMore, hasMore, error, pageError, pollError }
}
