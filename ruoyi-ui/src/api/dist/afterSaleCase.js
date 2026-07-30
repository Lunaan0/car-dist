import request from '@/utils/request'

export function listAfterSaleCases(query) { return request({ url: '/dist-after-sale/case/list', method: 'get', params: query }) }
export function getAfterSaleWorkbench() { return request({ url: '/dist-after-sale/case/workbench', method: 'get' }) }
export function getAfterSaleCase(id) { return request({ url: `/dist-after-sale/case/${id}`, method: 'get' }) }
export function createAfterSaleCase(data) { return request({ url: '/dist-after-sale/case', method: 'post', data }) }
export function handleAfterSaleCase(data) { return request({ url: '/dist-after-sale/case/handle', method: 'put', data }) }
export function completeAfterSaleMaintenance(data) { return request({ url: '/dist-after-sale/case/maintenance/complete', method: 'put', data }) }
export function completeAfterSaleRescue(data) { return request({ url: '/dist-after-sale/case/rescue/complete', method: 'put', data }) }
