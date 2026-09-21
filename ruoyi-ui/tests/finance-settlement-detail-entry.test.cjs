const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const financeCenter = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/financeCenter/index.vue'),
  'utf8'
)
const financeApi = fs.readFileSync(
  path.resolve(__dirname, '../src/api/dist/financeCenter.js'),
  'utf8'
)
const controller = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/server/controller/backend/finance/DistFinanceCenterController.java'),
  'utf8'
)
const service = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/impl/DistFinanceCenterServiceImpl.java'),
  'utf8'
)

test('结算核税清单提供详细入口并展示完整结算信息', () => {
  assert.match(financeCenter, /<el-tab-pane label="结算核税"[\s\S]*?icon="el-icon-view" @click="openSettlementDetail\(scope\.row\)">详细<\/el-button>/)
  assert.match(financeCenter, /settlementDetail\.settlement\.ledgerCount/)
  assert.match(financeCenter, /settlementDetail\.settlement\.confirmedBy/)
  assert.match(financeCenter, /settlementDetail\.settlement\.paymentVoucherNo/)
  assert.match(financeCenter, /openSettlementDetail\(row\)[\s\S]*?getFinanceSettlementDetail\(id\)/)
  assert.match(financeApi, /getFinanceSettlementDetail = \(id\) => request\(\{ url: `\/dist-finance-center\/settlement\/\$\{id\}`, method: 'get' \}\)/)
  assert.match(controller, /@GetMapping\("\/settlement\/\{id\}"\)[\s\S]*?settlementDetail\(\@PathVariable Long id\)[\s\S]*?financeCenterService\.getSettlementDetail\(id\)/)
  assert.match(service, /getSettlementDetail\(Long id\)[\s\S]*?getSettlementId, id\)/)
})

console.log('finance settlement detail entry contract passed')
