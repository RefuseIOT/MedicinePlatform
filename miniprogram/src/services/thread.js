import { ref } from 'vue'

const size = 30

// 后端 Long 按字符串返回，同一时刻的 ID 不能转成浮点数排序。
export function combineMessages(previous, incoming) {
  const rows = new Map(previous.map(row => [row.id, row]))
  for (const row of incoming) rows.set(row.id, row)
  return [...rows.values()].sort((a, b) => {
    if (a.sentAt !== b.sentAt) return a.sentAt < b.sentAt ? -1 : 1
    const left = String(a.id)
    const right = String(b.id)
    return left.length - right.length || left.localeCompare(right)
  })
}

export function useThread(api, id, draft) {
  const messages = ref([])
  const more = ref(false)
  const loadingOlder = ref(false)
  const historyError = ref('')
  let initialized = false
  let cursor

  async function sync() {
    // 只用服务器窗口推进游标，发送回执可能和另一方的消息交错。
    let rows
    do {
      rows = await api.messages(id.value, { size, cursor, forward: initialized })
      if (rows.length) {
        messages.value = combineMessages(messages.value, rows)
        cursor = rows[rows.length - 1].id
      }
      if (!initialized) {
        initialized = true
        more.value = rows.length === size
        break
      }
    } while (rows.length === size)
  }

  async function older() {
    if (loadingOlder.value || !more.value) return
    loadingOlder.value = true
    historyError.value = ''
    const first = messages.value[0].id
    try {
      const rows = await api.messages(id.value, { cursor: first, forward: false, size })
      more.value = rows.length === size
      messages.value = combineMessages(messages.value, rows)
      if (rows.length) return first
    } catch (e) {
      historyError.value = e.message
    } finally {
      loadingOlder.value = false
    }
  }

  async function deliver(pending) {
    const entry = draft.value
    const orderId = id.value
    if (entry.busy) return
    entry.busy = true
    entry.failed = null
    entry.error = ''
    try {
      if (pending.file && !pending.imagePath) {
        pending.imagePath = (await api.upload(orderId, pending.file)).imagePath
      }
      const row = pending.file
        ? await api.sendImage(orderId, pending.imagePath)
        : await api.sendText(orderId, pending.content)
      if (orderId === id.value) messages.value = combineMessages(messages.value, [row])
      if (!pending.file && entry.text === pending.original) entry.text = ''
      return true
    } catch (e) {
      entry.failed = pending
      entry.error = e.message
      return false
    } finally {
      entry.busy = false
    }
  }

  return { messages, more, loadingOlder, historyError, sync, older, deliver }
}
