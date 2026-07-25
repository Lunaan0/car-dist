import request from '@/utils/request'
export const listServiceOrderReview = query => request({ url: '/dist-service-order-review/list', method: 'get', params: query })
export const getServiceOrderReview = id => request({ url: '/dist-service-order-review/' + id, method: 'get' })
export const deleteServiceOrderReview = (orderType, orderId) => request({ url: `/dist-service-order-review/${orderType}/${orderId}`, method: 'delete' })
