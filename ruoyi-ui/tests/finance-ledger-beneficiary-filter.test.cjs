const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const financeCenter = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/financeCenter/index.vue'),
  'utf8'
)
const queryDto = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/entity/dto/FinanceLedgerQueryDTO.java'),
  'utf8'
)
const service = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/impl/DistFinanceCenterServiceImpl.java'),
  'utf8'
)
const controller = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/server/controller/backend/finance/DistFinanceCenterController.java'),
  'utf8'
)
const financeApi = fs.readFileSync(
  path.resolve(__dirname, '../src/api/dist/financeCenter.js'),
  'utf8'
)

test('财务台账支持按归属人姓名查询并从第一页开始', () => {
  assert.match(financeCenter, /label="归属人"[\s\S]*query\.beneficiaryName/)
  assert.match(financeCenter, /searchLedgers\(\) \{ this\.query\.pageNum = 1; this\.loadLedgers\(\) \}/)
  assert.match(queryDto, /private String beneficiaryName;/)
  assert.match(service, /getBeneficiaryName\(\)/)
  assert.match(service, /DistFinanceLedger::getBeneficiaryName/)
  assert.match(controller, /@PostMapping\("\/ledger\/list"\)[\s\S]*FinanceLedgerQueryDTO query/)
  assert.match(financeApi, /url: '\/dist-finance-center\/ledger\/list', method: 'post', data/)
})

console.log('finance ledger beneficiary filter contract passed')
