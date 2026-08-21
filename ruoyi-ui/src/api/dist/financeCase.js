import request from '@/utils/request'

export function listFinanceCases(query) {
  return request({ url: '/dist-finance/case/list', method: 'get', params: query })
}

export function getFinanceCaseOverview() {
  return request({ url: '/dist-finance/case/overview', method: 'get' })
}

export function getFinanceContactConfig() {
  return request({ url: '/dist-finance/case/contact-config', method: 'get' })
}

export function updateFinanceContactConfig(data) {
  return request({ url: '/dist-finance/case/contact-config', method: 'put', data })
}

export function getFinanceCase(id) {
  return request({ url: `/dist-finance/case/${id}`, method: 'get' })
}

export function listFinanceLoanOrderOptions() {
  return request({ url: '/dist-finance/case/loan-order-options', method: 'get' })
}

export function saveFinanceCase(data) {
  return request({ url: '/dist-finance/case', method: 'post', data })
}

export function transitionFinanceCase(data) {
  return request({ url: '/dist-finance/case/transition', method: 'put', data })
}

export function reviewFinanceMaterial(data) {
  return request({ url: '/dist-finance/case/material-review', method: 'put', data })
}

export function supplementFinanceMaterial(data) {
  return request({ url: '/dist-finance/case/material-supplement', method: 'post', data })
}

export function registerFinanceRepayment(data) {
  return request({ url: '/dist-finance/case/repayment', method: 'put', data })
}

export function previewFinanceRemainingRepaymentAmount(repaymentRecordId) {
  return request({ url: '/dist-finance/case/repayment/remaining-amount-preview', method: 'get', params: { repaymentRecordId } })
}

export function listReferralPaymentWorks(params) {
  return request({ url: '/dist-finance/case/referral-payment-work/list', method: 'get', params })
}

export function confirmReferralPayment(data) {
  return request({ url: '/dist-finance/case/referral-payment-work/confirm', method: 'put', data })
}

export function reviewReferralPayment(benefitId, data) {
  return request({ url: `/dist-finance/case/referral-payment-work/${benefitId}/review`, method: 'put', data })
}

export function getReferralPaymentProof(benefitId) {
  return request({ url: `/dist-finance/case/referral-payment-work/${benefitId}/proof`, method: 'get' })
}

export function listLoanSettlementCases(params) {
  return request({ url: '/dist-finance/case/loan-settlement/list', method: 'get', params })
}

export function saveLoanSettlementQuote(data) {
  return request({ url: '/dist-finance/case/loan-settlement/quote', method: 'put', data })
}

export function confirmLoanSettlementPayment(data) {
  return request({ url: '/dist-finance/case/loan-settlement/payment', method: 'put', data })
}

export function reviewLoanSettlement(settlementCaseId, data) {
  return request({ url: `/dist-finance/case/loan-settlement/${settlementCaseId}/review`, method: 'put', data })
}

export function getLoanSettlementProof(settlementCaseId) {
  return request({ url: `/dist-finance/case/loan-settlement/${settlementCaseId}/proof`, method: 'get' })
}

export function uploadFinanceMaterial(orderId, file) {
  const data = new FormData()
  data.append('orderId', orderId)
  data.append('file', file)
  return request({ url: '/oss/storage/finance-material', method: 'post', data, headers: { 'Content-Type': 'multipart/form-data' } })
}

export function getFinanceMaterialPresign(financeCaseId, objectKey) {
  return request({ url: '/oss/storage/finance-material/presign', method: 'get', params: { financeCaseId, objectKey } })
}

export function getFinanceMaterialDownloadPresign(materialId) {
  return request({ url: `/oss/storage/finance-material/${materialId}/download-presign`, method: 'get' })
}
