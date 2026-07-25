import request, { download } from '@/utils/request'

export function getDistReportOverview(data) {
  return request({
    url: '/dist-report/overview',
    method: 'post',
    data
  })
}

export function exportDistReport(query) {
  return download('/dist-report/export', query || {}, `dist_report_${new Date().getTime()}.xlsx`)
}
