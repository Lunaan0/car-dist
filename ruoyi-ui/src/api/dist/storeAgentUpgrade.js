import request from '@/utils/request'
export function listStoreAgentUpgradeApplications(params) { return request({ url: '/dist-store-agent-upgrade/applications', method: 'get', params }) }
export function getStoreAgentUpgradeDetail(id) { return request({ url: `/dist-store-agent-upgrade/applications/${id}`, method: 'get' }) }
export function getStoreAgentUpgradeOptions(id) { return request({ url: `/dist-store-agent-upgrade/applications/${id}/binding-options`, method: 'get' }) }
export function createStoreAgentUpgradeAccount(id, data) { return request({ url: `/dist-store-agent-upgrade/applications/${id}/agent-account`, method: 'post', data }) }
export function approveStoreAgentUpgradeApplication(id, data) { return request({ url: `/dist-store-agent-upgrade/applications/${id}/approve`, method: 'post', data }) }
export function rejectStoreAgentUpgradeApplication(id, reason) { return request({ url: `/dist-store-agent-upgrade/applications/${id}/reject`, method: 'post', params: { reason } }) }
export function cancelStoreAgentUpgradeApplication(id, reason) { return request({ url: `/dist-store-agent-upgrade/applications/${id}/cancel`, method: 'post', data: { reason } }) }
