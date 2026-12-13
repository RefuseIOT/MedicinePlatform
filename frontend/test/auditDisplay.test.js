import test from 'node:test'
import assert from 'node:assert/strict'
import { actionLabel, operatorLabel, auditCsv } from '../src/services/auditDisplay.js'

test('系统、同名及未查到账号时仍可追溯操作人', () => {
  assert.equal(operatorLabel({ actorRole: 'SYSTEM', operatorId: null }), '系统')
  assert.equal(operatorLabel({ operatorId: '101' }), '用户 #101')
  assert.equal(operatorLabel({ operatorId: '102', operatorName: '王明' }), '王明 #102')
  assert.equal(actionLabel('PRESCRIPTION_WITHDRAW'), '撤回处方')
  assert.equal(actionLabel('NEXT_ACTION'), 'NEXT_ACTION')
})

test('CSV 保留原始字段、角色快照与中文说明，转义公式、引号及换行', () => {
  const text = auditCsv([{
    id: '1', action: 'LOGIN', actorRole: 'DOCTOR', result: 'SUCCESS',
    targetType: 'USER', targetId: '12', operatorId: '123',
    operatorName: ' =A1,"test"\r\n', detail: { value: 'x' },
  }])
  assert.ok(text.includes('1,,LOGIN,USER,12,123,DOCTOR,SUCCESS,'))
  assert.ok(text.includes('登录,用户,"\' =A1,""test""\r\n",医生,成功'))
})
