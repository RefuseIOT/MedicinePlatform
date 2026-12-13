import test from 'node:test'
import assert from 'node:assert/strict'
import { cancellationTarget, cancellationNotice } from '../src/services/orderCancellation.js'

test('取消必须携带待支付或待接诊订单，不接受点击事件或缺失版本', () => {
  for (const status of ['IN_CONSULTATION', 'COMPLETED', 'CANCELLED']) {
    assert.equal(cancellationTarget({ status, id: '7', version: 0 }), null)
  }
  assert.equal(cancellationTarget({ type: 'click' }), null)
  assert.equal(cancellationTarget({ status: 'PENDING_PAYMENT', id: '7' }), null)
})

test('确认时绑定订单和版本，提示依据实际退款状态', () => {
  const order = { id: '7', version: 0, status: 'PENDING_PAYMENT' }
  const target = cancellationTarget(order)
  Object.assign(order, { id: '9', version: 1, status: 'PENDING_ACCEPT' })
  assert.equal(target.id, '7')
  assert.equal(target.version, 0)
  assert.equal(target.paid, false)
  assert.equal(cancellationTarget(order).paid, true)
  assert.equal(cancellationNotice({ refundStatus: 'NONE' }), '订单已取消')
  assert.match(cancellationNotice({ refundStatus: 'PENDING' }), /待退款/)
})
