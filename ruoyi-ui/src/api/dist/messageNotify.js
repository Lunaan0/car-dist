import request from '@/utils/request'

export function getMessageNotifyConfig() {
  return request({
    url: '/dist/message-notify/config',
    method: 'get'
  })
}

export function updateMessageNotifyConfig(data) {
  return request({
    url: '/dist/message-notify/config',
    method: 'put',
    data: data
  })
}

export function testMessageNotifySms(data) {
  return request({
    url: '/dist/message-notify/test-sms',
    method: 'post',
    data: data
  })
}
