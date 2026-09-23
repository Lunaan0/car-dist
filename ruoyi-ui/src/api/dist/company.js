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

export function verifyDistCompanyQizong(id) {
  return request({ url: `/dist-company/${id}/qizong-verify`, method: 'post' })
}

export function listDistCompanyQizongValidations(id) {
  return request({ url: `/dist-company/${id}/qizong-validations`, method: 'get' })
}

/** 调用企宗 DescribeTemplates，返回模板、签署角色及可填写控件。 */
export function listRemoteQizongTemplates(companyId, params) {
  return request({ url: `/dist-company/${companyId}/qizong-templates`, method: 'get', params })
}

export function verifyDistCompanyQizongTemplate(id, templateId) {
  return request({ url: `/dist-company/${id}/qizong-verify/template/${templateId}`, method: 'post' })
}

export function listDistContractTemplates(params) {
  return request({ url: '/dist-company/template/list', method: 'get', params })
}

export function listDistContractTemplateFieldSources(id) {
  return request({ url: `/dist-company/template/${id}/field-sources`, method: 'get' })
}

export function updateDistContractTemplate(data) {
  return request({ url: '/dist-company/template', method: 'put', data })
}

export function deleteDistContractTemplate(id) {
  return request({ url: '/dist-company/template/' + id, method: 'delete' })
}

export function listContractTemplateFixedValues(templateKey) {
  return request({ url: '/dist-company/template-fixed-values/list', method: 'get', params: { templateKey } })
}

export function addContractTemplateFixedValue(data) {
  return request({ url: '/dist-company/template-fixed-values', method: 'post', data })
}

export function updateContractTemplateFixedValue(data) {
  return request({ url: '/dist-company/template-fixed-values', method: 'put', data })
}

export function deleteContractTemplateFixedValue(id) {
  return request({ url: `/dist-company/template-fixed-values/${id}`, method: 'delete' })
}

export function listContractTemplateDateRules(templateKey) {
  return request({ url: '/dist-company/template-date-rules/list', method: 'get', params: { templateKey } })
}

export function addContractTemplateDateRule(data) {
  return request({ url: '/dist-company/template-date-rules', method: 'post', data })
}

export function updateContractTemplateDateRule(data) {
  return request({ url: '/dist-company/template-date-rules', method: 'put', data })
}

export function deleteContractTemplateDateRule(id) {
  return request({ url: `/dist-company/template-date-rules/${id}`, method: 'delete' })
}
