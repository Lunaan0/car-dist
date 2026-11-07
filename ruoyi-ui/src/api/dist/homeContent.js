import request from '@/utils/request'

export const listHomeContent = query => request({ url: '/dist-home-content/list', method: 'get', params: query })
export const getHomeContent = id => request({ url: `/dist-home-content/${id}`, method: 'get' })
export const addHomeContent = data => request({ url: '/dist-home-content', method: 'post', data })
export const updateHomeContent = data => request({ url: '/dist-home-content', method: 'put', data })
export const removeHomeContent = ids => request({ url: `/dist-home-content/${ids}`, method: 'delete' })
export const getHomeFixedImages = () => request({ url: '/dist-home-content/fixed-images', method: 'get' })
export const updateHomeFixedImage = (slot, objectKey) => request({ url: `/dist-home-content/fixed-images/${slot}`, method: 'put', data: { objectKey } })

/** 上传文件到 OSS；保存时仅提交返回的 objectKey，accessUrl 只用于当前页面预览。 */
export const uploadHomeContentMedia = (file, fileType) => {
  const data = new FormData()
  data.append('file', file)
  data.append('fileType', fileType)
  return request({
    url: '/dist-home-content/upload',
    method: 'post',
    data,
    // 视频文件在弱网环境下上传耗时可能明显超过全局接口的 10 秒超时，仅放宽此上传请求。
    timeout: 10 * 60 * 1000,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}
