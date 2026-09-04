const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const upgradePage = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/storeAgentUpgrade/index.vue'),
  'utf8'
)
const companyPage = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/company.vue'),
  'utf8'
)

test('新增匹配主体从已注册路由中兼容规范和历史路由名', () => {
  assert.match(upgradePage, /\['DistCompany', 'DistCompanyAdmin'\]\.find\(/)
  assert.match(upgradePage, /findAuthorizedRoute\(routes, name\)/)
  assert.match(upgradePage, /action: 'add-agent-company'/)
  assert.match(upgradePage, /applicationId: this\.approveRow\.id/)
  assert.match(upgradePage, /targetLevel: this\.approveRow\.targetLevel/)
})

test('主体保存返回审核页并校验申请上下文', () => {
  assert.match(companyPage, /query\.returnRoute && query\.returnRoute !== 'StoreAgentUpgrade'/)
  assert.match(companyPage, /this\.form\.companyType !== this\.applicationContext\.targetLevel/)
  assert.match(companyPage, /name: context\.returnRoute, query: \{ applicationId: context\.applicationId, companyId: savedId/)
  assert.match(companyPage, /allowUnboundParent: true/)
  assert.match(companyPage, /主体保存成功但未返回主体编号，请刷新后重试/)
})

test('返回审核申请时处理找不到和非待审核状态', () => {
  assert.match(upgradePage, /原门店升级申请未找到，可能已处理或当前账号无权查看/)
  assert.match(upgradePage, /该申请已不在待审核状态，请刷新申请列表确认最新状态/)
  assert.match(upgradePage, /this\.returnHandled = true/)
  assert.match(upgradePage, /query: \{\}/)
})

test('代理登录账号默认使用真实姓名且允许编辑', () => {
  assert.match(upgradePage, /defaultAgentUsername\(row\)/)
  assert.match(upgradePage, /String\(row\.applicantName \|\| ''\)\.trim\(\) \|\| `agent_\$\{row\.id\}`/)
  assert.match(upgradePage, /v-model\.trim="agentForm\.username"/)
  assert.match(upgradePage, /默认使用姓名/)
})

test('单个匹配主体自动带入代理账号创建流程', () => {
  assert.match(upgradePage, /this\.options\.companies\.length === 1/)
  assert.match(upgradePage, /this\.approveForm\.companyId = this\.options\.companies\[0\]\.id/)
  assert.match(upgradePage, /fallbackCompany = !this\.approveForm\.companyId/)
})

console.log('store agent upgrade company route contract passed')
