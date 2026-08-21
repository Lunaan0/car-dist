const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../src/views/dist')
const orderPage = fs.readFileSync(path.join(root, 'order/index.vue'), 'utf8')
const licensePage = fs.readFileSync(path.join(root, 'carOrderLicense/index.vue'), 'utf8')
const licenseFlow = fs.readFileSync(path.join(root, 'carOrderLicense/licenseFlow.js'), 'utf8')

assert.match(orderPage, /detail\.missingFinalFeeItems\.join\('、'\)/)
assert.match(orderPage, /当前责任方：\{\{ flowResponsiblePartyText \}\}/)
assert.match(orderPage, /LICENSE_ACTUAL_FEES:[\s\S]*去牌证工单登记订单实额/)
assert.match(orderPage, /query: \{ orderNo: this\.detail\.orderNo, action: 'fees' \}/)
assert.match(orderPage, /BACKEND_FINAL_FEES[\s\S]*this\.handleFeeConfirmation\(this\.detail\)/)

assert.match(licenseFlow, /flowNextAction === 'FINANCE_PROCESSING'/)
assert.match(licenseFlow, /flowNextAction === 'LICENSE_ACTUAL_FEES'/)
assert.match(licenseFlow, /flowNextAction === 'INSURANCE_ACTUAL_FEE'/)
assert.ok(
  licenseFlow.indexOf("flowNextAction === 'LICENSE_ACTUAL_FEES'") <
    licenseFlow.indexOf("status === 'PENDING_OWNER_CONFIRMATION'"),
  '费用责任入口必须先于交车等待兜底'
)

assert.match(licensePage, /name="fees"/)
assert.match(licensePage, /this\.activeTab = 'fees'[\s\S]*this\.openDetail\(this\.rows\[0\]\)/)
assert.match(licensePage, /未找到对应的牌证工单/)
assert.match(licensePage, /backend_confirmation_required: '待后台复核'/)
assert.match(licensePage, /purchaseTaxYuan: this\.feeYuan\(this\.detail\.confirmedPurchaseTaxCents\)/)
assert.match(licensePage, /licenseFeeYuan: this\.feeYuan\(this\.detail\.confirmedLicenseFeeCents\)/)
assert.doesNotMatch(licensePage, /feeYuan\(confirmed, quoted\)/)
assert.match(licensePage, /v-model\.number="actualFeeForm\.purchaseTaxYuan"[\s\S]*placeholder="请输入实际金额"/)
assert.match(licensePage, /purchaseTaxMissing[\s\S]*this\.actualFeeForm\.purchaseTaxYuan === ''/)
assert.doesNotMatch(licensePage, /确认三项费用/)

console.log('purchase flow recovery contract passed')
