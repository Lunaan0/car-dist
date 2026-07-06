import request from '@/utils/request'

export function listDistPermissionRole(data) {
  return request({
    url: '/dist-role/list',
    method: 'post',
    data
  })
}

export function getDistPermissionRole(id) {
  return request({
    url: '/dist-role/' + id,
    method: 'get'
  })
}

export function addDistPermissionRole(data) {
  return request({
    url: '/dist-role',
    method: 'post',
    data
  })
}

export function updateDistPermissionRole(data) {
  return request({
    url: '/dist-role',
    method: 'put',
    data
  })
}

export function changeDistPermissionRoleStatus(data) {
  return request({
    url: '/dist-role/status',
    method: 'put',
    data
  })
}

export function deleteDistPermissionRole(ids) {
  return request({
    url: '/dist-role/' + ids,
    method: 'delete'
  })
}

export function getDistPermissionMenuTree() {
  return request({
    url: '/dist-role/menu-tree',
    method: 'get'
  })
}

export function listDistPermissionRoleOptions() {
  return request({
    url: '/dist-role/options',
    method: 'get'
  })
}
