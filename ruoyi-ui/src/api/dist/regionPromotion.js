import request from '@/utils/request'

export function getRegionPromotionConfig() { return request({ url: '/dist-region-promotion/config', method: 'get' }) }
export function saveRegionPromotionConfig(data) { return request({ url: '/dist-region-promotion/config', method: 'put', data }) }
export function listRegionPromotionApplications(params) { return request({ url: '/dist-region-promotion/applications', method: 'get', params }) }
export function getRegionPromotionDetail(id) { return request({ url: `/dist-region-promotion/applications/${id}`, method: 'get' }) }
export function getRegionPromotionBindingOptions(id) { return request({ url: `/dist-region-promotion/applications/${id}/binding-options`, method: 'get' }) }
export function approveRegionPromotionApplication(id, data) { return request({ url: `/dist-region-promotion/applications/${id}/approve`, method: 'post', data }) }
export function rejectRegionPromotionApplication(id, reason) { return request({ url: `/dist-region-promotion/applications/${id}/reject`, method: 'post', params: { reason } }) }
export function cancelRegionPromotionApplication(id, reason) { return request({ url: `/dist-region-promotion/applications/${id}/cancel`, method: 'post', data: { reason } }) }
