const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const page = fs.readFileSync(path.resolve(__dirname, '../src/views/dist/user/index.vue'), 'utf8')
const api = fs.readFileSync(path.resolve(__dirname, '../src/api/map.js'), 'utf8')
const service = fs.readFileSync(path.resolve(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/backend/service/StoreReferralService.java'), 'utf8')

test('新增门店地址使用省市区级联和详细地址字段', () => {
  assert.match(page, /el-cascader[\s\S]*form\.storeRegion/)
  assert.match(page, /placeholder="请先选择省、市（区县可选）"/)
  assert.match(page, /form\.storeLocationDetail/)
  assert.match(page, /prop="storeRegion"/)
  assert.match(page, /请选择省份和城市/)
  assert.match(page, /请输入详细门店地址/)
})

test('完整地址拼接并提交兼容行政区字段', () => {
  assert.match(page, /storeFullAddress\(\)/)
  assert.match(page, /names\.filter\(\(name, index\) => index === 0 \|\| name !== names\[index - 1\]\)/)
  assert.match(page, /payload\.storeLocation = this\.storeFullAddress/)
  assert.match(page, /payload\.provinceName = this\.form\.provinceName/)
  assert.match(page, /payload\.cityName = this\.form\.cityName/)
  assert.match(page, /payload\.districtName = this\.form\.districtName/)
  assert.match(page, /payload\.provinceCode = this\.form\.provinceCode/)
  assert.match(page, /payload\.cityCode = this\.form\.cityCode/)
  assert.match(page, /payload\.districtCode = this\.form\.districtCode/)
})

test('地图定位通过后端高德代理且失败不阻断保存', () => {
  assert.match(api, /url: '\/app\/map\/gaode\/geo'/)
  assert.match(api, /headers:\s*\{\s*isToken:\s*false\s*\}/)
  assert.match(page, /geocodeAddress\(address, this\.form\.cityName\)/)
  assert.match(page, /地图服务暂时不可用，请稍后重试/)
  assert.match(page, /解析失败不影响保存/)
  assert.match(page, /在地图中查看/)
})

test('后端校验行政区字段顺序并保留旧客户端兼容', () => {
  assert.match(service, /旧客户端只提交完整地址时继续兼容/)
  assert.match(service, /门店行政区域填写不完整，请按省、市、区县顺序选择/)
  assert.match(service, /provinceName = firstText\(provinceName/)
  assert.match(service, /REGION_CODE_PATTERN/)
  assert.match(service, /门店行政区编码归属关系不正确/)
})

test('地图解析回填级联编码并保留定位结果', () => {
  assert.match(page, /findStoreRegionPath\(result\.province, result\.city, result\.district\)/)
  assert.match(page, /handleStoreRegionChange\(correctedPath, false\)/)
  assert.match(page, /correctedPath\.length === 3/)
})

test('地址校验提示不会覆盖地图定位区域', () => {
  assert.match(page, /\.store-address-detail \{[\s\S]*margin-bottom: 22px;/)
  assert.match(page, /\.store-map-panel \{[\s\S]*margin: 0 0 12px 100px;/)
})

console.log('dist user store address contract passed')
