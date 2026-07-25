import request from '@/utils/request'
export const listInsuranceProducts = params => request({ url: '/dist-insurance/product/list', method: 'get', params })
export const saveInsuranceProduct = data => request({ url: '/dist-insurance/product', method: 'post', data })
export const deleteInsuranceProduct = id => request({ url: `/dist-insurance/product/${id}`, method: 'delete' })
export const listInsurancePolicies = params => request({ url: '/dist-insurance/policy/list', method: 'get', params })
export const getInsurancePolicy = id => request({ url: `/dist-insurance/policy/${id}`, method: 'get' })
export const saveInsurancePolicy = data => request({ url: '/dist-insurance/policy', method: 'post', data })
export const addInsuranceFollowup = data => request({ url: '/dist-insurance/followup', method: 'post', data })
export const addInsuranceClaim = data => request({ url: '/dist-insurance/claim', method: 'post', data })
export const addInsuranceMaterial = data => request({ url: '/dist-insurance/material', method: 'post', data })
export const listInsuranceCoverageItems = params => request({ url: '/dist-insurance/coverage-item/list', method: 'get', params })
export const saveInsuranceCoverageItem = data => request({ url: '/dist-insurance/coverage-item', method: 'post', data })
export const deleteInsuranceCoverageItem = id => request({ url: `/dist-insurance/coverage-item/${id}`, method: 'delete' })
export function uploadInsuranceMaterial (file) { const data = new FormData(); data.append('file', file); return request({ url: '/dist-insurance/material/upload', method: 'post', data, headers: { 'Content-Type': 'multipart/form-data' } }) }
