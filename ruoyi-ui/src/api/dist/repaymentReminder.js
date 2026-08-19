import request from '@/utils/request'

const baseUrl = '/dist-finance/repayment-reminder'

export function listRepaymentReminders(params) {
  return request({ url: `${baseUrl}/list`, method: 'get', params })
}

export function listRepaymentOrderPeriods(financeCaseId) {
  return request({ url: `${baseUrl}/orders/${financeCaseId}/periods`, method: 'get' })
}

export function updateRepaymentRecipient(financeCaseId, data) {
  return request({ url: `${baseUrl}/orders/${financeCaseId}/recipient`, method: 'put', data })
}

export function markRepaymentOverdue(recordId, data) {
  return request({ url: `${baseUrl}/${recordId}/overdue`, method: 'put', data })
}

export function cancelRepaymentOverdue(recordId, data) {
  return request({ url: `${baseUrl}/${recordId}/overdue/cancel`, method: 'put', data })
}

export function sendRepaymentReminder(recordId, data) {
  return request({ url: `${baseUrl}/${recordId}/notifications`, method: 'post', data })
}

export function sendRepaymentDueReminder(recordId, data) {
  return request({ url: `${baseUrl}/${recordId}/due-notifications`, method: 'post', data })
}

export function listRepaymentNotifications(recordId) {
  return request({ url: `${baseUrl}/${recordId}/notifications`, method: 'get' })
}
