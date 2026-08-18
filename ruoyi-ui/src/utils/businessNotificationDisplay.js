export const BUSINESS_NOTIFICATION_SCENE_OPTIONS = [
  { value: 'order', label: '订单' },
  { value: 'order_department_task', label: '订单部门待办' },
  { value: 'lead', label: '销售线索' },
  { value: 'after_sale', label: '售后服务' },
  { value: 'insurance_renewal', label: '续保提醒' },
  { value: 'withdrawal', label: '提现' },
  { value: 'commission', label: '佣金结算' },
  { value: 'performance', label: '业绩' },
  { value: 'benefit', label: '权益' },
  { value: 'system_announcement', label: '系统公告' },
  { value: 'exception', label: '系统异常' }
]

// 业务类型目前与通知场景使用同一组原始编码，但分别导出，避免以后两者演进时互相牵制。
export const BUSINESS_NOTIFICATION_TYPE_OPTIONS = BUSINESS_NOTIFICATION_SCENE_OPTIONS.map(item => ({ ...item }))

export const BUSINESS_NOTIFICATION_PRIORITY_OPTIONS = [
  { value: 'normal', label: '普通' },
  { value: 'high', label: '高' },
  { value: 'urgent', label: '紧急' }
]

export const BUSINESS_NOTIFICATION_READ_STATUS_OPTIONS = [
  { value: 'unread', label: '未读' },
  { value: 'read', label: '已读' }
]

export const BUSINESS_NOTIFICATION_PROCESS_STATUS_OPTIONS = [
  { value: 'pending', label: '待处理' },
  { value: 'processing', label: '处理中' },
  { value: 'completed', label: '已完成' },
  { value: 'closed', label: '已关闭' },
  { value: 'expired', label: '已过期' }
]

export function resolveBusinessNotificationLabel(options, value) {
  if (value === null || value === undefined || value === '') return '-'
  const matched = options.find(item => item.value === value)
  return matched ? matched.label : `未配置（${value}）`
}
