import request, { download } from '@/utils/request'

export function listDistStore(query) {
  return request({
    url: '/dist-store/list',
    method: 'post',
    params: query,
    // 列表与待审核数量会并发查询同一地址；它们是只读请求，不应被写操作的重复提交保护误拦截。
    headers: { repeatSubmit: false }
  })
}

export function getDistStore(id) {
  return request({
    url: '/dist-store/' + id,
    method: 'get'
  })
}

/** 后台只读核对荐店事实、收益明细、财务台账和 Outbox 投递状态。 */
export function getDistStorePromotionDiagnostic(id) {
  return request({
    url: '/dist-store/' + id + '/promotion-diagnostic',
    method: 'get'
  })
}

export function updateDistStore(data) {
  return request({
    url: '/dist-store',
    method: 'put',
    data
  })
}

/** 已签约门店追加证明附件；后端保持 signed 状态，不重新进入审核。 */
export function appendDistStoreContractProof(id, data) {
  return request({
    url: '/dist-store/' + id + '/contract-proof/append',
    method: 'put',
    data
  })
}

export function updateDistStoreRegion(id, data) {
  return request({
    url: '/dist-store/' + id + '/region',
    method: 'put',
    data
  })
}

export function auditDistStore(id, data) {
  return request({
    url: '/dist-store/' + id + '/audit',
    method: 'put',
    data
  })
}

export function listDistStoreAll() {
  return request({
    url: '/dist-store/all',
    method: 'get'
  })
}

export function exportDistStore(query) {
  return download('/dist-store/export', query || {}, `dist_store_${new Date().getTime()}.xlsx`)
}
