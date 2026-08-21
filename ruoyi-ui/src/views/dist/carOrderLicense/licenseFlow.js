const ACCEPTANCE_COMPLETED_STATUSES = ['PROCESSING', 'SELECTED', 'ARCHIVED', 'COMPLETED', 'MORTGAGE_PENDING', 'MORTGAGE_PROCESSING', 'MORTGAGE_COMPLETED']
const TEMP_PLATE_RELEASED_STATUSES = ['TEMP_PLATE_COMPLETED', 'READY_FOR_DELIVERY']

export function canRegisterAcceptance(detail = {}) {
  return detail.materialStatus === 'APPROVED'
    && TEMP_PLATE_RELEASED_STATUSES.includes(detail.licenseStatus)
    && Boolean(detail.deliveredTime)
}

function pendingDeliveryGuidance(detail = {}) {
  if (detail.flowNextAction === 'FINANCE_PROCESSING') {
    return { type: 'info', message: detail.flowBlockingReason || '等待金融部完成贷款审核及银行放款。', targetRoute: 'finance', actionText: '去金融工单' }
  }
  if (detail.flowNextAction === 'LICENSE_ACTUAL_FEES') {
    return { type: 'warning', message: detail.flowBlockingReason || '请先登记购置税和上牌服务费实额。', targetTab: 'fees', actionText: '去登记订单实额' }
  }
  if (detail.flowNextAction === 'BACKEND_FINAL_FEES') {
    return { type: 'warning', message: detail.flowBlockingReason || '五项最终费用已齐，等待订单经办人确认。', targetRoute: 'orderFees', actionText: '去确认最终费用' }
  }
  if (detail.flowNextAction === 'INSURANCE_ACTUAL_FEE') {
    return { type: 'warning', message: detail.flowBlockingReason || '等待保险部登记保险费实额。', targetRoute: 'insurance', actionText: '去保险工单' }
  }
  if (['OWNER_CONFIRM_FINAL_FEES', 'OWNER_PAY_FINAL'].includes(detail.flowNextAction)) {
    return { type: 'info', message: detail.flowBlockingReason || '等待车主完成费用确认及尾款支付。' }
  }
  const status = detail.deliveryStatus
  if (status === 'PENDING_OWNER_CONFIRMATION') {
    return { type: 'info', message: `第 ${detail.deliveryRevisionNo || 1} 轮交车资料已提交，等待车主确认提车。确认后将开放正式上牌受理登记。` }
  }
  if (status === 'OWNER_REJECTED') {
    return { type: 'warning', message: `用户已退回第 ${detail.deliveryRevisionNo || 1} 轮交车资料，请门店整改后重新提交。`, targetRoute: 'order', actionText: '去整改交车资料' }
  }
  if (status === 'DRAFT') {
    return { type: 'warning', message: `第 ${detail.deliveryRevisionNo || 1} 轮交车资料尚未提交用户确认。`, targetRoute: 'order', actionText: '继续登记交车资料' }
  }
  if (status === 'OWNER_CONFIRMED') {
    // OWNER_CONFIRMED 与订单正式交付在同一事务内完成；若短暂读到该组合，仅提示刷新，不能重新开放登记入口。
    return { type: 'info', message: '用户已确认提车，系统正在完成正式交付，请刷新查看最新状态。' }
  }
  return { type: 'warning', message: '临牌已放行，门店尚未登记交车资料。', targetRoute: 'order', actionText: '去登记交车资料' }
}

export function acceptanceGuidance(detail = {}) {
  if (ACCEPTANCE_COMPLETED_STATUSES.includes(detail.licenseStatus)) {
    return { type: 'success', message: `车管所受理已登记${detail.acceptanceNo ? `：${detail.acceptanceNo}` : ''}` }
  }
  if (detail.materialStatus !== 'APPROVED') {
    return { type: 'warning', message: '必需的上牌资料尚未全部审核通过。', targetTab: 'materials', actionText: '去资料审核' }
  }
  if (!TEMP_PLATE_RELEASED_STATUSES.includes(detail.licenseStatus)) {
    return { type: 'warning', message: '临牌尚未审核放行，不能登记正式上牌受理。', targetTab: 'tempPlate', actionText: '去办理临牌' }
  }
  if (!detail.deliveredTime) {
    return pendingDeliveryGuidance(detail)
  }
  return { type: 'success', message: '资料、临牌和正式交付均已完成，可以登记车管所受理。' }
}

export function tempPlateGuidance(detail = {}) {
  if (detail.materialStatus !== 'APPROVED') {
    return { type: 'warning', message: '请先完成全部必需上牌资料审核。', targetTab: 'materials', actionText: '去资料审核' }
  }
  if (detail.tempPlateReviewStatus === 'APPROVED') {
    return detail.deliveredTime
      ? { type: 'success', message: '临牌已审核放行，车辆已正式交付。', targetTab: 'progress', actionText: '去登记受理' }
      : pendingDeliveryGuidance(detail)
  }
  if (detail.forcedDeliveryReason) {
    return detail.deliveredTime
      ? { type: 'warning', message: '该订单已记录临牌强制放行，车辆已正式交付。', targetTab: 'progress', actionText: '去登记受理' }
      : pendingDeliveryGuidance(detail)
  }
  if (detail.tempPlateReviewStatus === 'PENDING') {
    return { type: 'warning', message: '临牌凭证已登记，等待牌证人员审核。' }
  }
  if (detail.tempPlateReviewStatus === 'REJECTED') {
    return { type: 'error', message: `临牌凭证已驳回：${detail.tempPlateReviewRemark || '请重新上传有效凭证'}` }
  }
  return { type: 'info', message: '上牌资料已通过，请登记临牌办理方式并上传凭证。' }
}
