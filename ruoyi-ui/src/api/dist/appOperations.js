import request from '@/utils/request'

export const getAppConfig = () => request({ url: '/dist-app-operations/config', method: 'get' })
export const saveAppConfig = data => request({ url: '/dist-app-operations/config', method: 'put', data })
export const listAppVersions = params => request({ url: '/dist-app-operations/versions', method: 'get', params })
export const saveAppVersion = data => request({ url: '/dist-app-operations/versions', method: 'post', data })
export function uploadAppPackage(file) {
  const data = new FormData(); data.append('file', file)
  // 让浏览器为 FormData 自动添加带 boundary 的 multipart Content-Type。
  return request({ url: '/dist-app-operations/versions/upload', method: 'post', data, timeout: 10 * 60 * 1000 })
}
export const listAppFeedback = params => request({ url: '/dist-app-operations/feedback', method: 'get', params })
export const getAppFeedback = id => request({ url: `/dist-app-operations/feedback/${id}`, method: 'get' })
export const handleAppFeedback = (id, data) => request({ url: `/dist-app-operations/feedback/${id}/handle`, method: 'put', data })
