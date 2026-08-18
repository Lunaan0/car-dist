import request from '@/utils/request'

export function listOrderGifts(params) {
  return request({ url: '/car-order-gift/list', method: 'get', params })
}

export function listGiftOrderOptions(params) {
  return request({ url: '/car-order-gift/order-options', method: 'get', params })
}

export function addOrderGift(data) {
  return request({ url: '/car-order-gift', method: 'post', data })
}

export function updateOrderGift(data) {
  return request({ url: '/car-order-gift', method: 'put', data })
}

export function deleteOrderGifts(ids) {
  return request({ url: `/car-order-gift/${ids}`, method: 'delete' })
}

export function issueOrderGift(id, data) {
  return request({ url: `/car-order-gift/${id}/issue`, method: 'post', data })
}

export function issueOrderGifts(data) {
  return request({ url: '/car-order-gift/issue/batch', method: 'post', data })
}

export function listGifts(params) {
  return request({ url: '/car-gift/list', method: 'get', params })
}

export function getGift(id) {
  return request({ url: `/car-gift/${id}`, method: 'get' })
}

export function listGiftOptions() {
  return request({ url: '/car-gift/options', method: 'get' })
}

export function addGift(data) {
  return request({ url: '/car-gift', method: 'post', data })
}

export function updateGift(data) {
  return request({ url: '/car-gift', method: 'put', data })
}

export function deleteGifts(ids) {
  return request({ url: `/car-gift/${ids}`, method: 'delete' })
}
