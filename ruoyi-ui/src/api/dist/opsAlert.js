import request from '@/utils/request'

export function getDistOpsWarningSummary() {
  return request({
    url: '/dist-ops-alert/warning/summary',
    method: 'get'
  })
}

export function listDistOpsWarnings(data) {
  return request({
    url: '/dist-ops-alert/warning/list',
    method: 'post',
    data
  })
}

export function refreshDistOpsWarnings() {
  return request({
    url: '/dist-ops-alert/warning/refresh',
    method: 'post'
  })
}

export function listDistOpsTraces(data) {
  return request({
    url: '/dist-ops-alert/trace/list',
    method: 'post',
    data
  })
}
