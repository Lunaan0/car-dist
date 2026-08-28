import request from '@/utils/request'

/** 查询已停止自动重试的业务事件死信。 */
export function listBusinessOutboxDeadLetters(query) {
  return request({ url: '/system/business-outbox/dead-letters', method: 'get', params: query })
}

/** 将人工核对后的死信事件放回待投递队列。 */
export function retryBusinessOutboxDeadLetter(id) {
  return request({ url: `/system/business-outbox/dead-letters/${id}/retry`, method: 'put' })
}

export function listBusinessConsumeDeadLetters(query) {
  return request({ url: '/system/business-outbox/consume-dead-letters', method: 'get', params: query })
}

export function retryBusinessConsumeDeadLetter(id) {
  return request({ url: `/system/business-outbox/consume-dead-letters/${id}/retry`, method: 'put' })
}

/** 查询同一事件在各责任域消费者的处理、重试和目标队列状态。 */
export function getBusinessEventConsumerStatuses(eventId, query) {
  return request({ url: `/system/business-outbox/events/${eventId}/consumers`, method: 'get', params: query })
}

/** 以聚合序号创建同一聚合所有消费者死信的可靠重试请求。 */
export function retryBusinessAggregateConsumerDeadLetters(aggregateType, aggregateId) {
  return request({
    url: `/system/business-outbox/aggregates/${aggregateType}/${aggregateId}/consume-dead-letters/retry`,
    method: 'put'
  })
}

export function listBusinessMalformedMessages(query) {
  return request({ url: '/system/business-outbox/malformed-messages', method: 'get', params: query })
}
