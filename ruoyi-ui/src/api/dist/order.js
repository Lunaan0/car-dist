import request from '@/utils/request'

export function listCarOrder(data) {
  return request({
    url: '/order/list',
    method: 'post',
    data: data
  })
}

export function hideCarOrder(id) {
  return request({ url: '/order/' + id + '/admin-hide', method: 'post' })
}

export function restoreCarOrder(id) {
  return request({ url: '/order/' + id + '/admin-restore', method: 'post' })
}

export function getCarOrder(id) {
  return request({
    url: '/order/' + id,
    method: 'get'
  })
}

export function claimCarOrder(id, data) {
  return request({
    url: '/order/' + id + '/claim',
    method: 'post',
    data
  })
}

export function updateOrderServiceFee(data) {
  return request({
    url: '/order/service-fee',
    method: 'put',
    data: data
  })
}

export function updateOrderActualFees(data) {
  return request({
    url: '/order/actual-fees',
    method: 'put',
    data: data
  })
}

// 五项客户应付费用和员工交付结算共用同一表单；金额均以整数分提交。
export function saveOrderFinalFees(id, data) {
  return request({
    url: '/order/' + id + '/final-fees',
    method: 'put',
    data: data
  })
}

export function confirmOrderFinalFees(id, data) {
  return request({
    url: '/order/' + id + '/final-fees/confirm',
    method: 'post',
    data: data
  })
}

export function updateOrderCostSnapshot(id, data) {
  return request({
    url: '/order/' + id + '/costs',
    method: 'put',
    data
  })
}

export function updateOrderDepositAmount(id, data) {
  return request({
    url: '/order/' + id + '/deposit-amount',
    method: 'put',
    data: data
  })
}

export function getOrderDepartmentTasks(id) {
  return request({
    url: '/order/' + id + '/department-tasks',
    method: 'get'
  })
}

export function allocateCarOrderVehicle(id) {
  return request({
    url: '/order/' + id + '/vehicle/allocate',
    method: 'post'
  })
}

export function releaseCarOrderVehicle(id, reason) {
  return request({
    url: '/order/' + id + '/vehicle/release',
    method: 'post',
    params: reason ? { reason } : undefined
  })
}

// 仅取消尚未确认定金且未绑定车辆的购车订单，不调用车辆释放接口。
export function cancelCarOrderBeforeDepositConfirmation(id, reason) {
  return request({
    url: '/order/' + id + '/cancel-before-deposit-confirmation',
    method: 'post',
    params: { reason }
  })
}

// 已支付定金的订单由后台退款并取消；如有占用车辆，后端会在同一事务内释放。
export function refundCarOrderDepositAndCancel(id, reason) {
  return request({
    url: '/order/' + id + '/refund-deposit-and-cancel',
    method: 'post',
    params: { reason }
  })
}

export function confirmCarOrderPayment(id, data) {
  return request({
    url: '/order/' + id + '/payment/confirm',
    method: 'post',
    data: data
  })
}

export function confirmCarOrderDelivery(id, data) {
  return request({
    url: '/order/' + id + '/delivery',
    method: 'post',
    data: data
  })
}

export function getCarOrderDeliveryRecord(id) {
  return request({ url: '/order/' + id + '/delivery-record', method: 'get' })
}

export function saveCarOrderDeliveryDraft(id, data) {
  return request({ url: '/order/' + id + '/delivery/draft', method: 'put', data })
}

export function createCarOrderDeliveryRectificationDraft(id) {
  return request({ url: '/order/' + id + '/delivery/rectification-draft', method: 'post' })
}

export function uploadCarOrderDeliveryMaterial(id, materialType, materialName, file) {
  const data = new FormData()
  data.append('materialType', materialType)
  if (materialName) data.append('materialName', materialName)
  data.append('file', file)
  return request({ url: '/order/' + id + '/delivery/materials', method: 'post', data, headers: { 'Content-Type': 'multipart/form-data' }, timeout: 10 * 60 * 1000 })
}

export function deleteCarOrderDeliveryMaterial(id, materialId) {
  return request({ url: '/order/' + id + '/delivery/materials/' + materialId, method: 'delete' })
}

export function previewCarOrderDeliveryMaterial(id, materialId) {
  return request({ url: '/order/' + id + '/delivery/materials/' + materialId + '/preview', method: 'get' })
}

export function getCarOrderDeliveryEmployees(id) {
  return request({
    url: '/order/' + id + '/delivery-employees',
    method: 'get'
  })
}

export function getCarOrderPayment(id) {
  return request({
    url: '/order/' + id + '/payment',
    method: 'get'
  })
}

export function createCarOrderPayment(id) {
  return request({
    url: '/order/' + id + '/payment',
    method: 'post'
  })
}

export function confirmMockCarOrderPayment(id) {
  return request({
    url: '/order/' + id + '/payment/mock-success',
    method: 'post'
  })
}

export function refundCarOrderPayment(id, data) {
  return request({
    url: '/order/' + id + '/payment/refund',
    method: 'post',
    data: data
  })
}
