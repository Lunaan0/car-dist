import request from '@/utils/request'
export const listAgentSla = () => request({ url: '/dist-agent-ops-config/sla', method: 'get' })
export const saveAgentSla = data => request({ url: '/dist-agent-ops-config/sla', method: 'put', data })
export const listEquityValuation = () => request({ url: '/dist-agent-ops-config/equity-valuation', method: 'get' })
export const saveEquityValuation = data => request({ url: '/dist-agent-ops-config/equity-valuation', method: 'put', data })
