const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const page = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/user/index.vue'),
  'utf8'
)

test('组织刷新展示主体、代理、门店调整数量及未处理门店提示', () => {
  assert.match(page, /调整主体 \$\{result\.companyChanges \|\| 0\} 个，代理 \$\{result\.agentChanges \|\| 0\} 个，门店 \$\{result\.storeChanges \|\| 0\} 个/)
  assert.match(page, /unresolvedStoreCount/)
  assert.match(page, /区域或绑定资料不完整未调整/)
})

test('缺级代理节点只读展示且不触发成员筛选', () => {
  assert.match(page, /data.placeholder/)
  assert.match(page, /待配置/)
  assert.match(page, /data\.childrenCount \|\| 0 \}\}人/)
  assert.match(page, /data\.placeholder && data\.status|!data\.placeholder && data\.status/)
  assert.match(page, /if \(data && data\.placeholder\)/)
})

console.log('dist user organization refresh contract passed')
