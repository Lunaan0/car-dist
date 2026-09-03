const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const service = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/impl/DistFinanceCenterServiceImpl.java'),
  'utf8'
)
const storePage = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/store/index.vue'),
  'utf8'
)

test('门店推荐来源进入门店详情并保留推荐记录参数', () => {
  assert.match(service, /setSourceRoute\(result, "DistStoreAdmin", query\)/)
  assert.match(service, /query\.put\("storeId", promotedStoreId\)/)
  assert.match(service, /query\.put\("referralRecordId", referral\.getId\(\)\)/)
  assert.match(service, /if \(promotedStoreId != null && actualStoreName != null\)/)
})

test('门店页从路由读取 storeId 并自动打开详情，异常可控', () => {
  assert.match(storePage, /this\.openStoreFromRoute\(\)/)
  assert.match(storePage, /const storeId = Number\(this\.\$route\.query\.storeId\)/)
  assert.match(storePage, /getDistStore\(storeId\)\.then\(/)
  assert.match(storePage, /业务记录门店不存在或无权限查看/)
})

console.log('finance source route contract passed')
