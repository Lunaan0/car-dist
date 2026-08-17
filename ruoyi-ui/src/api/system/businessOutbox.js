import request from '@/utils/request'

/** 查询已停止自动重试的业务事件死信。 */
export function listBusinessOutboxDeadLetters(query) {
  return request({ url: '/system/business-outbox/dead-letters', method: 'get', params: query })
}

/** 将人工核对后的死信事件放回待投递队列。 */
export function retryBusinessOutboxDeadLetter(id) {
  return request({ url: `/system/business-outbox/dead-letters/${id}/retry`, method: 'put' })
}
