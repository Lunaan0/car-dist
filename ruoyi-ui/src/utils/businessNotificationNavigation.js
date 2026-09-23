/**
 * 后台业务通知只能跳转到当前账号已经动态注册的页面。
 *
 * 菜单层级会随组织调整变化，通知接口因此只返回业务目标而不返回 URL；这里通过稳定的
 * 路由名称生成导航参数，并先在 Vuex 的权限路由中确认页面存在，防止通配路由将用户带到 404。
 */
export function findAuthorizedRoute(routes, routeName) {
  for (const route of routes || []) {
    if (route && route.name === routeName) return route
    const child = findAuthorizedRoute(route && route.children, routeName)
    if (child) return child
  }
  return null
}

export function resolveBusinessNotificationNavigation(routes, target) {
  if (!target || !target.type) return null
  const routeByType = {
    car_order: 'CarOrderAdmin',
    finance_case: 'FinanceCaseAdmin',
    insurance_order: 'InsuranceAdmin',
    license_order: 'CarOrderLicenseHandling',
    service_order: 'DistServiceOrder',
    after_sale_case: 'AfterSaleCaseAdmin',
    finance_withdrawal: 'DistFinanceCenter',
    business_outbox: 'BusinessOutboxDeadLetter',
    store_agent_upgrade: 'StoreAgentUpgrade'
  }
  const name = routeByType[target.type]
  if (!name || !findAuthorizedRoute(routes, name)) return null

  const query = {}
  if (target.type === 'car_order' && target.id) query.id = target.id
  if (target.type === 'store_agent_upgrade' && target.id) query.id = target.id
  if (target.type === 'finance_case' || target.type === 'insurance_order' || target.type === 'license_order') {
    if (!target.businessNo) return null
    query.orderNo = target.businessNo
  }
  if (target.type === 'service_order' && target.id && target.subtype) {
    query.orderId = target.id
    query.orderType = target.subtype
  }
  if (target.type === 'after_sale_case' && target.id) query.id = target.id
  if (target.type === 'finance_withdrawal' && target.id) {
    query.tab = 'withdrawal'
    query.withdrawalId = target.id
  }
  if (target.type !== 'business_outbox' && Object.keys(query).length === 0) return null
  return { name, query }
}

export function navigateToAuthorizedRoute(router, routes, location) {
  if (!location || !location.name || !findAuthorizedRoute(routes, location.name)) return false
  router.push(location).catch(() => {})
  return true
}
