import request, { download } from '@/utils/request'

export function listDistEquity(data) {
  return request({
    url: '/dist-equity/list',
    method: 'post',
    data
  })
}

export function getDistEquitySummary() {
  return request({
    url: '/dist-equity/summary',
    method: 'get'
  })
}

export function listDistEquityTargets(data) {
  return request({
    url: '/dist-equity/targets',
    method: 'post',
    data
  })
}

export function getDistEquity(id) {
  return request({
    url: '/dist-equity/' + id,
    method: 'get'
  })
}

export function addDistEquity(data) {
  return request({
    url: '/dist-equity',
    method: 'post',
    data
  })
}

export function updateDistEquity(data) {
  return request({
    url: '/dist-equity',
    method: 'put',
    data
  })
}

export function deleteDistEquity(ids) {
  return request({
    url: '/dist-equity/' + ids,
    method: 'delete'
  })
}

export function exportDistEquity(query) {
  return download('/dist-equity/export', query || {}, `dist_equity_${new Date().getTime()}.xlsx`)
}
