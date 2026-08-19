const APPROVAL_PLAN_REQUIRED_TARGETS = ['approval_in_progress', 'approved']

/**
 * 返回审批流转前必须补齐的贷款方案字段。
 * 这里与后端审批方案校验保持同一口径，用于在请求发出前给出可操作的补录入口；
 * 后端校验仍然保留，防止接口被绕过或并发修改后写入不完整数据。
 */
export function approvalPlanMissingFields(detail) {
  if (!detail) return []
  const missing = []
  if (Number(detail.approvedAmountCents || 0) <= 0) missing.push('审批贷款金额')
  const periods = Number(detail.totalPeriods || 0)
  if (!Number.isInteger(periods) || periods <= 0 || periods > 120 || periods % 12 !== 0) missing.push('还款期数')
  if (Number(detail.monthlyPaymentCents || 0) <= 0) missing.push('月供金额')
  if (!detail.firstRepaymentDate) missing.push('首期还款日')
  return missing
}

export function requiresApprovalPlanCompletion(detail, targetStatus) {
  return APPROVAL_PLAN_REQUIRED_TARGETS.includes(targetStatus) && approvalPlanMissingFields(detail).length > 0
}

/**
 * 用订单申请方案补齐尚未录入的审批字段。已有审批值和本地草稿始终优先，
 * 因此这里只提供录入默认值，不会把申请方案直接当作银行审批结果持久化。
 */
export function applyOrderPlanDefaults(form, detail) {
  const result = { ...form }
  const planWasNeverFilled = Number(result.approvedAmountYuan || 0) <= 0
    && Number(result.monthlyPaymentYuan || 0) <= 0
    && !result.firstRepaymentDate
  if (Number(result.approvedAmountYuan || 0) <= 0 && Number(detail && detail.applicationAmountCents) > 0) {
    result.approvedAmountYuan = Number((Number(detail.applicationAmountCents) / 100).toFixed(2))
  }
  // 兼容旧页面自动保存的空草稿：旧草稿即使未录入方案，也可能携带界面默认的 36 期。
  if ((planWasNeverFilled || Number(result.totalPeriods || 0) <= 0) && Number(detail && detail.orderLoanYears) > 0) {
    result.totalPeriods = Number(detail.orderLoanYears) * 12
  }
  if (Number(result.monthlyPaymentYuan || 0) <= 0 && Number(detail && detail.orderMonthlyPaymentCents) > 0) {
    result.monthlyPaymentYuan = Number((Number(detail.orderMonthlyPaymentCents) / 100).toFixed(2))
  }
  if (!result.firstRepaymentDate && detail && detail.orderNextPaymentDate) {
    result.firstRepaymentDate = detail.orderNextPaymentDate
  }
  return result
}
