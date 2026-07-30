import request from '@/utils/request'

export const listWechatAdSlot = query => request({ url: '/dist-wechat-ad-slot/list', method: 'get', params: query })
export const getWechatAdSlot = id => request({ url: `/dist-wechat-ad-slot/${id}`, method: 'get' })
export const addWechatAdSlot = data => request({ url: '/dist-wechat-ad-slot', method: 'post', data })
export const updateWechatAdSlot = data => request({ url: '/dist-wechat-ad-slot', method: 'put', data })
export const removeWechatAdSlot = ids => request({ url: `/dist-wechat-ad-slot/${ids}`, method: 'delete' })
