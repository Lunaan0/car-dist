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

export function getServiceTechnicianCertificateUrl(technicianId, skillId, objectKey) {
  return request({
    url: `/dist/service-technician/${technicianId}/skills/${skillId}/certificate-url`,
    method: 'get',
    params: { objectKey }
  })
}

export function updateServiceTechnicianProfile(data) {
  return request({ url: '/dist/service-technician/profile', method: 'put', data: data })
}

/** 编辑资料时仅暂停或恢复指定技能，不改变技师其他技能的接单资格。 */
export function updateServiceTechnicianSkillStatus(data) {
  return request({ url: '/dist/service-technician/skill-status', method: 'put', data: data })
}

export function listServiceTechnicianOrders(technicianId, query) {
  return request({ url: `/dist/service-technician/${technicianId}/orders`, method: 'get', params: query })
}

export function listServiceTechnicianRatingLogs(technicianId, query) {
  return request({ url: `/dist/service-technician/${technicianId}/rating-logs`, method: 'get', params: query })
}

export function updateServiceTechnicianRating(technicianId, data) {
  return request({ url: `/dist/service-technician/${technicianId}/rating`, method: 'put', data })
}

export function listServiceTechnicianServiceCountLogs(technicianId, query) {
  return request({ url: `/dist/service-technician/${technicianId}/service-count-logs`, method: 'get', params: query })
}

export function updateServiceTechnicianServiceCount(technicianId, data) {
  return request({ url: `/dist/service-technician/${technicianId}/service-count`, method: 'put', data })
}

/** 仅返回满足当前订单技能要求且可接单的技师，派单前由服务端再次校验。 */
export function listDispatchCandidates(orderType, orderId) {
  return request({ url: '/dist/service-technician/candidates', method: 'get', params: { orderType, orderId } })
}

export function assignServiceOrder(orderType, orderId, technicianId) {
  return request({ url: `/dist/service-technician/orders/${orderType}/${orderId}/assign`, method: 'put', data: { technicianId } })
}
