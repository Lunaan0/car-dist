import request from '@/utils/request'

export function listMaintenanceService(query) {
  return request({
    url: '/dist-maintenance-service/list',
    method: 'get',
    params: query
  })
}

export function getMaintenanceService(id) {
  return request({
    url: '/dist-maintenance-service/' + id,
    method: 'get'
  })
}

export function addMaintenanceService(data) {
  return request({
    url: '/dist-maintenance-service',
    method: 'post',
    data: data
  })
}

export function updateMaintenanceService(data) {
  return request({
    url: '/dist-maintenance-service',
    method: 'put',
    data: data
  })
}

export function removeMaintenanceService(ids) {
  return request({
    url: '/dist-maintenance-service/' + ids,
    method: 'delete'
  })
}
