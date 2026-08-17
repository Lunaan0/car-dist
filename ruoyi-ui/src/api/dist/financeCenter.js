import request from '@/utils/request'

export const getFinanceOverview = () => request({ url: '/dist-finance-center/overview', method: 'get' })
export const listFinanceLedgers = (data) => request({ url: '/dist-finance-center/ledger/list', method: 'post', data })
export const listFinanceSettlements = (params) => request({ url: '/dist-finance-center/settlement/list', method: 'get', params })
export const createFinanceSettlement = (data) => request({ url: '/dist-finance-center/settlement', method: 'post', data })
export const auditFinanceSettlement = (id, data) => request({ url: `/dist-finance-center/settlement/${id}/audit`, method: 'post', data })
export const listFinanceWithdrawals = (params) => request({ url: '/dist-finance-center/withdrawal/list', method: 'get', params })
export const createFinanceWithdrawal = (data) => request({ url: '/dist-finance-center/withdrawal', method: 'post', data })
export const auditFinanceWithdrawal = (id, data) => request({ url: `/dist-finance-center/withdrawal/${id}/audit`, method: 'post', data })
export const payFinanceWithdrawal = (id, data) => request({ url: `/dist-finance-center/withdrawal/${id}/pay`, method: 'post', data })
