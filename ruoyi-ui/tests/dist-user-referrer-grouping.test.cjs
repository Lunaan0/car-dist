const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const page = fs.readFileSync(
  path.resolve(__dirname, '../src/views/dist/user/index.vue'),
  'utf8'
)

test('推荐人使用固定身份分组并按业务员优先展示', () => {
  assert.match(page, /<el-option-group v-for="group in storeReferrerGroups"/)
  assert.match(
    page,
    /roleType: 'salesman',[\s\S]*roleType: 'store',[\s\S]*roleType: 'owner'/
  )
  assert.match(page, /filterStoreReferrerOptions\(query\)/)
  assert.match(page, /item\.realName,[\s\S]*item\.username,[\s\S]*item\.phone/)
  assert.match(page, /\.filter\(group => group\.options\.length > 0\)/)
})

test('推荐人下拉保留无数据、无匹配和滚动状态', () => {
  assert.match(page, /no-data-text="暂无可选推荐人"/)
  assert.match(page, /no-match-text="未找到匹配的推荐人"/)
  assert.match(page, /popper-class="referrer-select-popper"/)
  assert.match(page, /referrer-select-popper \.el-select-dropdown__wrap/)
})

test('门店账号在未配置区域代理时允许上级账号为空', () => {
  assert.match(page, /isUnassignedStore\(\) \{[\s\S]*!this\.form\.parentId/)
  assert.doesNotMatch(page, /暂无对应区域代理时可不选/)
  assert.match(page, /Number\(this\.form\.level\) === 6 \|\| this\.isUnassignedStore/)
})

test('提交门店账号时将可空主体 ID 规范为 null', () => {
  assert.match(page, /normalizeNullableId\(value\)/)
  assert.match(page, /companyId.*storeReferrerUserId.*sysUserId/)
  assert.match(page, /payload\.roleType === 'store' && !payload\.id[\s\S]*payload\.companyId = null/)
})

test('新增账号弹窗重置受控角色层级并关闭自动填充', () => {
  assert.match(page, /class="member-dialog-form" autocomplete="off"/)
  assert.match(page, /this\.form\.roleType = roleType === 'store' \? 'store' : 'salesman'/)
  assert.match(page, /this\.handleRoleTypeChange\(this\.form\.roleType\)/)
})

test('编辑组织档案时上级账号不作为必填项', () => {
  assert.match(page, /form\.id \? '编辑时可不绑定上级账号'/)
  assert.match(page, /if \(this\.form\.id\) \{[\s\S]*return callback\(\)/)
})

console.log('dist user referrer grouping contract passed')
