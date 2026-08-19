const ACCEPTANCE_COMPLETED_STATUSES = ['PROCESSING', 'SELECTED', 'ARCHIVED', 'COMPLETED', 'MORTGAGE_PENDING', 'MORTGAGE_PROCESSING', 'MORTGAGE_COMPLETED']
const TEMP_PLATE_RELEASED_STATUSES = ['TEMP_PLATE_COMPLETED', 'READY_FOR_DELIVERY']

export function canRegisterAcceptance(detail = {}) {
  return detail.materialStatus === 'APPROVED'
    && TEMP_PLATE_RELEASED_STATUSES.includes(detail.licenseStatus)
    && Boolean(detail.deliveredTime)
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
    return { type: 'warning', message: '临牌已放行，但车辆尚未正式交付。', targetRoute: 'order', actionText: '去确认交付' }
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
      : { type: 'success', message: '临牌已审核放行，下一步需要在购车订单中确认正式交付。', targetRoute: 'order', actionText: '去确认交付' }
  }
  if (detail.forcedDeliveryReason) {
    return detail.deliveredTime
      ? { type: 'warning', message: '该订单已记录临牌强制放行，车辆已正式交付。', targetTab: 'progress', actionText: '去登记受理' }
      : { type: 'warning', message: '该订单已记录临牌强制放行，等待确认正式交付。', targetRoute: 'order', actionText: '去确认交付' }
  }
  if (detail.tempPlateReviewStatus === 'PENDING') {
    return { type: 'warning', message: '临牌凭证已登记，等待牌证人员审核。' }
  }
  if (detail.tempPlateReviewStatus === 'REJECTED') {
    return { type: 'error', message: `临牌凭证已驳回：${detail.tempPlateReviewRemark || '请重新上传有效凭证'}` }
  }
  return { type: 'info', message: '上牌资料已通过，请登记临牌办理方式并上传凭证。' }
}
