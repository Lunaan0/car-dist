import request from '@/utils/request'

export function listMaintenancePlans(query) {
  return request({ url: '/dist-admin/vehicle-maintenance/plans', method: 'get', params: query })
}

export function getMaintenancePlan(id) {
  return request({ url: `/dist-admin/vehicle-maintenance/plans/${id}`, method: 'get' })
}

export function listMaintenancePlanEvents(id, query) {
  return request({ url: `/dist-admin/vehicle-maintenance/plans/${id}/events`, method: 'get', params: query })
}

export function listMaintenanceReminderEvents(query) {
  return request({ url: '/dist-admin/vehicle-maintenance/events', method: 'get', params: query })
}

export function updateMaintenanceMileage(id, data) {
  return request({ url: `/dist-admin/vehicle-maintenance/plans/${id}/mileage`, method: 'put', data })
}

export function updateMaintenancePlan(id, data) {
  return request({ url: `/dist-admin/vehicle-maintenance/plans/${id}`, method: 'put', data })
}

export function sendMaintenanceReminder(id, data) {
  return request({ url: `/dist-admin/vehicle-maintenance/plans/${id}/reminders`, method: 'post', data })
}

export function listMaintenanceRules(query) {
  return request({ url: '/dist-admin/vehicle-maintenance/rules', method: 'get', params: query })
}

export function saveMaintenanceRule(data) {
  return request({ url: '/dist-admin/vehicle-maintenance/rules', method: 'put', data })
}
