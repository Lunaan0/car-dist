import request from '@/utils/request'

export function listCarOrderLicense(params) {
  return request({ url: '/car-order-license/list', method: 'get', params })
}

export function getCarOrderLicense(id) {
  return request({ url: '/car-order-license/' + id, method: 'get' })
}

export function getCarOrderLicenseStatistics() {
  return request({ url: '/car-order-license/statistics', method: 'get' })
}

export function getLicenseServiceFeeConfig() {
  return request({ url: '/car-order-license/fee-config', method: 'get' })
}

export function updateLicenseServiceFeeConfig(data) {
  return request({ url: '/car-order-license/fee-config', method: 'put', data })
}

export function updateCarOrderLicenseActualFees(data) {
  return request({ url: '/car-order-license/actual-fees', method: 'put', data })
}

export function createCarOrderLicense(orderId) {
  return request({ url: '/car-order-license/order/' + orderId, method: 'post' })
}

export function addCarOrderLicenseMaterial(licenseId, data) {
  return request({ url: '/car-order-license/' + licenseId + '/materials', method: 'post', data })
}

export function reviewCarOrderLicenseMaterial(data) {
  return request({ url: '/car-order-license/material-review', method: 'put', data })
}

export function saveCarOrderLicenseTempPlate(data) {
  return request({ url: '/car-order-license/temp-plate', method: 'post', data })
}

export function reviewCarOrderLicenseTempPlate(data) {
  return request({ url: '/car-order-license/temp-plate-review', method: 'put', data })
}

export function updateCarOrderLicenseMortgage(data) {
  return request({ url: '/car-order-license/mortgage', method: 'put', data })
}

export function forceCarOrderLicenseDelivery(data) {
  return request({ url: '/car-order-license/force-delivery', method: 'put', data })
}

export function uploadCarOrderLicenseFile(licenseId, file, category) {
  const data = new FormData()
  data.append('file', file)
  data.append('category', category)
  data.append('licenseId', licenseId)
  return request({ url: '/oss/storage/license-material', method: 'post', data, headers: { 'Content-Type': 'multipart/form-data', repeatSubmit: false } })
}

export function previewCarOrderLicenseFile(licenseId, objectKey) {
  return request({ url: '/oss/storage/license-material/preview', method: 'get', params: { licenseId, objectKey }, responseType: 'blob' })
}

export function downloadCarOrderLicenseFile(licenseId, objectKey) {
  return request({ url: '/oss/storage/license-material/download', method: 'get', params: { licenseId, objectKey } })
}

export function previewCarOrderDeliveryMaterial(licenseId, materialId) {
  return request({ url: `/car-order-license/${licenseId}/delivery-materials/${materialId}/preview`, method: 'get' })
}

export function downloadCarOrderDeliveryMaterial(licenseId, materialId) {
  return request({ url: `/car-order-license/${licenseId}/delivery-materials/${materialId}/download`, method: 'get' })
}

export function updateCarOrderLicenseProgress(data) {
  return request({ url: '/car-order-license/progress', method: 'put', data })
}

export function saveCarOrderLicenseSelection(data) {
  return request({ url: '/car-order-license/selection', method: 'put', data })
}

export function reviewOwnerLicenseSelection(data) {
  return request({ url: '/car-order-license/owner-selection-review', method: 'put', data })
}

export function archiveCarOrderLicense(data) {
  return request({ url: '/car-order-license/archive', method: 'put', data })
}

export function rejectCarOrderLicenseFormalDocuments(data) {
  return request({ url: '/car-order-license/formal-doc-reject', method: 'put', data })
}

export function reviewCarOrderLicenseFormalDocument(data) {
  return request({ url: '/car-order-license/formal-doc-review', method: 'put', data })
}

export function completeCarOrderLicense(id) {
  return request({ url: '/car-order-license/' + id + '/complete', method: 'put' })
}
