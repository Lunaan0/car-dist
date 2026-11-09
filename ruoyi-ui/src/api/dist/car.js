import request from '@/utils/request'
import { getToken } from '@/utils/auth'

/** 上传车型封面图，图片由对象存储服务校验并写入公开桶。 */
export function uploadCarModelCover(data) {
  return request({
    url: '/oss/storage/car-model-cover',
    method: 'post',
    data: data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 上传车型未裁剪原图和公开裁剪图；后端保证只返回完整的一对对象键。 */
export function uploadCarModelCoverPair(data) {
  return request({
    url: '/oss/storage/car-model-cover-pair',
    method: 'post',
    data: data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 上传车型详情图（不裁剪），返回写入 carModel detailImages 的对象键。 */
export function uploadCarModelDetailImage(data) {
  return request({
    url: '/oss/storage/car-model-detail-image',
    method: 'post',
    data: data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 通过后台鉴权代理读取私有原图，供浏览器裁剪画布使用。 */
export function getCarModelOriginalPreview(objectKey) {
  return request({
    url: '/oss/storage/car-model-cover/original',
    method: 'get',
    params: { objectKey: objectKey },
    responseType: 'blob'
  })
}

/** 根据对象键获取车型封面图的短时签名读取地址。 */
export function presignCarModelCover(objectKey) {
  return request({
    url: '/oss/storage/presign',
    method: 'get',
    params: { objectKey: objectKey },
    // 预签名接口要求已登录；显式携带当前后台令牌，避免该调用受请求拦截器配置变化影响。
    headers: { Authorization: 'Bearer ' + getToken() }
  })
}

export function listCarModels(query) {
  return request({
    url: '/dist-admin/car-model/list',
    method: 'get',
    params: query
  })
}

export function listCarModelBrands(query) {
  return request({
    url: '/dist-admin/car-model/brands',
    method: 'get',
    params: query
  })
}

export function getCarModel(id) {
  return request({
    url: '/dist-admin/car-model/' + id,
    method: 'get'
  })
}

export function addCarModel(data) {
  return request({
    url: '/dist-admin/car-model',
    method: 'post',
    data: data
  })
}

export function updateCarModel(data) {
  return request({
    url: '/dist-admin/car-model',
    method: 'put',
    data: data
  })
}

export function removeCarModel(ids) {
  return request({
    url: '/dist-admin/car-model/' + ids,
    method: 'delete'
  })
}

export function listCarVariants(modelId) {
  return request({
    url: '/dist-admin/car-model/' + modelId + '/variants',
    method: 'get'
  })
}

export function addCarVariant(data) {
  return request({
    url: '/dist-admin/car-model/variant',
    method: 'post',
    data: data
  })
}

export function updateCarVariant(data) {
  return request({
    url: '/dist-admin/car-model/variant',
    method: 'put',
    data: data
  })
}

export function removeCarVariant(ids) {
  return request({
    url: '/dist-admin/car-model/variant/' + ids,
    method: 'delete'
  })
}

export function listCarVehicles(query) {
  return request({
    url: '/dist-admin/car-model/vehicle/list',
    method: 'get',
    params: query
  })
}

export function getCarVehicle(id) {
  return request({
    url: '/dist-admin/car-model/vehicle/' + id,
    method: 'get'
  })
}

export function addCarVehicle(data) {
  return request({
    url: '/dist-admin/car-model/vehicle',
    method: 'post',
    data: data
  })
}

export function updateCarVehicle(data) {
  return request({
    url: '/dist-admin/car-model/vehicle',
    method: 'put',
    data: data
  })
}

export function removeCarVehicle(ids) {
  return request({
    url: '/dist-admin/car-model/vehicle/' + ids,
    method: 'delete'
  })
}

export function listCarSalePackages(variantId) {
  return request({ url: '/dist-admin/car-model/variant/' + variantId + '/package/list', method: 'get' })
}

export function addCarSalePackage(data) {
  return request({ url: '/dist-admin/car-model/package', method: 'post', data: data })
}

export function updateCarSalePackage(data) {
  return request({ url: '/dist-admin/car-model/package', method: 'put', data: data })
}

export function removeCarSalePackage(ids) {
  return request({ url: '/dist-admin/car-model/package/' + ids, method: 'delete' })
}
