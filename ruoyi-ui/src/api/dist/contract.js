import request from '@/utils/request'

export function getContractSummary(query) {
  return request({ url: '/dist-contract/summary', method: 'get', params: query })
}

export function listContract(query) {
  return request({ url: '/dist-contract/list', method: 'get', params: query })
}

export function getContract(id) {
  return request({ url: `/dist-contract/${id}`, method: 'get' })
}

export function getContractPreviewUrl(id) {
  return request({ url: `/dist-contract/${id}/preview-url`, method: 'get' })
}

export function getContractDownloadUrl(id) {
  return request({ url: `/dist-contract/${id}/download-url`, method: 'get' })
}

export function retryContractArchive(id) {
  return request({ url: `/dist-contract/${id}/archive/retry`, method: 'post' })
}

export function getContractProviderReadiness() {
  return request({ url: '/dist-contract/provider-readiness', method: 'get' })
}

export function getQizongResources() {
  return request({ url: '/dist-contract/electronic-sign/resources', method: 'get' })
}

export function createContractParticipantSignUrl(recordId, participantId) {
  return request({ url: `/dist-contract/${recordId}/participants/${participantId}/sign-url`, method: 'post' })
}

export function cancelContract(recordId) {
  return request({ url: `/dist-contract/${recordId}/cancel`, method: 'post' })
}

export function rebuildRegionPromotionContract(recordId, reason) {
  return request({
    url: `/dist-contract/${recordId}/region-promotion/rebuild`,
    method: 'post',
    data: { reason }
  })
}
