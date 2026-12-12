import test from 'node:test'
import assert from 'node:assert/strict'
import { createPinia, setActivePinia } from 'pinia'
import { createClient, queryString, unwrap } from '../src/services/client.js'
import { useSession } from '../src/stores/session.js'
import { orderActions } from '../src/services/display.js'

test('only patient credentials persist and sign-out removes drafts', () => {
  const storage = new Map()
  globalThis.uni = {
    getStorageSync: key => storage.get(key),
    setStorageSync: (key, value) => storage.set(key, value),
    removeStorageSync: key => storage.delete(key),
  }
  setActivePinia(createPinia())
  const session = useSession()
  assert.throws(() => session.accept({ user: { role: 'DOCTOR' }, token: 'staff' }), /患者账号/)
  assert.equal(storage.size, 0)
  session.accept({ user: { role: 'PATIENT' }, token: 'patient' })
  session.drafts['1'] = { text: '草稿' }
  assert.deepEqual([...storage.values()], ['patient'])
  session.clear()
  assert.equal(storage.size, 0)
  assert.deepEqual(session.drafts, {})
})

test('preserve false and large IDs, encode reserved characters and omit empty filters', () => {
  assert.equal(queryString({ id: '9007199254740993', keyword: 'a & b', status: '', online: false }),
    '?id=9007199254740993&keyword=a%20%26%20b&online=false')
})

test('uploads and protected image downloads carry the session header', async () => {
  const calls = []
  const request = createClient('/api', {
    uploadFile: async options => {
      calls.push(options)
      return { statusCode: 200, data: '{"code":0,"data":{"imagePath":"a.png"}}' }
    },
    downloadFile: async options => {
      calls.push(options)
      return { statusCode: 200, tempFilePath: 'local.png' }
    },
  }, { token: 'patient' })
  assert.deepEqual(await request('/images', { filePath: 'photo' }), { imagePath: 'a.png' })
  assert.equal(await request('/images/a.png', { download: true }), 'local.png')
  assert.equal(calls[0].name, 'file')
  for (const call of calls) assert.equal(call.header.Authorization, 'Bearer patient')
  assert.throws(() => unwrap({ statusCode: 403, tempFilePath: 'error.html' }), { status: 403 })
})

test('a late 401 cannot sign out a new patient, and login failures do not redirect', async () => {
  const session = { token: 'initial', toLogin() { this.token = '' } }
  const request = createClient('', {
    request: async () => ({ statusCode: 401, data: { code: 40101, message: 'unauthorized' } }),
  }, session)
  const pending = request('/orders')
  session.token = 'another'
  await assert.rejects(pending, /登录状态已变更/)
  await assert.rejects(request('/auth/login', { anonymous: true }), { status: 401 })
  assert.equal(session.token, 'another')
  await assert.rejects(request('/orders'), { status: 401 })
  assert.equal(session.token, '')
})

test('network failure does not replay a payment or clear login', async () => {
  let attempts = 0
  const session = { token: 'valid' }
  const request = createClient('', {
    request: async () => {
      attempts++
      throw new Error('timeout')
    },
  }, session)
  await assert.rejects(request('/pay', { method: 'POST' }), /网络连接失败/)
  assert.equal(session.token, 'valid')
  assert.equal(attempts, 1)
})

test('orders expose only actions appropriate to their state', () => {
  const actions = (status, noPrescription) => orderActions({ status, noPrescription })
  assert.equal(actions('PENDING_PAYMENT').pay, true)
  assert.equal(actions('PENDING_ACCEPT').cancel, true)
  assert.equal(actions('PENDING_ACCEPT').pay, false)
  assert.equal(actions('IN_CONSULTATION').cancel, false)
  assert.equal(actions('IN_CONSULTATION').prescribe, true)
  assert.equal(actions('COMPLETED', true).prescribe, false)
  assert.equal(actions('COMPLETED', true).review, true)
  assert.equal(actions('COMPLETED', true).chat, true)
  assert.ok(Object.values(actions('CANCELLED')).every(value => !value))
})
