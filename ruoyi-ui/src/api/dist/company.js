import request from '@/utils/request'

export function listDistCompany(query) {
  return request({ url: '/dist-company/list', method: 'get', params: query })
}

export function getDistCompany(id) {
  return request({ url: '/dist-company/' + id, method: 'get' })
}

export function listDistCompanyOptions(companyType) {
  return request({ url: '/dist-company/options', method: 'get', params: { companyType } })
}

export function addDistCompany(data) {
  return request({ url: '/dist-company', method: 'post', data })
}

export function updateDistCompany(data) {
  return request({ url: '/dist-company', method: 'put', data })
}

export function deleteDistCompany(id) {
  return request({ url: '/dist-company/' + id, method: 'delete' })
}

export function uploadDistCompanyFile(id, fileType, file) {
  const data = new FormData()
  data.append('file', file)
  return request({
    url: `/dist-company/${id}/file/${fileType}`,
    method: 'post',
    data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function verifyDistCompanyTencent(id) {
  return request({ url: `/dist-company/${id}/tencent-verify`, method: 'post' })
}

export function listDistContractTemplates(params) {
  return request({ url: '/dist-company/template/list', method: 'get', params })
}

export function updateDistContractTemplate(data) {
  return request({ url: '/dist-company/template', method: 'put', data })
}

export function deleteDistContractTemplate(id) {
  return request({ url: '/dist-company/template/' + id, method: 'delete' })
}
