import request from '@/utils/request'

const base = '/dist-finance-center/callbacks'
export const getCallbackSummary = () => request({ url: `${base}/summary`, method: 'get' })
export const listCallbackEvents = params => request({ url: `${base}/events`, method: 'get', params })
export const listCallbackReceipts = params => request({ url: `${base}/receipts`, method: 'get', params })
export const requeueCallbackEvent = id => request({ url: `${base}/events/${id}/requeue`, method: 'post' })
