import request from '@/utils/request'

export function listAgentActivation(params) {
  return request({ url: '/dist-agent-activation/list', method: 'get', params })
}

export function startAgentActivation(userId) {
  return request({ url: `/dist-agent-activation/${userId}/start`, method: 'post' })
}

export function suspendAgentActivation(userId, reason) {
  return request({ url: `/dist-agent-activation/${userId}/suspend`, method: 'post', params: { reason } })
}
