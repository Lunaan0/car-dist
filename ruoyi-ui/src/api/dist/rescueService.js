import request from '@/utils/request'

export function listRescueService(query) {
  return request({ url: '/rescue/service/list', method: 'get', params: query })
}

export function getRescueService(id) {
  return request({ url: '/rescue/service/' + id, method: 'get' })
}

export function listRescueSkillOptions() {
  return request({ url: '/rescue/service/skill-options', method: 'get' })
}

export function addRescueService(data) {
  return request({ url: '/rescue/service', method: 'post', data })
}

export function updateRescueService(data) {
  return request({ url: '/rescue/service', method: 'put', data })
}

export function removeRescueService(ids) {
  return request({ url: '/rescue/service/' + ids, method: 'delete' })
}
