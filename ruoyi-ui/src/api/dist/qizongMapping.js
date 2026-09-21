import request from '@/utils/request'

export function listQizongMappings(params) {
  return request({ url: '/dist-qizong-mapping/list', method: 'get', params })
}

export function addQizongMapping(data) {
  return request({ url: '/dist-qizong-mapping', method: 'post', data })
}

export function updateQizongMapping(data) {
  return request({ url: '/dist-qizong-mapping', method: 'put', data })
}

export function setQizongMappingEnabled(id, enabled) {
  return request({ url: `/dist-qizong-mapping/${id}/enabled`, method: 'put', params: { enabled } })
}
