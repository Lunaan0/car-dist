const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const assert = require('node:assert/strict')
const vm = require('node:vm')

const helperPath = path.join(__dirname, '../src/views/dist/financeCase/approvalPlan.js')
const financeServicePath = path.join(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/impl/CarFinanceServiceImpl.java')
const helperSource = fs.readFileSync(helperPath, 'utf8')
  .replace(/\bexport\s+/g, '')
  + '\n;globalThis.__approvalPlan = { applyOrderPlanDefaults, approvalPlanMissingFields, requiresApprovalPlanCompletion };'
const context = { globalThis: {} }
vm.runInNewContext(helperSource, context, { filename: helperPath })

const { applyOrderPlanDefaults, approvalPlanMissingFields, requiresApprovalPlanCompletion } = context.globalThis.__approvalPlan

test('空审批方案从订单申请数据自动带出且不编造首期还款日', () => {
  const result = applyOrderPlanDefaults(
    { approvedAmountYuan: undefined, totalPeriods: 36, monthlyPaymentYuan: undefined, firstRepaymentDate: '' },
    { applicationAmountCents: 11992000, orderLoanYears: 2, orderMonthlyPaymentCents: 525569, orderNextPaymentDate: null }
  )
  assert.equal(result.approvedAmountYuan, 119920)
  assert.equal(result.totalPeriods, 24)
  assert.equal(result.monthlyPaymentYuan, 5255.69)
  assert.equal(result.firstRepaymentDate, '')
})

test('自动带出不会覆盖已有审批值或本地草稿', () => {
  const result = applyOrderPlanDefaults(
    { approvedAmountYuan: 100000, totalPeriods: 36, monthlyPaymentYuan: 3600, firstRepaymentDate: '2026-10-01' },
    { applicationAmountCents: 11992000, orderLoanYears: 2, orderMonthlyPaymentCents: 525569, orderNextPaymentDate: '2026-09-01' }
  )
  assert.equal(result.approvedAmountYuan, 100000)
  assert.equal(result.totalPeriods, 36)
  assert.equal(result.monthlyPaymentYuan, 3600)
  assert.equal(result.firstRepaymentDate, '2026-10-01')
})

test('审批方案缺失时返回全部待补字段', () => {
  assert.deepEqual(
    Array.from(approvalPlanMissingFields({ approvedAmountCents: null, totalPeriods: 35, monthlyPaymentCents: 0, firstRepaymentDate: '' })),
    ['审批贷款金额', '还款期数', '月供金额', '首期还款日']
  )
})

test('只有进入审批流程时才拦截不完整方案', () => {
  const incomplete = { approvedAmountCents: null, totalPeriods: 36, monthlyPaymentCents: 200000, firstRepaymentDate: '2026-09-01' }
  assert.equal(requiresApprovalPlanCompletion(incomplete, 'approval_in_progress'), true)
  assert.equal(requiresApprovalPlanCompletion(incomplete, 'approved'), true)
  assert.equal(requiresApprovalPlanCompletion(incomplete, 'rejected'), false)
})

test('完整方案允许提交审批', () => {
  const complete = { approvedAmountCents: 10000000, totalPeriods: 36, monthlyPaymentCents: 300000, firstRepaymentDate: '2026-09-01' }
  assert.deepEqual(Array.from(approvalPlanMissingFields(complete)), [])
  assert.equal(requiresApprovalPlanCompletion(complete, 'approval_in_progress'), false)
})

test('金融办理抽屉提供补录入口并在提交前执行方案检查', () => {
  const page = fs.readFileSync(path.join(__dirname, '../src/views/dist/financeCase/index.vue'), 'utf8')
  assert.match(page, />立即完善</)
  assert.match(page, /guideToCompleteApprovalPlan\(targetStatus\)/)
  assert.match(page, /guideToCompleteApprovalPlan\(this\.transitionForm\.targetStatus\)/)
})

test('审批通过后不以首付状态隐藏银行放款下一步', () => {
  const page = fs.readFileSync(path.join(__dirname, '../src/views/dist/financeCase/index.vue'), 'utf8')
  assert.match(page, /approved: \['funding_in_progress'\]/)
  assert.doesNotMatch(page, /detail\.canStartFunding === false/)
  assert.doesNotMatch(page, /客户首付尚未支付，暂不能开始银行放款/)
})

test('银行放款状态流转不以客户首付支付作为服务端门禁', () => {
  const service = fs.readFileSync(financeServicePath, 'utf8')
  assert.match(service, /if \(FUNDING_IN_PROGRESS\.equals\(target\)\) \{\s*if \(transitionDTO\.getExpectedFundingDate\(\) == null\)/)
  assert.doesNotMatch(service, /客户首付尚未支付，不能开始银行放款/)
  assert.doesNotMatch(service, /客户首付尚未支付，不能确认银行放款/)
})
