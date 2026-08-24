import request from '@/utils/request'

export function listVehicleArchives(params) {
  return request({ url: '/vehicle-archive/list', method: 'get', params })
}

export function getVehicleArchive(orderId) {
  return request({ url: `/vehicle-archive/orders/${orderId}`, method: 'get' })
}

export function uploadPurchaseInvoice(orderId, file) {
  const data = new FormData()
  data.append('file', file)
  return request({
    url: `/vehicle-archive/orders/${orderId}/purchase-invoice`,
    method: 'post',
    data,
    headers: { 'Content-Type': 'multipart/form-data', repeatSubmit: false }
  })
}

export function previewVehicleArchiveFile(orderId, sourceKey) {
  return request({
    url: `/vehicle-archive/orders/${orderId}/files/preview`,
    method: 'get',
    params: { sourceKey }
  })
}

export function downloadVehicleArchiveFile(orderId, sourceKey) {
  return request({
    url: `/vehicle-archive/orders/${orderId}/files/download`,
    method: 'get',
    params: { sourceKey }
  })
}
