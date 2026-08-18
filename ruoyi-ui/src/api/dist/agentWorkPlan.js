import request from '@/utils/request'

export const listAgentWorkPlans = params => request({ url: '/dist-agent-work-plan/list', method: 'get', params })
export const getAgentWorkPlan = id => request({ url: `/dist-agent-work-plan/${id}`, method: 'get' })
export const approveAgentWorkPlan = (id, data) => request({ url: `/dist-agent-work-plan/${id}/approve`, method: 'post', data })
export const rejectAgentWorkPlan = (id, data) => request({ url: `/dist-agent-work-plan/${id}/reject`, method: 'post', data })
export const getAgentWorkPlanPhotoUrl = (id, objectKey) => request({ url: `/dist-agent-work-plan/${id}/photo-url`, method: 'get', params: { objectKey } })
