import request from '@/utils/request'

export function listMarketingManagerApplications(query) {
  return request({
    url: '/dist-marketing-manager/list',
    method: 'get',
    params: query
  })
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
