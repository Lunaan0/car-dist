import request, { download } from '@/utils/request'

export function listDistStore(query) {
  return request({
    url: '/dist-store/list',
    method: 'post',
    params: query
  })
}

export function getDistStore(id) {
  return request({
    url: '/dist-store/' + id,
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

export function listDistStoreAll() {
  return request({
    url: '/dist-store/all',
    method: 'get'
  })
}

export function exportDistStore(query) {
  return download('/dist-store/export', query || {}, `dist_store_${new Date().getTime()}.xlsx`)
}
