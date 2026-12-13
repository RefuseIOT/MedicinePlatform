import assert from 'node:assert/strict'
import test from 'node:test'
import { useConversation } from '../src/services/useConversation.js'

function message(id) {
  return { id: String(id), sentAt: '2026-01-01T00:00:00', content: String(id) }
}

test('late history from A cannot overwrite the selected conversation B', async () => {
  const pending = Promise.withResolvers()
  const chat = useConversation({ window: id => id === 'A' ? pending.promise : [message(2)] })
  const first = chat.open('A')
  await chat.open('B')
  pending.resolve([message(1)])
  await first
  assert.deepEqual(chat.messages.value.map(row => row.id), ['2'])
})

test('switching while uploading sends the image to the original order', async () => {
  const upload = Promise.withResolvers()
  const sent = []
  const chat = useConversation({
    window: () => [],
    uploadImage: () => upload.promise,
    sendImage: (id, path) => { sent.push([id, path]); return message(1) },
  })
  await chat.open('A')
  const sending = chat.send({ name: 'photo.png' })
  await chat.open('B')
  upload.resolve({ imagePath: 'photo.png' })
  await sending
  assert.deepEqual(sent, [['A', 'photo.png']])
  assert.equal(chat.messages.value.length, 0)
})

test('retry sends the failed text and preserves the newer draft', async () => {
  const pending = Promise.withResolvers()
  const sent = []
  const chat = useConversation({
    window: () => [],
    sendText: (_id, text) => {
      sent.push(text)
      return sent.length === 1 ? pending.promise : message(1)
    },
  })
  await chat.open('A')
  chat.text.value = '第一条'
  const sending = chat.send()
  chat.text.value = '下一条草稿'
  pending.reject(new Error('offline'))
  await sending
  await chat.retry()
  assert.deepEqual(sent, ['第一条', '第一条'])
  assert.equal(chat.text.value, '下一条草稿')
})

test('latest, earlier and multiple new windows form one chronological history', async () => {
  const rows = Array.from({ length: 201 }, (_, i) => message(i + 1))
  let available = rows.slice(0, 90)
  const chat = useConversation({
    window: (_id, { cursor, forward, size }) => {
      const index = available.findIndex(row => row.id === cursor)
      if (forward) return available.slice(index + 1, index + 1 + size)
      return (cursor ? available.slice(0, index) : available).slice(-size)
    },
  })
  await chat.open('A')
  assert.equal(chat.messages.value[0].id, '41')
  await chat.older()
  available = rows
  await chat.poll()
  await chat.poll()
  assert.deepEqual(chat.messages.value.map(row => row.id), rows.map(row => row.id))
})
