const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const financeCenter = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/financeCenter/index.vue'),
  'utf8'
)
const service = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/impl/DistFinanceCenterServiceImpl.java'),
  'utf8'
)

test('结算入账不要求付款凭证，提现登记付款仍保留凭证校验', () => {
  assert.match(financeCenter, /确认将结算单 \$\{row\.settlementNo\} 的税后金额 \$\{this\.money\(row\.netAmountCents\)\} 转入可提现账户/) 
  assert.match(financeCenter, /auditFinanceSettlement\(row\.id, \{ action \}\)/)
  assert.doesNotMatch(financeCenter, /确认将结算单[\s\S]*?请输入付款凭证号/)
  assert.match(service, /if \("pay"\.equals\(action\)\) \{\s*if \(trimToNull\(settlement\.getConfirmedBy\(\)\) == null\)/)
  assert.match(service, /if \("pay"\.equals\(action\)\) \{\s*requirePaymentVoucher\(dto\)/)
})

console.log('finance settlement payment flow contract passed')
