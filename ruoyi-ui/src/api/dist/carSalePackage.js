import request from '@/utils/request'

export function listCarSalePackages(query) {
  return request({ url: '/dist-car-sale-package/list', method: 'get', params: query })
}

export function listCarSalePackageVariantOptions() {
  return request({ url: '/dist-car-sale-package/variant-options', method: 'get' })
}

export function addCarSalePackage(data) {
  return request({ url: '/dist-car-sale-package', method: 'post', data: data })
}

export function updateCarSalePackage(data) {
  return request({ url: '/dist-car-sale-package', method: 'put', data: data })
}

export function removeCarSalePackage(ids) {
  return request({ url: '/dist-car-sale-package/' + ids, method: 'delete' })
}
