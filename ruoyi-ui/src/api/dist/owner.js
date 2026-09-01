import request from '@/utils/request'

export function listOwnerUser(data) {
  return request({ url: '/owner-user/list', method: 'post', data })
}

export function getOwnerUser(id) {
  return request({ url: '/owner-user', method: 'get', params: { id } })
}

export function updateOwnerUser(data) {
  return request({ url: '/owner-user', method: 'put', data })
}

export function updateOwnerUserStatus(data) {
  return request({ url: '/owner-user/status', method: 'put', data })
}
