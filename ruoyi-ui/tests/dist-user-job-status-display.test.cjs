const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const page = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/user/index.vue'),
  'utf8'
)

test('组织成员链路状态全部使用中文展示', () => {
  assert.match(page, /\{ label: '待签合同', value: 'pending_contract' \}/)
  assert.match(page, /\{ label: '待设置密码', value: 'pending_password' \}/)
  assert.match(page, /return item \? item\.label : \(value \? '未知状态' : '-'\)/)
  assert.doesNotMatch(
    page,
    /formatJobStatus\(value\)[\s\S]{0,200}return item \? item\.label : value \|\| '-'/
  )
})
