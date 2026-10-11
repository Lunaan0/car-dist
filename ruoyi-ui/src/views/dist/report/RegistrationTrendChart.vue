<template>
  <div class="registration-trend-chart" />
</template>

<script>
import * as echarts from 'echarts'
require('echarts/theme/macarons')
import resize from '@/views/dashboard/mixins/resize'

export default {
  name: 'RegistrationTrendChart',
  mixins: [resize],
  props: {
    trendList: {
      type: Array,
      default: () => []
    }
  },
  data() {
    return {
      chart: null
    }
  },
  watch: {
    trendList: {
      deep: true,
      handler() {
        this.renderChart()
      }
    }
  },
  mounted() {
    this.$nextTick(() => {
      this.chart = echarts.init(this.$el, 'macarons')
      this.renderChart()
    })
  },
  beforeDestroy() {
    if (this.chart) {
      this.chart.dispose()
      this.chart = null
    }
  },
  methods: {
    renderChart() {
      if (!this.chart) {
        return
      }
      const rows = this.trendList || []
      const dates = rows.map(item => item.statDate)
      const registrations = rows.map(item => Number(item.registerUserCount || 0))
      const orders = rows.map(item => Number(item.registerPerformanceOrderCount || 0))
      const labelInterval = Math.max(0, Math.ceil(dates.length / 9) - 1)

      this.chart.setOption({
        color: ['#3478f6', '#13a89e'],
        grid: {
          left: 44,
          right: 18,
          top: 48,
          bottom: 38,
          containLabel: true
        },
        legend: {
          top: 4,
          itemWidth: 10,
          itemHeight: 10,
          textStyle: { color: '#69788f' },
          data: ['新增注册人数', '关联成交订单']
        },
        tooltip: {
          trigger: 'axis',
          confine: true,
          axisPointer: { type: 'shadow' },
          formatter: params => {
            const date = rows[params[0].dataIndex] && rows[params[0].dataIndex].statDate
            const lines = params.map(item => `${item.marker}${item.seriesName}：${Number(item.value || 0).toLocaleString()}${item.seriesName === '新增注册人数' ? ' 人' : ' 单'}`)
            return [date, ...lines].join('<br/>')
          }
        },
        xAxis: {
          type: 'category',
          boundaryGap: true,
          data: dates,
          axisTick: { show: false },
          axisLine: { lineStyle: { color: '#dce4ef' } },
          axisLabel: {
            color: '#8793a6',
            interval: labelInterval,
            hideOverlap: true,
            formatter: value => value && value.length >= 10 ? value.slice(5) : value
          }
        },
        yAxis: {
          type: 'value',
          min: 0,
          max: value => Math.max(Math.ceil(value.max * 1.2), 1),
          minInterval: 1,
          axisTick: { show: false },
          axisLine: { show: false },
          axisLabel: { color: '#8793a6', formatter: value => Number(value).toLocaleString() },
          splitLine: { lineStyle: { color: '#edf1f6' } }
        },
        series: [
          {
            name: '新增注册人数',
            type: 'bar',
            barMaxWidth: 24,
            itemStyle: { borderRadius: [4, 4, 0, 0] },
            data: registrations
          },
          {
            name: '关联成交订单',
            type: 'line',
            symbol: 'circle',
            symbolSize: 6,
            lineStyle: { width: 2 },
            data: orders
          }
        ]
      }, true)
    }
  }
}
</script>

<style scoped>
.registration-trend-chart {
  width: 100%;
  height: 280px;
}
</style>
