import request from '@/utils/request'

const baseUrl = '/agent/system-prompt'

export const getCurrentPrompt = () => request({ url: `${baseUrl}/current`, method: 'get' })
export const listPromptVersions = params => request({ url: `${baseUrl}/versions`, method: 'get', params })
export const getPromptVersion = id => request({ url: `${baseUrl}/versions/${id}`, method: 'get' })
export const createPromptDraft = () => request({ url: `${baseUrl}/drafts`, method: 'post' })
export const updatePromptDraft = (id, data) => request({ url: `${baseUrl}/drafts/${id}`, method: 'put', data })
export const submitPromptVersion = id => request({ url: `${baseUrl}/versions/${id}/submit`, method: 'post' })
export const approvePromptVersion = (id, data) => request({ url: `${baseUrl}/versions/${id}/approve`, method: 'post', data })
export const rejectPromptVersion = (id, data) => request({ url: `${baseUrl}/versions/${id}/reject`, method: 'post', data })
export const rollbackPromptVersion = id => request({ url: `${baseUrl}/versions/${id}/rollback`, method: 'post' })
export const listPromptOperationLogs = params => request({ url: `${baseUrl}/operation-logs`, method: 'get', params })
