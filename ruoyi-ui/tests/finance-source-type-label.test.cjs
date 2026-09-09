const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const service = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/impl/DistFinanceCenterServiceImpl.java'),
  'utf8'
)
const financeCenter = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/financeCenter/index.vue'),
  'utf8'
)

test('推荐收益来源按真实收益类型区分下单、交付和门店奖励', () => {
  assert.match(service, /case "car_order_bonus" -> "推荐下单奖励"/)
  assert.match(service, /case "car_delivery_bonus" -> "推荐交付奖励"/)
  assert.match(service, /case "store_sign_bonus", "store_referral_10000", "store_referral_30000" -> "荐店奖励"/)
  assert.match(service, /sourceTypeLabel\(ledger\.getSourceType\(\), income\.getIncomeType\(\)\)/)
})

test('前端兼容使用推荐奖励类型字段，避免购车推荐回退成荐店奖励', () => {
  assert.match(financeCenter, /car_order_bonus: '推荐下单奖励'/)
  assert.match(financeCenter, /car_delivery_bonus: '推荐交付奖励'/)
  assert.match(financeCenter, /\(row\.sourceType === 'referral_income' && referralLabels\[row\.referralRewardType\]\) \|\| row\.sourceTypeLabel/)
})

console.log('finance source type label contract passed')
