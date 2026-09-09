const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const financeCenter = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/financeCenter/index.vue'),
  'utf8'
)

test('结算核税主列表使用服务端分页', () => {
  assert.match(
    financeCenter,
    /<el-tab-pane label="结算核税"[\s\S]*?<pagination v-show="settlementTotal > 0" :total="settlementTotal" :page\.sync="settlementQuery\.pageNum" :limit\.sync="settlementQuery\.pageSize" @pagination="loadSettlements" \/>/
  )
  assert.match(financeCenter, /settlementTotal: 0/)
  assert.match(financeCenter, /settlementQuery: \{ pageNum: 1, pageSize: 20, ledgerType: undefined \}/)
  assert.match(
    financeCenter,
    /loadSettlements\(\) \{[\s\S]*?listFinanceSettlements\(this\.settlementQuery\)[\s\S]*?this\.settlementTotal = Number\(page\.total \|\| 0\)/
  )
  assert.match(financeCenter, /handleSettlementQuery\(\) \{ this\.settlementQuery\.pageNum = 1; this\.loadSettlements\(\) \}/)
  assert.match(financeCenter, /resetSettlementQuery\(\) \{ this\.settlementQuery = \{ pageNum: 1, pageSize: 20, ledgerType: undefined \}; this\.loadSettlements\(\) \}/)
  assert.doesNotMatch(financeCenter, /listFinanceSettlements\(\{ pageNum: 1, pageSize: 100, ledgerType:/)
})

console.log('finance settlement pagination contract passed')
