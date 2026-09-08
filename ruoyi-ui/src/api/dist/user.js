import request from '@/utils/request'

export function listDistUser(data) {
  return request({
    url: '/dist-user/list',
    method: 'post',
    data
  })
}

export function getDistUserDashboard() {
  return request({
    url: '/dist-user/dashboard',
    method: 'get'
  })
}

export function getDistUserTree() {
  return request({
    url: '/dist-user/tree',
    method: 'get'
  })
}

export function getDistUserTreeEntry() {
  return request({ url: '/dist-user/tree/entry', method: 'get' })
}

export function getDistUserTreeChildren(params) {
  return request({ url: '/dist-user/tree/children', method: 'get', params })
}

export function searchDistUserTree(data) {
  return request({ url: '/dist-user/tree/search', method: 'post', data })
}

export function refreshDistUserOrganization() {
  return request({
    url: '/dist-user/organization/refresh',
    method: 'post'
  })
}

export function getDistUser(id) {
  return request({
    url: '/dist-user/' + id,
    method: 'get'
  })
}

export function getDistUserArchive(id) {
  return request({
    url: '/dist-user/archive/' + id,
    method: 'get'
  })
}

export function getDistUserParentOptions(level, excludeUserId) {
  return request({
    url: '/dist-user/parent-options',
    method: 'get',
    params: { level, excludeUserId }
  })
}

export function getDistUserStoreReferrerOptions() {
  return request({
    url: '/dist-user/store-referrer-options',
    method: 'get'
  })
}

export function addDistUser(data) {
  return request({
    url: '/dist-user',
    method: 'post',
    data
  })
}

export function updateDistUser(data) {
  return request({
    url: '/dist-user',
    method: 'put',
    data
  })
}

export function resetDistUserPassword(data) {
  return request({
    url: '/dist-user/password',
    method: 'put',
    data
  })
}

export function updateDistUserEmployee(data) {
  return request({
    url: '/dist-user/employee',
    method: 'put',
    data
  })
}

export function updateDistUserParent(data) {
  return request({
    url: '/dist-user/parent',
    method: 'put',
    data
  })
}

export function updateDistUserRegion(data) {
  return request({
    url: '/dist-user/region',
    method: 'put',
    data
  })
}

export function updateDistUserStatus(data) {
  return request({
    url: '/dist-user/status',
    method: 'put',
    data
  })
}

export function listDistUserChangeLog(data) {
  return request({
    url: '/dist-user/change-log/list',
    method: 'post',
    data
  })
}

export function deleteDistUser(ids) {
  return request({
    url: '/dist-user/' + ids,
    method: 'delete'
  })
}
