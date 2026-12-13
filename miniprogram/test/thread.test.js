import test from 'node:test'
import assert from 'node:assert/strict'
import { ref } from 'vue'
import { combineMessages, useThread } from '../src/services/thread.js'

function row(id) {
  return { id: String(id), sentAt: '2026-01-01T10:00:00' }
}

test('chronological order uses exact long IDs when server times coincide', () => {
  const rows = combineMessages([row('9007199254740993'), row(10)], [row('9007199254740992'), row(9), row(10)])
  assert.deepEqual(rows.map(item => item.id), ['9', '10', '9007199254740992', '9007199254740993'])
})

test('history and new windows do not miss a reply preceding a local send receipt', async () => {
  const batch = first => Array.from({ length: 30 }, (_, i) => row(i + first))
  const calls = []
  const api = {
    async messages(id, { cursor, forward }) {
      calls.push([cursor, forward])
      if (!cursor) return batch(2)
      if (!forward) return [row(1)]
      if (cursor === '31') return batch(32)
      return [row(62)]
    },
    async sendText() { return row(33) },
  }
  const chat = useThread(api, ref('8'), ref({ text: 'test' }))
  await chat.sync()
  await chat.deliver({ original: 'test', content: 'test' })
  await chat.sync()
  assert.equal(await chat.older(), '2')
  assert.deepEqual(calls, [[undefined, false], ['31', true], ['61', true], ['2', false]])
  assert.deepEqual(chat.messages.value.map(item => item.id), Array.from({ length: 62 }, (_, i) => String(i + 1)))
  assert.equal(chat.more.value, false)
})

test('failed photo send reuses the uploaded file when retried', async () => {
  let uploads = 0
  let attempts = 0
  const draft = ref({ text: '保留文字' })
  const chat = useThread({
    async upload() { uploads++; return { imagePath: 'server.png' } },
    async sendImage(id, file) {
      assert.equal(file, 'server.png')
      if (++attempts === 1) throw new Error('网络异常')
      return row(1)
    },
  }, ref('7'), draft)
  await chat.deliver({ file: 'temp.png' })
  assert.equal(draft.value.error, '网络异常')
  await chat.deliver(draft.value.failed)
  assert.equal(draft.value.text, '保留文字')
  assert.equal(uploads, 1)
  assert.equal(chat.messages.value.length, 1)
})

test('an earlier send cannot erase a later draft', async () => {
  const draft = ref({ text: '第一条' })
  const chat = useThread({ sendText: async () => row(1) }, ref('7'), draft)
  const first = chat.deliver({ original: '第一条', content: '第一条' })
  draft.value.text = '第二条'
  await first
  assert.equal(draft.value.text, '第二条')
})
