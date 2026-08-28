const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const orderPage = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/order/index.vue'),
  'utf8'
)
const formatter = orderPage.slice(
  orderPage.indexOf('formatPurchaseStage(value) {'),
  orderPage.indexOf('formatPaymentType(value, order) {')
)

// 覆盖开发库当前全部阶段、截图中的免费车牌证阶段，以及新增状态码的中文兜底规则。
for (const [stage, display] of Object.entries({
  delivered: '已交付',
  ready_for_delivery: '待确认交付',
  wait_actual_fees: '待登记最终费用',
  wait_contract: '待签署合同',
  wait_deposit_confirmation: '等待确认定金',
  wait_invoice: '待开购车发票',
  wait_material: '待提交贷款资料',
  wait_temp_plate: '待办临牌',
  wait_contract_signing: '待签署合同',
  free_car_license_pending: '免费车牌证办理中'
})) {
  assert.match(formatter, new RegExp(`${stage}: '${display}'`))
}

assert.match(formatter, /value\.indexOf\('free_car_'\) === 0 \? '免费车流程处理中' : '购车流程处理中'/)
assert.doesNotMatch(formatter, /return map\[value\] \|\| value \|\| '-'/)

console.log('purchase stage display contract passed')
