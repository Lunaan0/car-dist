import request from '@/utils/request'

export function getDeliveryRule() {
  return request({
    url: '/dist/delivery-rule',
    method: 'get'
  })
}

export function updateDeliveryRule(data) {
  return request({
    url: '/dist/delivery-rule',
    method: 'put',
    data: data
  })
}
