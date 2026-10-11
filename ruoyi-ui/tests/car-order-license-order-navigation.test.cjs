const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const orderPage = fs.readFileSync(path.resolve(__dirname, '../src/views/dist/order/index.vue'), 'utf8')
const licensePage = fs.readFileSync(path.resolve(__dirname, '../src/views/dist/carOrderLicense/index.vue'), 'utf8')

function extractMethod(source, startMarker, endMarker, methodName, dependencyNames = [], dependencies = []) {
  const start = source.indexOf(startMarker)
  const end = source.indexOf(endMarker, start)
  assert.ok(start >= 0 && end > start, `未找到 ${methodName} 方法`)
  return new Function(...dependencyNames, `return ({${source.slice(start, end)}}).${methodName}`)(...dependencies)
}

async function main() {
  const orderNo = 'DD20261010000001'
  const licenseTask = { departmentType: 'license', taskType: 'register_vehicle' }
  let requestedOrderId = null
  const navigate = extractMethod(orderPage, '    navigateDepartmentTask(task) {', '    handleDepartmentDialogClosed()',
    'navigateDepartmentTask', ['createCarOrderLicense'], [orderId => {
      requestedOrderId = orderId
      return Promise.resolve({ data: 77 })
    }])
  const context = {
    detail: { id: 215, orderNo },
    detailOpen: true,
    pendingDepartmentRoute: null,
    departmentTaskNavigation: () => ({ path: '/license', query: { orderNo } }),
    $modal: { msgError: message => assert.fail(message) }
  }
  navigate.call(context, licenseTask)
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(requestedOrderId, 215)
  assert.equal(context.detailOpen, false)
  assert.deepEqual(context.pendingDepartmentRoute, {
    path: '/license', query: { orderNo, licenseId: 77, action: 'open' }
  })

  const failedNavigate = extractMethod(orderPage, '    navigateDepartmentTask(task) {', '    handleDepartmentDialogClosed()',
    'navigateDepartmentTask', ['createCarOrderLicense'], [() => Promise.reject(new Error('车辆前置条件未满足'))])
  const failedContext = { ...context, detailOpen: true, pendingDepartmentRoute: null }
  failedNavigate.call(failedContext, licenseTask)
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(failedContext.detailOpen, true)
  assert.equal(failedContext.pendingDepartmentRoute, null)

  const handleLicense = extractMethod(orderPage, '    handleLicense(row) {', '    handleVehicleArchive(row) {',
    'handleLicense', ['createCarOrderLicense'], [() => Promise.resolve({ data: 77 })])
  let directRoute = null
  handleLicense.call({
    $modal: {
      confirm: () => Promise.resolve(),
      msgSuccess: () => {},
      msgWarning: message => assert.fail(message),
      msgError: message => assert.fail(message)
    },
    resolveBusinessMenuPath: () => '/license',
    $router: { push: route => { directRoute = route } }
  }, { id: 215, orderNo })
  await new Promise(resolve => setImmediate(resolve))
  assert.deepEqual(directRoute, {
    path: '/license', query: { orderNo, licenseId: 77, action: 'open' }
  })

  const openAfterList = extractMethod(licensePage, '  handleRouteActionAfterList() {', '  handleQuery() {',
    'handleRouteActionAfterList')
  let openedId = null
  const licenseContext = {
    $route: { query: { orderNo, licenseId: '77', action: 'open' } },
    rows: [{ id: 88 }, { id: 77 }],
    routeActionHandled: '',
    routeActionKey: () => `${orderNo}|open|77`,
    activeTab: 'fees',
    openDetail: row => { openedId = row.id },
    $modal: { msgWarning: message => assert.fail(message) }
  }
  openAfterList.call(licenseContext)
  assert.equal(openedId, 77)
  assert.equal(licenseContext.activeTab, 'materials')
  assert.equal(licenseContext.routeActionHandled, `${orderNo}|open|77`)

  const feesContext = {
    ...licenseContext,
    $route: { query: { orderNo, action: 'fees' } },
    rows: [{ id: 77 }],
    routeActionHandled: '',
    routeActionKey: () => `${orderNo}|fees|`,
    activeTab: 'materials'
  }
  openAfterList.call(feesContext)
  assert.equal(feesContext.activeTab, 'fees')
  assert.equal(openedId, 77)

  assert.match(orderPage, /permissions: \['dist:car-order-license:list', 'dist:car-order-license:add', 'dist:car-order-license:query'\]/)
  console.log('car order license navigation contract passed')
}

main().catch(error => {
  console.error(error)
  process.exitCode = 1
})
