<template>
  <div :class="className" :style="{ height, width }" />
</template>

<script>
import * as echarts from 'echarts'
require('echarts/theme/macarons')
import resize from '@/views/dashboard/mixins/resize'

export default {
  name: 'InsightDonutChart',
  mixins: [resize],
  props: {
    className: {
      type: String,
      default: 'insight-donut-chart'
    },
    width: {
      type: String,
      default: '100%'
    },
    height: {
      type: String,
      default: '320px'
    },
    title: {
      type: String,
      default: ''
    },
    centerLabel: {
      type: String,
      default: ''
    },
    seriesData: {
      type: Array,
      default: () => []
    },
    colors: {
      type: Array,
      default: () => ['#2f6df6', '#58c27d', '#ffb648', '#ff7d6b', '#7e8ba0', '#8a6df4']
    }
  },
  data() {
    return {
      chart: null
    }
  },
  computed: {
    normalizedSeriesData() {
      return (this.seriesData || []).map(item => ({
        ...item,
        value: Number(item.value || 0)
      }))
    },
    totalValue() {
      return this.normalizedSeriesData.reduce((sum, item) => sum + item.value, 0)
    }
  },
  watch: {
    normalizedSeriesData: {
      deep: true,
      handler() {
        this.renderChart()
      }
    },
    centerLabel() {
      this.renderChart()
    },
    title() {
      this.renderChart()
    }
  },
  mounted() {
    this.$nextTick(() => {
      this.initChart()
    })
  },
  beforeDestroy() {
    if (!this.chart) {
      return
    }
    this.chart.dispose()
    this.chart = null
  },
  methods: {
    initChart() {
      this.chart = echarts.init(this.$el, 'macarons')
      this.renderChart()
    },
    renderChart() {
      if (!this.chart) {
        return
      }
      const hasData = this.totalValue > 0
      const seriesData = hasData
        ? this.normalizedSeriesData
        : [{ value: 1, name: '暂无数据', itemStyle: { color: '#e9eef7' } }]

      this.chart.setOption({
        color: this.colors,
        tooltip: {
          trigger: 'item',
          confine: true,
          formatter: params => {
            if (!hasData) {
              return '暂无数据'
            }
            return `${params.name}<br/>数量：${params.value}<br/>占比：${params.percent}%`
          }
        },
        legend: {
          show: false
        },
        series: [
          {
            name: this.title,
            type: 'pie',
            radius: ['54%', '70%'],
            center: ['50%', '46%'],
            avoidLabelOverlap: false,
            minAngle: hasData ? 2 : 360,
            label: {
              show: false
            },
            labelLine: {
              show: false
            },
            emphasis: {
              scale: true,
              scaleSize: 3
            },
            data: seriesData
          }
        ],
        graphic: [
          {
            type: 'text',
            left: 'center',
            top: '36%',
            style: {
              text: this.centerLabel,
              textAlign: 'center',
              fill: '#7f8aa3',
              fontSize: 12,
              fontWeight: 500
            }
          },
          {
            type: 'text',
            left: 'center',
            top: '45%',
            style: {
              text: hasData ? `${this.totalValue}` : '0',
              textAlign: 'center',
              fill: '#1f2a44',
              fontSize: 28,
              fontWeight: 700
            }
          }
        ]
      }, true)
    }
  }
}
</script>
