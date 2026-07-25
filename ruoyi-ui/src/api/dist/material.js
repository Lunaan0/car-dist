import request, { download } from '@/utils/request'

export function listMaterial(query) {
  return request({
    url: '/dist-material/list',
    method: 'get',
    params: query
  })
}

export function getMaterial(id) {
  return request({
    url: '/dist-material/' + id,
    method: 'get'
  })
}

// 素材表保存 OSS 稳定地址；页面回显前获取短时签名读取地址，避免浏览器直接访问对象失败。
export function getMaterialMediaPreviewUrl(objectUrl) {
  return request({
    url: '/dist-material/media-preview-url',
    method: 'get',
    params: { objectUrl }
  })
}

export function getMaterialFormOptions() {
  return request({
    url: '/dist-material/form-options',
    method: 'get'
  })
}

export function addMaterial(data) {
  return request({
    url: '/dist-material',
    method: 'post',
    data
  })
}

export function updateMaterial(data) {
  return request({
    url: '/dist-material',
    method: 'put',
    data
  })
}

// 素材保存后由后台异步解析 JavaCV 元数据，避免视频解析阻塞保存请求。
export function uploadMaterialMedia(data) {
  return request({
    url: '/dist-material/upload',
    method: 'post',
    data,
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  })
}

export function removeMaterial(ids) {
  return request({
    url: '/dist-material/' + ids,
    method: 'delete'
  })
}

export function exportMaterial(query) {
  return download('/dist-material/export', query || {}, `dist_material_${new Date().getTime()}.xlsx`)
}

export function auditMaterial(data) {
  return request({
    url: '/dist-material/audit',
    method: 'post',
    data
  })
}

export function publishMaterial(data) {
  return request({
    url: '/dist-material/publish',
    method: 'post',
    data
  })
}

export function offlineMaterial(data) {
  return request({
    url: '/dist-material/offline',
    method: 'post',
    data
  })
}
