const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const financeCenter = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/financeCenter/index.vue'),
  'utf8'
)

test('结算单详情中的结算状态和台账状态统一使用中文映射', () => {
  assert.match(financeCenter, /<el-dialog title="结算单详情"[\s\S]*?settlementStatusLabel\(settlementDetail\.settlement\.settlementStatus\)/)
  assert.equal((financeCenter.match(/<el-table-column label="状态" prop="ledgerStatus" :formatter="formatStatus" width="100" \/>/g) || []).length, 2)
  assert.match(financeCenter, /settlementStatusLabel\(value\) \{ return \{ draft: '待复核', confirmed: '待入账', paid: '已入账', cancelled: '已取消' \}\[value\] \|\| '状态暂不可用' \}/)
})

console.log('finance settlement status display contract passed')
