const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const assert = require('node:assert/strict')
const vm = require('node:vm')

const displayModulePath = path.join(__dirname, '../src/utils/businessNotificationDisplay.js')
const displayModuleSource = fs.readFileSync(displayModulePath, 'utf8')
  .replace(/\bexport\s+/g, '')
  + '\n;globalThis.__notificationDisplay = {'
  + ' localizeBusinessNotificationText, toBusinessNotificationDisplayRow,'
  + ' buildBusinessNotificationTechnicalDetails };'

const context = { globalThis: {} }
vm.runInNewContext(displayModuleSource, context, { filename: displayModulePath })

const {
  localizeBusinessNotificationText,
  toBusinessNotificationDisplayRow,
  buildBusinessNotificationTechnicalDetails
} = context.globalThis.__notificationDisplay

test('车辆保养死信通知转换为自然中文并保留原始技术编码', () => {
  const source = '系统任务 VEHICLE_MAINTENANCE_NOTIFICATION 执行失败：'
    + '未找到通知场景配置: vehicle_maintenance_due，请及时核查处理。'
  const result = localizeBusinessNotificationText(source)

  assert.equal(
    result.displayText,
    '系统任务“车辆保养提醒通知”执行失败：未找到“车辆保养提醒”通知场景配置，请及时核查处理。'
  )
  assert.deepEqual(
    Array.from(result.matchedCodes, item => item.code),
    ['VEHICLE_MAINTENANCE_NOTIFICATION', 'vehicle_maintenance_due']
  )
  assert.deepEqual(Array.from(result.unknownCodes), [])
})

test('重复编码只记录一次，未知编码保留原文', () => {
  const result = localizeBusinessNotificationText(
    'VEHICLE_MAINTENANCE_NOTIFICATION 重试 VEHICLE_MAINTENANCE_NOTIFICATION，失败于 UNKNOWN_TASK_CODE。'
  )

  assert.equal(result.displayText, '车辆保养提醒通知 重试 车辆保养提醒通知，失败于 UNKNOWN_TASK_CODE。')
  assert.deepEqual(Array.from(result.matchedCodes, item => item.code), ['VEHICLE_MAINTENANCE_NOTIFICATION'])
  assert.deepEqual(Array.from(result.unknownCodes), ['UNKNOWN_TASK_CODE'])
})

test('空值和普通业务数据不被改写', () => {
  assert.equal(localizeBusinessNotificationText(null).displayText, '')

  const source = '订单号 DD20260818000005，客户李四，金额 71.95 元。'
  assert.equal(localizeBusinessNotificationText(source).displayText, source)
})

test('已知业务类型别名参与正文中文化', () => {
  const result = localizeBusinessNotificationText('失败业务类型：system_exception。')

  assert.equal(result.displayText, '失败业务类型：系统异常。')
  assert.deepEqual(Array.from(result.unknownCodes), [])
})

test('列表展示模型不覆盖接口原始字段并生成技术详情', () => {
  const row = toBusinessNotificationDisplayRow({
    noticeTitle: '系统异常待处理',
    noticeContent: '系统任务 VEHICLE_MAINTENANCE_NOTIFICATION 执行失败：未找到通知场景配置: vehicle_maintenance_due。',
    sceneCode: 'exception',
    eventCode: 'exception.outbox-dead-letter',
    businessType: 'exception',
    eventOutId: 'outbox-dead-letter:129'
  })

  assert.equal(row.noticeContent.includes('VEHICLE_MAINTENANCE_NOTIFICATION'), true)
  assert.equal(row.displayNoticeContent.includes('车辆保养提醒通知'), true)
  assert.equal(row.displayNoticeContent.includes('VEHICLE_MAINTENANCE_NOTIFICATION'), false)

  const details = buildBusinessNotificationTechnicalDetails(row)
  assert.equal(details.some(item => item.label === '任务编码' && item.value === 'VEHICLE_MAINTENANCE_NOTIFICATION'), true)
  assert.equal(details.some(item => item.label === '场景编码' && item.value.includes('vehicle_maintenance_due')), true)
  assert.equal(details.some(item => item.label === '业务事件键' && item.value === 'outbox-dead-letter:129'), true)
})

test('通知中心列表和详情复用展示模型且技术详情默认收起', () => {
  const page = fs.readFileSync(
    path.join(__dirname, '../src/views/system/businessNotification/index.vue'),
    'utf8'
  )

  assert.match(page, /prop="displayNoticeTitle"/)
  assert.match(page, /prop="displayNoticeContent"/)
  assert.match(page, /toBusinessNotificationDisplayRow/)
  assert.match(page, /buildBusinessNotificationTechnicalDetails/)
  assert.match(page, /<el-collapse/)
  assert.match(page, /v-model="detailTechnicalPanels"/)
  assert.match(page, /detailTechnicalPanels:\s*\[\]/)
  assert.doesNotMatch(page, /dangerouslyUseHTMLString|v-html/)
})
