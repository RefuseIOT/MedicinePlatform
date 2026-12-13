import test from 'node:test'
import assert from 'node:assert/strict'
import { prescriptionForOrder, snapshotItem } from '../src/services/prescriptionDetail.js'

test('历史处方只使用保存的规格、名称和金额', () => {
  const item = snapshotItem({
    drugNameSnapshot: '原名', specificationSnapshot: '旧规格', unitPriceSnapshot: '1.20',
    subtotal: '3.60', specification: '新规格', unitPrice: '4.00',
  })
  assert.deepEqual(item, { drugName: '原名', specification: '旧规格', unitPrice: '1.20', subtotal: '3.60' })
})

test('只有本人的进行中订单且确认无处方时才进入新建', async () => {
  const denied = Object.assign(new Error('禁止访问'), { status: 403 })
  const reject = async () => { throw denied }
  const orders = { detail: async () => ({ status: 'IN_CONSULTATION' }) }
  const rx = { byOrder: reject, listMine: async () => ({ total: '0' }) }
  assert.equal(await prescriptionForOrder('1', orders, rx), null)
  await assert.rejects(prescriptionForOrder('1', { detail: reject }, rx), denied)
  await assert.rejects(prescriptionForOrder('1', { detail: async () => ({ status: 'COMPLETED' }) }, rx), /问诊中/)
  rx.listMine = async () => ({ total: '1' })
  await assert.rejects(prescriptionForOrder('1', orders, rx), denied)
  rx.byOrder = async () => ({ id: '9' })
  assert.deepEqual(await prescriptionForOrder('1', orders, rx), { id: '9' })
})
