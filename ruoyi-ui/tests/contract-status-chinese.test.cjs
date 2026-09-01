const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const read = relative => fs.readFileSync(path.resolve(__dirname, relative), 'utf8')
const storePage = read('../src/views/dist/store/index.vue')
const contractPage = read('../src/views/dist/contract/index.vue')
const activationPage = read('../src/views/dist/agentActivation/index.vue')
const displayText = read('../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/ContractDisplayText.java')

test('门店管理覆盖 pending_sign 并优先使用后端中文文案', () => {
  assert.match(storePage, /contractStatusText \|\| scope\.row\.contractStatus/)
  assert.match(storePage, /pending_sign/)
  assert.match(storePage, /未知合同状态/)
})

test('后台合同相关页面不直接展示合同状态编码', () => {
  assert.match(contractPage, /statusLabel\(detail\.contractStatus, detail\.contractStatusText\)/)
  assert.match(activationPage, /contractStatusLabel\(s\.row\.contractStatus, s\.row\.contractStatusText\)/)
  assert.match(activationPage, /pending_sign: '待签署'/)
})

test('后端共享合同文案覆盖门店和签署状态别名', () => {
  assert.match(displayText, /Map\.entry\("unsigned", "未签约"\)/)
  assert.match(displayText, /Map\.entry\("pending_sign", "待签署"\)/)
  assert.match(displayText, /Map\.entry\("cancelled", "已取消"\)/)
  assert.match(displayText, /未知合同状态/)
})

console.log('contract status chinese display contract passed')
