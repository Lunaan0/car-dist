import request, { download } from '@/utils/request'

export function listAccessory(query) {
  return request({
    url: '/dist-accessory/list',
    method: 'get',
    params: query
  })
}

export function getAccessory(id) {
  return request({
    url: '/dist-accessory/' + id,
    method: 'get'
  })
}

export function addAccessory(data) {
  return request({
    url: '/dist-accessory',
    method: 'post',
    data: data
  })
}

export function updateAccessory(data) {
  return request({
    url: '/dist-accessory',
    method: 'put',
    data: data
  })
}

export function removeAccessory(ids) {
  return request({
    url: '/dist-accessory/' + ids,
    method: 'delete'
  })
}

export function exportAccessory(query) {
  return download('/dist-accessory/export', query || {}, `dist_accessory_${new Date().getTime()}.xlsx`)
}

export function listStoreAccessoryInventory(query) {
  return request({
    url: '/dist-accessory/store-inventory',
    method: 'get',
    params: query
  })
}

export function adjustStoreAccessoryInventory(storeId, accessoryId, data) {
  return request({
    url: `/dist-accessory/store-inventory/${storeId}/${accessoryId}/adjust`,
    method: 'put',
    data
  })
}

export function listStoreAccessoryInventoryFlows(query) {
  return request({
    url: '/dist-accessory/store-inventory/flows',
    method: 'get',
    params: query
  })
}
