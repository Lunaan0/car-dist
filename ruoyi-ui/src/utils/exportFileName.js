/**
 * 将导出筛选条件中的日期规范为本地日历日期，避免 ISO 时间被时区转换到前一天。
 */
function formatExportDate(value) {
  if (value instanceof Date) {
    if (Number.isNaN(value.getTime())) {
      return ''
    }
    return `${value.getFullYear()}-${padDatePart(value.getMonth() + 1)}-${padDatePart(value.getDate())}`
  }

  if (typeof value !== 'string') {
    return ''
  }

  const match = value.match(/(\d{4})[-/](\d{1,2})[-/](\d{1,2})/)
  if (!match) {
    return ''
  }

  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  const date = new Date(year, month - 1, day)
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return ''
  }

  return `${year}-${padDatePart(month)}-${padDatePart(day)}`
}

function padDatePart(value) {
  return value < 10 ? `0${value}` : String(value)
}

/**
 * 后台导出页面使用了数种日期字段名；按成对字段寻找当前有效的筛选范围。
 */
function getExportDateRange(query) {
  const filters = query && typeof query === 'object' ? query : {}
  const nestedParams = filters.params && typeof filters.params === 'object' && !Array.isArray(filters.params)
    ? filters.params
    : {}
  const candidates = [
    [filters.beginDate, filters.endDate],
    [filters.signedBegin, filters.signedEnd],
    [filters.beginTime, filters.endTime],
    [nestedParams.beginDate, nestedParams.endDate],
    [nestedParams.signedBegin, nestedParams.signedEnd],
    [nestedParams.beginTime, nestedParams.endTime]
  ]

  let partialRange = null
  for (const [startValue, endValue] of candidates) {
    const startDate = formatExportDate(startValue)
    const endDate = formatExportDate(endValue)
    if (startDate && endDate) {
      return [startDate, endDate]
    }
    if (!partialRange && (startDate || endDate)) {
      partialRange = [startDate, endDate]
    }
  }

  return partialRange || ['', '']
}

/**
 * 根据业务逻辑名和导出筛选日期生成 Excel 文件名。
 * 未选日期时使用生成文件名时的本地日期。
 */
export function buildExportFileName(logicalName, query, now = new Date()) {
  const title = String(logicalName || '').trim().replace(/\.xlsx?$/i, '') || '导出数据'
  const [startDate, endDate] = getExportDateRange(query)
  let dateLabel

  if (startDate && endDate && startDate !== endDate) {
    dateLabel = `${startDate}至${endDate}`
  } else {
    dateLabel = startDate || endDate || formatExportDate(now) || formatExportDate(new Date())
  }

  return `${title}-${dateLabel}.xlsx`
}
