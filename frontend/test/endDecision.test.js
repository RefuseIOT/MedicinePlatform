import test from 'node:test'
import assert from 'node:assert/strict'
import { endDecision, sameDecision } from '../src/services/endDecision.js'

const order = { id: '1', version: 0, status: 'IN_CONSULTATION' }
const empty = { usablePrescription: null, blockingPrescriptions: [] }
const usable = { ...empty, usablePrescription: { id: '5', status: 'PENDING_DISPENSING' } }

test('整单无阻塞时按服务端给出的可用处方确定结束方式', () => {
  assert.equal(endDecision(order, empty).noPrescription, true)
  assert.equal(endDecision(order, usable).noPrescription, false)
  assert.equal(endDecision(order, { ...empty, usablePrescription: { id: '5', status: 'DISPENSED' } }).noPrescription, false)
  for (const status of ['DRAFT', 'PENDING_REVIEW', 'REJECTED']) {
    assert.equal(endDecision(order, { ...usable, blockingPrescriptions: [{ status }] }), null)
  }
  assert.equal(endDecision(order, null), null)
  assert.equal(endDecision({ ...order, status: 'COMPLETED' }, usable), null)
})

test('切换订单、版本变化、过期或更换处方后旧确认失效', () => {
  const target = endDecision(order, usable)
  assert.ok(sameDecision(target, endDecision(order, usable)))
  for (const current of [
    null, endDecision(order, empty), endDecision({ ...order, id: '2' }, usable),
    endDecision({ ...order, version: 1 }, usable),
    endDecision(order, { ...empty, usablePrescription: { id: '6', status: 'PENDING_DISPENSING' } }),
    endDecision(order, { ...empty, usablePrescription: { id: '5', status: 'DISPENSED' } }),
  ]) assert.equal(sameDecision(target, current), false)
})
