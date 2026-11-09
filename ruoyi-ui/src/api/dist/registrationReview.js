import request from '@/utils/request'

// 港澳台实名注册审核列表（默认查待审核）
export function listRegistrationReviews(query) {
  return request({
    url: '/dist-registration-review/list',
    method: 'get',
    params: query
  })
}

// 注册审核详情（含完整证件号）
export function getRegistrationReview(id) {
  return request({
    url: `/dist-registration-review/${id}`,
    method: 'get'
  })
}

// 审核通过
export function approveRegistrationReview(id) {
  return request({
    url: `/dist-registration-review/${id}/approve`,
    method: 'post'
  })
}

// 审核驳回（需填写原因）
export function rejectRegistrationReview(id, remark) {
  return request({
    url: `/dist-registration-review/${id}/reject`,
    method: 'post',
    data: { remark }
  })
}
