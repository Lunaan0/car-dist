import request from '@/utils/request'

export function listServiceTechnician(query) {
  return request({ url: '/dist/service-technician/list', method: 'get', params: query })
}

export function auditServiceTechnician(data) {
  return request({ url: '/dist/service-technician/audit', method: 'put', data: data })
}

export function getServiceTechnician(id) {
  return request({ url: '/dist/service-technician/' + id, method: 'get' })
}

export function updateServiceTechnicianStatus(data) {
  return request({ url: '/dist/service-technician/service-status', method: 'put', data: data })
}
