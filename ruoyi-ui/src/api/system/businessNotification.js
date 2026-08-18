import request from '@/utils/request'

export function listBusinessNotifications(query) {
  return request({ url: '/system/business-notifications', method: 'get', params: query })
}

export function getBusinessNotificationFilterOptions() {
  return request({ url: '/system/business-notifications/filter-options', method: 'get' })
}

export function getBusinessNotificationSummary() {
  return request({ url: '/system/business-notifications/unread-count', method: 'get' })
}

export function getBusinessNotificationDetail(id) {
  return request({ url: `/system/business-notifications/${id}`, method: 'get' })
}

export function markBusinessNotificationRead(id) {
  return request({ url: `/system/business-notifications/${id}/read`, method: 'put' })
}

export function markBusinessNotificationsReadAll() {
  return request({ url: '/system/business-notifications/read-all', method: 'put' })
}

export function processBusinessNotification(id, status, remark) {
  return request({
    url: `/system/business-notifications/${id}/process`,
    method: 'put',
    params: { status },
    data: remark || ''
  })
}

export function listBusinessNotificationAssignees(id) {
  return request({ url: `/system/business-notifications/${id}/assignees`, method: 'get' })
}

export function assignBusinessNotification(id, data) {
  return request({ url: `/system/business-notifications/${id}/assign`, method: 'put', data })
}
