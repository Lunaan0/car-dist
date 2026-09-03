import request from '@/utils/request'
export function listStoreAgentUpgradeApplications(params) { return request({ url: '/dist-store-agent-upgrade/applications', method: 'get', params }) }
export function approveStoreAgentUpgradeApplication(id, data) { return request({ url: `/dist-store-agent-upgrade/applications/${id}/approve`, method: 'post', data }) }
export function rejectStoreAgentUpgradeApplication(id, reason) { return request({ url: `/dist-store-agent-upgrade/applications/${id}/reject`, method: 'post', params: { reason } }) }
