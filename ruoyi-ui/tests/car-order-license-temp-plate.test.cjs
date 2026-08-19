const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const assert = require('node:assert/strict')
const vm = require('node:vm')

const flowPath = path.join(__dirname, '../src/views/dist/carOrderLicense/licenseFlow.js')
const flowSource = fs.readFileSync(flowPath, 'utf8')
  .replace(/\bexport\s+/g, '')
  + '\n;globalThis.__licenseFlow = { canRegisterAcceptance, acceptanceGuidance, tempPlateGuidance };'
const context = { globalThis: {} }
vm.runInNewContext(flowSource, context, { filename: flowPath })

const { canRegisterAcceptance, acceptanceGuidance, tempPlateGuidance } = context.globalThis.__licenseFlow

test('资料已通过但临牌未放行时引导到临牌办理', () => {
  const detail = { licenseStatus: 'MATERIAL_REVIEW', materialStatus: 'APPROVED', deliveredTime: null }
  assert.equal(canRegisterAcceptance(detail), false)
  assert.equal(acceptanceGuidance(detail).targetTab, 'tempPlate')
  assert.match(tempPlateGuidance(detail).message, /上传凭证/)
})

test('临牌已放行但尚未交付时引导到购车订单', () => {
  const detail = {
    licenseStatus: 'TEMP_PLATE_COMPLETED',
    materialStatus: 'APPROVED',
    tempPlateReviewStatus: 'APPROVED',
    deliveredTime: null
  }
  assert.equal(canRegisterAcceptance(detail), false)
  assert.equal(acceptanceGuidance(detail).targetRoute, 'order')
  assert.match(tempPlateGuidance(detail).message, /确认正式交付/)
})

test('资料、临牌和正式交付全部完成后允许登记受理', () => {
  const detail = {
    licenseStatus: 'TEMP_PLATE_COMPLETED',
    materialStatus: 'APPROVED',
    tempPlateReviewStatus: 'APPROVED',
    deliveredTime: '2026-08-19 18:00:00'
  }
  assert.equal(canRegisterAcceptance(detail), true)
  assert.match(acceptanceGuidance(detail).message, /可以登记/)
})

test('管理端、上传分类和详情查询完整接入临牌交付流程', () => {
  const page = fs.readFileSync(path.join(__dirname, '../src/views/dist/carOrderLicense/index.vue'), 'utf8')
  const api = fs.readFileSync(path.join(__dirname, '../src/api/dist/carOrderLicense.js'), 'utf8')
  const storageController = fs.readFileSync(path.join(__dirname, '../../ruoyi-admin/src/main/java/com/ruoyi/extend/controller/DistLicenseObjectStorageController.java'), 'utf8')
  const mapper = fs.readFileSync(path.join(__dirname, '../../ruoyi-admin/src/main/resources/mapper/CarOrderLicenseMapper.xml'), 'utf8')

  assert.match(page, /label="临牌与交付"/)
  assert.match(page, /saveCarOrderLicenseTempPlate\(this\.tempPlateForm\)/)
  assert.match(page, /reviewCarOrderLicenseTempPlate/)
  assert.match(page, /forceCarOrderLicenseDelivery/)
  assert.match(api, /\/temp-plate-review/)
  assert.match(storageController, /"temp-plate"\.equals\(category\)/)
  assert.match(mapper, /orders\.delivered_time/)
})
