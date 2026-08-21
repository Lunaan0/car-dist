import request from '@/utils/request'

export function listMarketingManagerApplications(query) {
  return request({
    url: '/dist-marketing-manager/list',
    method: 'get',
    params: query
  })
}

export function getMarketingManagerSummary() {
  return request({ url: '/dist-marketing-manager/summary', method: 'get' })
}

export function listMarketingManagerHistory(query) {
  return request({ url: '/dist-marketing-manager/applications', method: 'get', params: query })
}

export function getMarketingManagerApplication(id) {
  return request({ url: `/dist-marketing-manager/applications/${id}`, method: 'get' })
}

export function listMarketingManagers(query) {
  return request({ url: '/dist-marketing-manager/managers', method: 'get', params: query })
}

export function getMarketingManager(id) {
  return request({ url: `/dist-marketing-manager/managers/${id}`, method: 'get' })
}

export function listMarketingManagerMembers(id, query) {
  return request({ url: `/dist-marketing-manager/managers/${id}/members`, method: 'get', params: query })
}

export function listMarketingManagerOrders(id, query) {
  return request({ url: `/dist-marketing-manager/managers/${id}/orders`, method: 'get', params: query })
}

export function listMarketingManagerStores() {
  return request({
    url: '/dist-marketing-manager/stores',
    method: 'get'
  })
}

export function approveMarketingManager(userId) {
  return request({
    url: `/dist-marketing-manager/${userId}/approve`,
    method: 'post'
  })
}

export function rejectMarketingManager(userId, reason) {
  return request({
    url: `/dist-marketing-manager/${userId}/reject`,
    method: 'post',
    data: { reason }
  })
}
