const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const page = fs.readFileSync(path.resolve(__dirname, '../src/views/dist/carOrderLicense/index.vue'), 'utf8')
const statusMethod = page.slice(page.indexOf('statusText(status) {'), page.indexOf('materialText(status) {'))

// 所有牌证状态都必须有中文文案，未知编码也不能直接回显到界面。
for (const status of [
  'NOT_CREATED', 'PENDING_MATERIAL', 'MATERIAL_REVIEW', 'MATERIAL_REJECTED',
  'TEMP_PLATE_PENDING', 'TEMP_PLATE_REVIEW', 'TEMP_PLATE_COMPLETED', 'READY_FOR_DELIVERY',
  'PROCESSING', 'SELECTED', 'ARCHIVED', 'FORMAL_DOC_PENDING', 'FORMAL_DOC_REVIEW',
  'FORMAL_DOC_REJECTED', 'FORMAL_DOC_COMPLETED', 'MORTGAGE_PENDING', 'MORTGAGE_PROCESSING',
  'MORTGAGE_COMPLETED', 'COMPLETED'
]) {
  assert.match(statusMethod, new RegExp(`${status}: '[^']+'`))
}
assert.match(statusMethod, /\|\| '状态同步中'/)
assert.doesNotMatch(statusMethod, /\|\| status\s*\}/)

const ownerPage = fs.readFileSync(path.resolve(__dirname, '../../car-dist-app-test/pages/owner/license-application.vue'), 'utf8')
for (const status of ['PROCESSING', 'SELECTED', 'ARCHIVED']) {
  assert.match(ownerPage, new RegExp(`${status}: '[^']+'`))
}

const deliverySummary = fs.readFileSync(path.resolve(__dirname, '../src/views/dist/carOrderLicense/DeliveryRevisionSummary.vue'), 'utf8')
assert.match(deliverySummary, /\|\| '状态同步中'/)
assert.doesNotMatch(deliverySummary, /\|\| status\s*\|\|/)

console.log('car order license status display contract passed')
