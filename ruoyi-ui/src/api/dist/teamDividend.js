import request from '@/utils/request'
const root = '/dist-finance-center/team-dividend'
export const teamPost = (path, data = {}) => request({ url: `${root}/${path}`, method: 'post', data })
export const teamGet = (path, params = {}) => request({ url: `${root}/${path}`, method: 'get', params })
