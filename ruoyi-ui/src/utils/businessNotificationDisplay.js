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
  { value: 'exception', label: '系统异常' },
  { value: 'maintenance_appointment_change', label: '维保预约改期' },
  { value: 'vehicle_maintenance_due', label: '车辆保养提醒' },
  { value: 'repayment_overdue', label: '月供逾期提醒' },
  { value: 'repayment_due_reminder', label: '月供到期提醒' }
]

// 后台通知当前以场景编码作为业务类型，筛选项保持唯一，避免相同中文名称对应多个不可区分的选项。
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

const SCENE_CODE_LABELS = Object.freeze(BUSINESS_NOTIFICATION_SCENE_OPTIONS.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {}))

const BUSINESS_TYPE_CODE_LABELS = Object.freeze({
  finance_withdrawal: '提现',
  trade_order: '订单',
  sales_lead: '销售线索',
  service_after_sale: '售后服务',
  insurance_policy: '保险',
  finance_commission: '佣金结算',
  performance_report: '业绩',
  system_notice: '系统公告',
  benefit_grant: '权益',
  system_exception: '系统异常',
  maintenance_appointment: '维保预约',
  repayment: '月供还款'
})

// 这些编码来自后端现有 Outbox 事件常量。这里只做完整编码的显式翻译，不按单词拆分猜测含义。
const TASK_CODE_LABELS = Object.freeze({
  BACKEND_SCENE_PUBLISH: '后台通知发布',
  BACKEND_SCENE_PROCESS: '后台通知处理',
  PERSONAL_SCENE_PUBLISH: '个人通知发布',
  INSURANCE_RENEWAL_DUE: '保险续保到期提醒',
  MAINTENANCE_APPOINTMENT_CHANGE_NOTIFICATION: '维保预约改期通知',
  REPAYMENT_OVERDUE_NOTIFICATION: '月供逾期通知',
  REPAYMENT_DUE_NOTIFICATION: '月供到期提醒通知',
  COMMISSION_SETTLEMENT_CONFIRMED: '佣金结算确认',
  COMMISSION_SETTLEMENT_PAID: '佣金结算付款完成',
  ORDER_PAID_NOTIFICATION: '订单付款通知',
  ORDER_CREATED_NOTIFICATION: '订单创建通知',
  ORDER_DEPOSIT_PAID_NOTIFICATION: '订单定金支付通知',
  ORDER_CONTRACT_SIGNED_NOTIFICATION: '购车合同签署通知',
  ORDER_VEHICLE_ALLOCATED_NOTIFICATION: '订单车辆分配通知',
  ORDER_READY_FOR_DELIVERY_NOTIFICATION: '订单待交付通知',
  ORDER_CANCELLED_NOTIFICATION: '订单取消通知',
  ORDER_DELIVERED_NOTIFICATION: '订单交付完成通知',
  LOAN_MATERIALS_SUBMITTED: '贷款资料提交',
  LOAN_FINANCE_APPROVED: '贷款审批通过',
  LOAN_FINANCE_REJECTED: '贷款审批驳回',
  LOAN_FINANCE_FUNDED: '贷款放款完成',
  PURCHASE_FEES_CONFIRMED: '购车费用确认',
  LEAD_NOTIFICATION: '销售线索通知',
  AFTER_SALE_NOTIFICATION: '售后服务通知',
  SERVICE_ORDER_NOTIFICATION: '服务订单通知',
  VEHICLE_MAINTENANCE_NOTIFICATION: '车辆保养提醒通知'
})

const IDENTIFIER_PATTERN = /\b(?:[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+|[a-z][a-z0-9]*(?:_[a-z0-9]+)+)\b/g

function addMatchedCode(result, code, label, type) {
  if (!result.some(item => item.code === code)) {
    result.push({ code, label, type })
  }
}

function escapeRegExp(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function replaceStandaloneCode(text, code, label) {
  // 点号和连字符也视为编码的一部分，避免把 exception.outbox-dead-letter 局部翻译成混合文本。
  const pattern = new RegExp(`(^|[^A-Za-z0-9_.-])${escapeRegExp(code)}(?=$|[^A-Za-z0-9_.-])`, 'g')
  return text.replace(pattern, (match, prefix) => `${prefix}${label}`)
}

export function localizeBusinessNotificationText(value) {
  const sourceText = value === null || value === undefined ? '' : String(value)
  const matchedCodes = []
  let displayText = sourceText

  displayText = displayText.replace(/系统任务\s+([A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+)\s+执行失败/g, (match, code) => {
    const label = TASK_CODE_LABELS[code]
    if (!label) return match
    addMatchedCode(matchedCodes, code, label, 'task')
    return `系统任务“${label}”执行失败`
  })

  displayText = displayText.replace(/未找到通知场景配置\s*[:：]\s*([a-z][a-z0-9]*(?:_[a-z0-9]+)+)/g, (match, code) => {
    const label = SCENE_CODE_LABELS[code]
    if (!label) return match
    addMatchedCode(matchedCodes, code, label, 'scene')
    return `未找到“${label}”通知场景配置`
  })

  Object.entries(TASK_CODE_LABELS).forEach(([code, label]) => {
    const nextText = replaceStandaloneCode(displayText, code, label)
    if (nextText !== displayText) {
      addMatchedCode(matchedCodes, code, label, 'task')
      displayText = nextText
    }
  })
  Object.entries(SCENE_CODE_LABELS).forEach(([code, label]) => {
    const nextText = replaceStandaloneCode(displayText, code, label)
    if (nextText !== displayText) {
      addMatchedCode(matchedCodes, code, label, 'scene')
      displayText = nextText
    }
  })
  Object.entries(BUSINESS_TYPE_CODE_LABELS).forEach(([code, label]) => {
    const nextText = replaceStandaloneCode(displayText, code, label)
    if (nextText !== displayText) {
      addMatchedCode(matchedCodes, code, label, 'businessType')
      displayText = nextText
    }
  })

  const unknownCodes = []
  for (const code of sourceText.match(IDENTIFIER_PATTERN) || []) {
    if (!TASK_CODE_LABELS[code] && !SCENE_CODE_LABELS[code]
      && !BUSINESS_TYPE_CODE_LABELS[code] && !unknownCodes.includes(code)) {
      unknownCodes.push(code)
    }
  }
  return { displayText, matchedCodes, unknownCodes }
}

function mergeUniqueCodes(...collections) {
  const result = []
  collections.flat().forEach(item => {
    if (!result.some(existing => existing.code === item.code)) result.push(item)
  })
  return result
}

function mergeUniqueValues(...collections) {
  const result = []
  collections.flat().filter(Boolean).forEach(value => {
    if (!result.includes(value)) result.push(value)
  })
  return result
}

export function toBusinessNotificationDisplayRow(row) {
  const source = row || {}
  const title = localizeBusinessNotificationText(source.noticeTitle)
  const content = localizeBusinessNotificationText(source.noticeContent)
  return {
    ...source,
    displayNoticeTitle: title.displayText,
    displayNoticeContent: content.displayText,
    technicalCodes: mergeUniqueCodes(title.matchedCodes, content.matchedCodes),
    unknownTechnicalCodes: mergeUniqueValues(title.unknownCodes, content.unknownCodes)
  }
}

export function buildBusinessNotificationTechnicalDetails(row) {
  if (!row) return []
  const details = []
  const translatedCodes = row.technicalCodes || []
  const taskCodes = translatedCodes.filter(item => item.type === 'task').map(item => item.code)
  const sceneCodes = mergeUniqueValues(
    [row.sceneCode],
    translatedCodes.filter(item => item.type === 'scene').map(item => item.code)
  )

  if (taskCodes.length) details.push({ label: '任务编码', value: taskCodes.join('、') })
  if (sceneCodes.length) details.push({ label: '场景编码', value: sceneCodes.join('、') })
  if (row.eventCode) details.push({ label: '事件编码', value: row.eventCode })
  const businessTypeCodes = mergeUniqueValues(
    [row.businessType],
    translatedCodes.filter(item => item.type === 'businessType').map(item => item.code)
  )
  if (businessTypeCodes.length) details.push({ label: '业务类型编码', value: businessTypeCodes.join('、') })
  if (row.eventOutId) details.push({ label: '业务事件键', value: row.eventOutId })
  if (row.unknownTechnicalCodes && row.unknownTechnicalCodes.length) {
    details.push({ label: '未识别编码', value: row.unknownTechnicalCodes.join('、') })
  }
  return details
}

export function resolveBusinessNotificationLabel(options, value) {
  if (value === null || value === undefined || value === '') return '-'
  const matched = options.find(item => item.value === value)
  return matched ? matched.label : `未配置（${value}）`
}

export function resolveBusinessNotificationTypeLabel(value) {
  if (value === null || value === undefined || value === '') return '-'
  const matched = BUSINESS_NOTIFICATION_TYPE_OPTIONS.find(item => item.value === value)
  return matched ? matched.label : BUSINESS_TYPE_CODE_LABELS[value] || `未配置（${value}）`
}
