import request from '@/utils/request'

export function listContractFlowConfig(query) { return request({ url: '/dist-contract-flow-config/page', method: 'get', params: query }) }
export function getContractFlowConfig(id) { return request({ url: `/dist-contract-flow-config/${id}`, method: 'get' }) }
export function addContractFlowConfig(data) { return request({ url: '/dist-contract-flow-config', method: 'post', data }) }
export function updateContractFlowConfig(data) { return request({ url: '/dist-contract-flow-config', method: 'put', data }) }
export function copyContractFlowConfig(id) { return request({ url: `/dist-contract-flow-config/${id}/copy`, method: 'post' }) }
export function validateContractFlowConfig(id) { return request({ url: `/dist-contract-flow-config/${id}/validate`, method: 'post' }) }
export function publishContractFlowConfig(id) { return request({ url: `/dist-contract-flow-config/${id}/publish`, method: 'post' }) }
export function disableContractFlowConfig(id) { return request({ url: `/dist-contract-flow-config/${id}/disable`, method: 'post' }) }
export function getContractFlowMetadata() { return request({ url: '/dist-contract-flow-config/metadata', method: 'get' }) }
export function getContractFlowFieldSources() { return request({ url: '/dist-contract-flow-config/field-sources', method: 'get' }) }
export function listContractFlowTemplates(providerCode = 'qizong') { return request({ url: '/dist-contract-flow-config/template-options', method: 'get', params: { providerCode } }) }
