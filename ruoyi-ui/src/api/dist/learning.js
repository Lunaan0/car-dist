import request from '@/utils/request'

// 学习分类（政策、售前、售后）
export const listLearningCategories = () => request({ url: '/dist-learning/categories', method: 'get' })
export const updateLearningCategory = data => request({ url: '/dist-learning/categories', method: 'put', data })

// 学习内容与版本管理
export const listLearningContents = query => request({ url: '/dist-learning/contents/list', method: 'get', params: query })
export const getLearningContent = id => request({ url: `/dist-learning/contents/${id}`, method: 'get' })
export const addLearningContent = data => request({ url: '/dist-learning/contents', method: 'post', data })
export const updateLearningContent = data => request({ url: '/dist-learning/contents', method: 'put', data })
export const removeLearningContent = ids => request({ url: `/dist-learning/contents/${ids}`, method: 'delete' })
export const publishLearningContent = id => request({ url: `/dist-learning/contents/${id}/publish`, method: 'post' })
export const offlineLearningContent = id => request({ url: `/dist-learning/contents/${id}/offline`, method: 'post' })
export const copyLearningPolicyVersion = id => request({ url: `/dist-learning/contents/${id}/copy-version`, method: 'post' })

/** 大文件上传延长超时；后端仅保存对象存储键及访问策略。 */
export const uploadLearningMedia = (file, fileType) => {
  const data = new FormData()
  data.append('file', file)
  data.append('fileType', fileType)
  return request({
    url: '/dist-learning/upload',
    method: 'post',
    data,
    timeout: 10 * 60 * 1000,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

