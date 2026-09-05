const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const page = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/store/index.vue'),
  'utf8'
)
const service = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/impl/DistStoreServiceImpl.java'),
  'utf8'
)
const dto = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/entity/dto/DistStoreContractProofUpdateDTO.java'),
  'utf8'
)
const storeApi = fs.readFileSync(
  path.resolve(__dirname, '../src/api/dist/store.js'),
  'utf8'
)
const controller = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/controller/DistStoreController.java'),
  'utf8'
)
const storeMapper = fs.readFileSync(
  path.resolve(__dirname, '../../ruoyi-admin/src/main/resources/mapper/DistStoreMapper.xml'),
  'utf8'
)

test('签约证明支持多次追加并限制最多十个文件', () => {
  assert.match(page, /<file-upload[\s\S]*:limit="10"/)
  assert.match(page, /contractProofFiles\(scope\.row\.contractUrl\)/)
  assert.match(page, /contractProofFiles\(detail\.contractUrl\)/)
  assert.match(page, /contract-proof-upload >>> \.upload-file-list/)
})

test('门店详情按信息域分开展示且保留完整字段', () => {
  assert.match(page, />(基础信息|合同信息|签约证明|运营信息)</)
  assert.match(page, /label="门店名称"/)
  assert.match(page, /label="门店管理员 ID"/)
  assert.match(page, /label="门店地址"/)
  assert.match(page, /label="合同状态"/)
  assert.match(page, /label="合同编号"/)
  assert.match(page, /label="签约时间"/)
  assert.match(page, /label="门店状态"/)
  assert.match(page, /label="备注"/)
})

test('签约证明逐条展示名称、类型和查看入口，并提供空状态', () => {
  assert.match(page, /class="contract-proof-item"/)
  assert.match(page, /contractProofFileType\(file\.name \|\| file\.url\)/)
  assert.match(page, />查看<\/el-link>/)
  assert.match(page, />暂无签约证明<\/div>/)
  assert.match(page, /contract-proof-summary/)
  assert.match(page, /{{ contractProofFiles\(scope\.row\.contractUrl\)\.length }} 份/)
})

test('详情弹窗具备窄屏适配和滚动容器', () => {
  assert.match(page, /custom-class="store-detail-dialog"/)
  assert.match(page, /class="store-detail-body"/)
  assert.match(page, /max-height: min\(68vh, 640px\)/)
  assert.match(page, /width: calc\(100vw - 32px\) !important/)
})

test('后端兼容逗号分隔地址并再次校验附件数量', () => {
  assert.match(service, /normalizeContractProofUrls\(dto\.getContractUrl\(\)\)/)
  assert.match(service, /MAX_CONTRACT_PROOF_FILES = 10/)
  assert.match(service, /签约证明最多上传/)
  assert.match(service, /new LinkedHashSet<>\(\)/)
  assert.match(dto, /@Size\(max = 2000/)
})

test('待审核门店提供受权限保护的审核入口和版本化请求', () => {
  assert.match(page, /pendingCount/)
  assert.match(page, /filterPending\(\)/)
  assert.match(page, /v-hasPermi="\['dist:store:audit'\]"/)
  assert.match(page, /auditDistStore\(/)
  assert.match(page, /proofVersion: this\.auditForm\.row\.contractProofVersion/)
  assert.match(page, /请填写驳回原因/)
  assert.match(page, /canUpdateProof\(scope\.row\)/)
})

test('审核入口仅面向待审核证明，已签约或取消的证明不可再修改', () => {
  assert.match(page, /v-if="canAudit\(scope\.row\)"/)
  assert.match(page, /status === 'pending_sign' && this\.contractProofFiles\(row && row\.contractUrl\)\.length > 0/)
  assert.match(page, /!\['signed', 'cancelled'\]\.includes\(String\(row\.contractStatus \|\| ''\)\.toLowerCase\(\)\)/)
  assert.match(page, /result === 'rejected' && !this\.auditForm\.remark/)
  assert.match(page, /确认\$\{actionText\}该门店的签约证明吗？/)
})

test('待审核筛选会兼容历史待签署证明记录', () => {
  assert.match(storeMapper, /contractStatus == 'pending'/)
  assert.match(storeMapper, /s\.contract_status = 'pending_sign'/)
  assert.match(storeMapper, /s\.contract_url IS NOT NULL/)
  assert.match(page, /contractStatus: 'pending'/)
})

test('已签约门店详情支持续传证明且不重新审核', () => {
  assert.match(page, /签约证明[\s\S]*canAppendProof\(detail\)[\s\S]*续传证明/)
  assert.match(page, /appendDistStoreContractProof\(/)
  assert.match(page, /续传证明已保存，无需重新审核/)
  assert.match(storeApi, /\/dist-store\/'.*contract-proof\/append/)
  assert.match(controller, /@PutMapping\("\/\{id\}\/contract-proof\/append"\)/)
  assert.match(service, /仅已签约门店支持续传证明/)
  assert.match(service, /getContractStatus\(\)\)/)
})

test('门店列表查询不会被写操作防重复提交规则误拦截', () => {
  assert.match(storeApi, /url: '\/dist-store\/list',[\s\S]*headers: \{ repeatSubmit: false \}/)
})

test('门店管理展示推广人和冻结的来源门店信息', () => {
  assert.match(page, /label="推广来源"/)
  assert.match(page, /scope\.row\.referrerName/)
  assert.match(page, /scope\.row\.referrerStoreName/)
  assert.match(page, />推广来源<\/h3>/)
  assert.match(page, /formatReferrerRole/)
  assert.match(storeMapper, /referrer_name/)
  assert.match(storeMapper, /referrer_store_name/)
  assert.match(storeMapper, /frozen_referrer_store/)
})

console.log('dist store contract proof upload contract passed')
