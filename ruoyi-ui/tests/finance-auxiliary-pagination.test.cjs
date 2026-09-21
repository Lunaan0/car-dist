const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const financeCenter = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/financeCenter/index.vue'),
  'utf8'
)
const financeApi = fs.readFileSync(
  path.resolve(__dirname, '../src/api/dist/financeCenter.js'),
  'utf8'
)
const controller = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/server/controller/backend/finance/DistFinanceCenterController.java'),
  'utf8'
)
const organizationService = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/StoreOrganizationService.java'),
  'utf8'
)
const complianceService = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/FinanceComplianceService.java'),
  'utf8'
)

test('历史月度批次和门店组织使用服务端分页', () => {
  assert.match(
    financeCenter,
    /<el-tab-pane label="历史月度批次"[\s\S]*?<pagination v-show="dividendTotal > 0" :total="dividendTotal" :page\.sync="dividendQuery\.pageNum" :limit\.sync="dividendQuery\.pageSize" @pagination="loadDividendBatches" \/>/
  )
  assert.match(
    financeCenter,
    /<el-tab-pane label="门店组织"[\s\S]*?<pagination v-show="storeOrganizationTotal > 0" :total="storeOrganizationTotal" :page\.sync="storeOrganizationQuery\.pageNum" :limit\.sync="storeOrganizationQuery\.pageSize" @pagination="loadStoreOrganizations" \/>/
  )
  assert.match(financeCenter, /dividendTotal: 0, dividendQuery: \{ pageNum: 1, pageSize: 20 \}/)
  assert.match(financeCenter, /storeOrganizationTotal: 0, storeOrganizationQuery: \{ pageNum: 1, pageSize: 20 \}/)
  assert.match(financeCenter, /loadDividendBatches\(\) \{[\s\S]*?listDividendBatches\(this\.dividendQuery\)[\s\S]*?this\.dividendTotal = Number\(page\.total \|\| 0\)/)
  assert.match(financeCenter, /loadStoreOrganizations\(\) \{[\s\S]*?listStoreOrganizations\(this\.storeOrganizationQuery\)[\s\S]*?this\.storeOrganizationTotal = Number\(page\.total \|\| 0\)/)
  assert.doesNotMatch(financeCenter, /listDividendBatches\(\{ pageNum: 1, pageSize: 100 \}\)/)
  assert.doesNotMatch(financeCenter, /listStoreOrganizations\(\)/)
  assert.match(financeApi, /listStoreOrganizations = \(params\) => request\(\{[\s\S]*?method: 'post',[\s\S]*?params \}\)/)
  assert.match(financeApi, /listStoreOrganizationOptions = \(\) => request\(\{[\s\S]*?\/store-organization\/options[\s\S]*?method: 'get'/)
  assert.match(financeCenter, /v-for="item in storeOrganizationOptions"[\s\S]*?:value="item\.id"/)
})

test('门店组织接口按页查询并保持人员组装范围', () => {
  assert.match(controller, /public Result<IPage<StoreOrganizationVO>> listStoreOrganization\([\s\S]*?Integer pageNum,[\s\S]*?Integer pageSize[\s\S]*?storeOrganizationService\.listOrganizations\(pageNum, pageSize\)/)
  assert.match(controller, /@GetMapping\("\/store-organization\/options"\)[\s\S]*?Result<List<DistStoreOptionVO>> listStoreOrganizationOptions\([\s\S]*?storeOrganizationService\.listOrganizationOptions\(\)/)
  assert.match(organizationService, /public IPage<StoreOrganizationVO> listOrganizations\(Integer pageNum, Integer pageSize\)/)
  assert.match(organizationService, /PageUtils\.normalizePageNum\(pageNum\)/)
  assert.match(organizationService, /PageUtils\.normalizePageSize\(pageSize, 20, 100\)/)
  assert.match(organizationService, /storeService\.page\(new Page<>\(currentPage, currentSize\), storeQuery\)/)
  assert.match(organizationService, /\.in\(DistStoreEmployment::getStoreId, pageStoreIds\)/)
  assert.match(organizationService, /return storePage\.convert\(store -> toOrganization\(store, employmentByStore\.get\(store\.getId\(\)\), users\)\)/)
})

test('历史月度批次后端保留分页查询', () => {
  assert.match(complianceService, /public IPage<DividendBatchVO> listDividendBatches\(Integer pageNum, Integer pageSize\)/)
  assert.match(complianceService, /dividendBatchMapper\.selectPage\(new Page<>\(PageUtils\.normalizePageNum\(pageNum\)/)
})

console.log('finance auxiliary pagination contract passed')
