import request from '@/utils/request'

export function listOwnerSalesmanAttribution(data) {
  return request({
    url: '/dist/owner-salesman-attribution/list',
    method: 'post',
    data
  })
}

export function listOwnerSalesmanOptions(keyword) {
  return request({
    url: '/dist/owner-salesman-attribution/salesman-options',
    method: 'get',
    params: { keyword }
  })
}

export function adjustOwnerSalesmanAttribution(data) {
  return request({
    url: '/dist/owner-salesman-attribution',
    method: 'put',
    data
  })
}
