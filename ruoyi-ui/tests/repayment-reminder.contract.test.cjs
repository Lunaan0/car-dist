const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const assert = require('node:assert/strict')

const page = fs.readFileSync(path.join(__dirname, '../src/views/dist/repaymentReminder/index.vue'), 'utf8')
const api = fs.readFileSync(path.join(__dirname, '../src/api/dist/repaymentReminder.js'), 'utf8')

test('还款提醒页面默认筛选公司收款和待还逾期', () => {
  assert.match(page, /repaymentRecipientType: 'company'/)
  assert.match(page, /status: 'active'/)
})

test('逾期开关和再次提醒携带版本与请求标识', () => {
  assert.match(page, /<el-switch/)
  assert.match(page, /icon="el-icon-bell"/)
  assert.match(page, /requestId: this\.requestId\(\), reason, version: row\.version/)
  assert.match(api, /\/overdue\/cancel/)
  assert.match(api, /\/notifications/)
})

test('银行、未来、已还和已关闭期次均有明确禁用原因', () => {
  assert.match(page, /银行还款由客户与银行核对/)
  assert.match(page, /应还日尚未过去/)
  assert.match(page, /该期次已登记到账/)
  assert.match(page, /该期次已关闭/)
})
