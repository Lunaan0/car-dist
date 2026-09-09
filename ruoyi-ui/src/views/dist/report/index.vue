<template>
  <div class="app-container report-page" v-loading="loading">
    <div class="hero-panel">
      <div class="hero-panel__content">
        <div class="hero-panel__eyebrow">全网经营驾驶舱</div>
        <h2 class="hero-panel__title">统一汇总新车、配件、充电、售后、转介绍、佣金与股权数据</h2>
        <p class="hero-panel__desc">
          支持按区域、时间、层级、业务类型多维筛选，沉淀复盘、对账、考核统一口径，并可一键导出 Excel 归档。
        </p>
      </div>
      <div class="hero-panel__actions">
        <div class="hero-kpi">
          <span>筛选周期</span>
          <strong>{{ dateRangeText }}</strong>
        </div>
        <div class="hero-kpi">
          <span>业务维度</span>
          <strong>{{ queryParams.businessTypes.length }}</strong>
        </div>
        <el-button
          type="primary"
          icon="el-icon-download"
          class="hero-panel__button"
          @click="handleExport"
          v-hasPermi="['dist:report:export']"
        >
          导出报表
        </el-button>
        <div class="hero-panel__quick-actions" v-hasPermi="['dist:report:export']">
          <el-button
            plain
            icon="el-icon-date"
            class="hero-panel__quick-button"
            @click="handleExportThisMonth"
          >
            导出本月
          </el-button>
          <el-button
            plain
            icon="el-icon-timer"
            class="hero-panel__quick-button"
            @click="handleExportThisWeek"
          >
            导出本周
          </el-button>
        </div>
      </div>
    </div>

    <el-alert
      class="page-alert"
      type="info"
      :closable="false"
      show-icon
      :title="overview.commissionCaliberRemark || defaultCommissionRemark"
    />

    <el-card shadow="never" class="filter-card">
      <el-form ref="queryForm" :model="queryParams" size="small" label-width="72px">
        <div class="filter-grid">
          <el-form-item label="统计周期">
            <el-date-picker
              v-model="dateRange"
              type="daterange"
              unlink-panels
              range-separator="至"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              value-format="yyyy-MM-dd"
              style="width: 280px"
            />
          </el-form-item>
          <el-form-item label="组织层级">
            <el-select v-model="queryParams.level" clearable placeholder="全部层级" style="width: 180px">
              <el-option v-for="item in levelOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="省份">
            <el-input v-model="queryParams.provinceName" clearable placeholder="支持模糊匹配" style="width: 180px" />
          </el-form-item>
          <el-form-item label="城市">
            <el-input v-model="queryParams.cityName" clearable placeholder="支持模糊匹配" style="width: 180px" />
          </el-form-item>
          <el-form-item label="区县">
            <el-input v-model="queryParams.districtName" clearable placeholder="支持模糊匹配" style="width: 180px" />
          </el-form-item>
          <el-form-item label="业务类型" class="filter-grid__business">
            <el-checkbox-group v-model="queryParams.businessTypes">
              <el-checkbox v-for="item in businessTypeOptions" :key="item.value" :label="item.value">
                {{ item.label }}
              </el-checkbox>
            </el-checkbox-group>
          </el-form-item>
        </div>
        <div class="filter-actions">
          <el-button type="primary" icon="el-icon-search" @click="handleQuery">刷新报表</el-button>
          <el-button icon="el-icon-refresh" @click="resetQuery">重置条件</el-button>
          <div class="filter-summary" :title="overview.filterSummary">{{ overview.filterSummary }}</div>
        </div>
      </el-form>
    </el-card>

    <div class="summary-grid">
      <el-card shadow="hover" class="summary-card summary-card--blue">
        <div class="summary-card__label">新车销量</div>
        <div class="summary-card__value">{{ formatCount(overview.newCarSalesCount) }}</div>
        <div class="summary-card__foot">销售额 {{ formatAmount(overview.newCarSalesAmount) }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card summary-card--green">
        <div class="summary-card__label">配件销量</div>
        <div class="summary-card__value">{{ formatCount(overview.accessorySalesUnits) }}</div>
        <div class="summary-card__foot">销售额 {{ formatAmount(overview.accessorySalesAmount) }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card summary-card--cyan">
        <div class="summary-card__label">充电收益</div>
        <div class="summary-card__value">{{ formatAmount(overview.chargingRevenue) }}</div>
        <div class="summary-card__foot">
          订单 {{ formatCount(overview.chargingOrderCount) }} / {{ formatDecimal(overview.chargingElectricityKwh) }} kWh
        </div>
      </el-card>
      <el-card shadow="hover" class="summary-card summary-card--orange">
        <div class="summary-card__label">售后工单</div>
        <div class="summary-card__value">{{ formatCount(overview.afterSaleOrderCount) }}</div>
        <div class="summary-card__foot">收益 {{ formatAmount(overview.afterSaleRevenue) }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card summary-card--rose">
        <div class="summary-card__label">转介绍记录</div>
        <div class="summary-card__value">{{ formatCount(overview.referralRecordCount) }}</div>
        <div class="summary-card__foot">
          成交 {{ formatCount(overview.referralCompletedCount) }} / 奖励 {{ formatAmount(overview.referralRewardAmount) }}
        </div>
      </el-card>
      <el-card shadow="hover" class="summary-card summary-card--gold">
        <div class="summary-card__label">佣金总支出</div>
        <div class="summary-card__value">{{ formatAmount(overview.commissionExpenseTotal) }}</div>
        <div class="summary-card__foot">股权 {{ formatCount(overview.equityGrantCount) }} 笔</div>
      </el-card>
    </div>

    <div class="content-grid">
      <el-card shadow="never" class="panel-card">
        <div slot="header" class="panel-card__header">
          <span>订单流转分布</span>
          <em>新车订单状态看板</em>
        </div>
        <div class="chart-card">
          <InsightDonutChart
            v-if="orderFlowChartData.length"
            :height="'290px'"
            title="订单流转"
            center-label="流转订单"
            :series-data="orderFlowChartData"
            :colors="['#2563eb', '#38bdf8', '#34d399', '#fb7185']"
          />
          <el-empty v-else :image-size="76" description="当前筛选下暂无新车流转数据" />
          <div class="legend-list">
            <div v-for="item in orderFlowLegend" :key="item.name" class="legend-item">
              <span class="legend-item__label">{{ item.name }}</span>
              <strong>{{ item.count }}</strong>
            </div>
          </div>
        </div>
      </el-card>

      <el-card shadow="never" class="panel-card">
        <div slot="header" class="panel-card__header">
          <span>业务金额构成</span>
          <em>按所选业务口径汇总</em>
        </div>
        <div class="chart-card">
          <InsightDonutChart
            v-if="businessCompositionChartData.length"
            :height="'290px'"
            title="业务构成"
            center-label="金额构成"
            :series-data="businessCompositionChartData"
            :colors="['#0f766e', '#2563eb', '#7c3aed', '#fb923c', '#ef4444', '#d97706', '#14b8a6']"
          />
          <el-empty v-else :image-size="76" description="当前筛选下暂无业务金额构成" />
          <div class="legend-list legend-list--amount">
            <div v-for="item in businessCompositionLegend" :key="item.name" class="legend-item">
              <span class="legend-item__label">{{ item.name }}</span>
              <strong>{{ formatAmount(item.amount) }}</strong>
            </div>
          </div>
        </div>
      </el-card>
    </div>

    <div class="detail-grid">
      <el-card shadow="never" class="detail-card">
        <div slot="header" class="panel-card__header">
          <span>金融 / 保险 / 上牌</span>
          <em>购车资料链路口径</em>
        </div>
        <div class="detail-metric">
          <span>金融单数</span>
          <strong>{{ formatCount(overview.financeOrderCount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>贷款金额</span>
          <strong>{{ formatAmount(overview.financeLoanAmount) }}</strong>
        </div>
          <div class="detail-metric">
            <span>保险录入</span>
            <strong>{{ formatCount(overview.insuranceRecordCount) }}</strong>
          </div>
          <div class="detail-metric">
            <span>保险成交保费</span>
            <strong>{{ formatAmount(overview.insurancePremiumAmount) }}</strong>
          </div>
        <div class="detail-metric">
          <span>上牌审核</span>
          <strong>{{ formatCount(overview.licenseAuditCount) }}</strong>
        </div>
      </el-card>

      <el-card shadow="never" class="detail-card">
        <div slot="header" class="panel-card__header">
          <span>售后工单拆分</span>
          <em>保养 + 救援</em>
        </div>
        <div class="detail-metric">
          <span>保养工单</span>
          <strong>{{ formatCount(overview.maintenanceOrderCount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>救援工单</span>
          <strong>{{ formatCount(overview.rescueOrderCount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>售后总收益</span>
          <strong>{{ formatAmount(overview.afterSaleRevenue) }}</strong>
        </div>
        <div class="detail-metric">
          <span>新车交付</span>
          <strong>{{ formatCount(overview.newCarDeliveredCount) }}</strong>
        </div>
      </el-card>

      <el-card shadow="never" class="detail-card">
        <div slot="header" class="panel-card__header">
          <span>佣金与激励</span>
          <em>待结 / 已结分层</em>
        </div>
        <div class="detail-metric">
          <span>佣金总支出</span>
          <strong>{{ formatAmount(overview.commissionExpenseTotal) }}</strong>
        </div>
        <div class="detail-metric">
          <span>待结佣金</span>
          <strong>{{ formatAmount(overview.commissionPendingAmount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>已结佣金</span>
          <strong>{{ formatAmount(overview.commissionSettledAmount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>转介绍奖励</span>
          <strong>{{ formatAmount(overview.referralRewardAmount) }}</strong>
        </div>
      </el-card>

      <el-card shadow="never" class="detail-card">
        <div slot="header" class="panel-card__header">
          <span>股权期权台账</span>
          <em>资本权益归档</em>
        </div>
        <div class="detail-metric">
          <span>赠送笔数</span>
          <strong>{{ formatCount(overview.equityGrantCount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>股权额度</span>
          <strong>{{ formatDecimal(overview.equityGrantAmount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>期权额度</span>
          <strong>{{ formatDecimal(overview.optionGrantAmount) }}</strong>
        </div>
        <div class="detail-metric">
          <span>赠送份额</span>
          <strong>{{ formatDecimal(overview.shareGrantQuantity, 4) }}</strong>
        </div>
      </el-card>
    </div>

    <div class="content-grid content-grid--bottom">
      <el-card shadow="never" class="panel-card">
        <div slot="header" class="panel-card__header">
          <span>层级分布</span>
          <em>当前筛选命中组织层级</em>
        </div>
        <div class="level-stack">
          <div v-if="levelDistributionLegend.length">
            <div v-for="item in levelDistributionLegend" :key="item.name" class="level-row">
              <div class="level-row__head">
                <span>{{ item.name }}</span>
                <strong>{{ item.count }}</strong>
              </div>
              <el-progress
                :percentage="item.percent"
                :stroke-width="12"
                :show-text="false"
                :color="item.color"
              />
            </div>
          </div>
          <el-empty v-else :image-size="76" description="当前筛选下暂无层级分布数据" />
        </div>
      </el-card>

      <el-card shadow="never" class="panel-card">
        <div slot="header" class="panel-card__header">
          <span>趋势日历</span>
          <em>按天观察业务脉冲</em>
        </div>
        <el-table :data="pagedTrendList" size="small" class="trend-table">
          <el-table-column prop="statDate" label="日期" width="110" />
          <el-table-column label="新车">
            <template slot-scope="{ row }">
              <div class="trend-cell">
                <strong>{{ formatCount(row.newCarSalesCount) }}</strong>
                <span>{{ formatAmount(row.newCarSalesAmount) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="金融">
            <template slot-scope="{ row }">
              <div class="trend-cell">
                <strong>{{ formatCount(row.financeOrderCount) }}</strong>
                <span>{{ formatAmount(row.financeLoanAmount) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="配件">
            <template slot-scope="{ row }">
              <div class="trend-cell">
                <strong>{{ formatCount(row.accessoryOrderCount) }}</strong>
                <span>{{ formatAmount(row.accessorySalesAmount) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="充电">
            <template slot-scope="{ row }">
              <div class="trend-cell">
                <strong>{{ formatCount(row.chargingOrderCount) }}</strong>
                <span>{{ formatAmount(row.chargingRevenue) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="售后">
            <template slot-scope="{ row }">
              <div class="trend-cell">
                <strong>{{ formatCount(row.afterSaleOrderCount) }}</strong>
                <span>{{ formatAmount(row.afterSaleRevenue) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="转介绍">
            <template slot-scope="{ row }">
              <div class="trend-cell">
                <strong>{{ formatCount(row.referralCount) }}</strong>
                <span>记录</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="佣金 / 股权">
            <template slot-scope="{ row }">
              <div class="trend-cell">
                <strong>{{ formatAmount(row.commissionExpenseAmount) }}</strong>
                <span>{{ formatCount(row.equityGrantCount) }} 笔</span>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <pagination
          v-show="trendTotal > 0"
          :total="trendTotal"
          :page.sync="trendPageNum"
          :limit.sync="trendPageSize"
          :auto-scroll="false"
          class="trend-pagination"
        />
      </el-card>
    </div>
  </div>
</template>

<script>
import { exportDistReport, getDistReportOverview } from '@/api/dist/report'
import InsightDonutChart from '../user/InsightDonutChart'

const allBusinessTypes = ['new_car', 'insurance', 'accessory', 'charging', 'after_sale', 'referral', 'commission', 'equity']

function getDefaultDateRange() {
  const end = new Date()
  return [formatDate(getMonthStart(end)), formatDate(end)]
}

function getMonthStart(date = new Date()) {
  return new Date(date.getFullYear(), date.getMonth(), 1)
}

function getWeekStart(date = new Date()) {
  const current = new Date(date)
  const day = current.getDay() || 7
  current.setDate(current.getDate() - day + 1)
  current.setHours(0, 0, 0, 0)
  return current
}

function getThisMonthDateRange() {
  const end = new Date()
  return [formatDate(getMonthStart(end)), formatDate(end)]
}

function getThisWeekDateRange() {
  const end = new Date()
  return [formatDate(getWeekStart(end)), formatDate(end)]
}

function formatDate(date) {
  const year = date.getFullYear()
  const month = `${date.getMonth() + 1}`.padStart(2, '0')
  const day = `${date.getDate()}`.padStart(2, '0')
  return `${year}-${month}-${day}`
}

function buildDefaultOverview() {
  return {
    filterSummary: '',
    commissionCaliberRemark: '',
    newCarSalesCount: 0,
    newCarSalesAmount: 0,
    newCarDeliveredCount: 0,
    financeOrderCount: 0,
    financeLoanAmount: 0,
      insuranceRecordCount: 0,
      insurancePremiumAmount: 0,
    licenseAuditCount: 0,
    accessoryOrderCount: 0,
    accessorySalesUnits: 0,
    accessorySalesAmount: 0,
    chargingOrderCount: 0,
    chargingRevenue: 0,
    chargingElectricityKwh: 0,
    afterSaleOrderCount: 0,
    maintenanceOrderCount: 0,
    rescueOrderCount: 0,
    afterSaleRevenue: 0,
    referralRecordCount: 0,
    referralCompletedCount: 0,
    referralRewardAmount: 0,
    commissionExpenseTotal: 0,
    commissionPendingAmount: 0,
    commissionSettledAmount: 0,
    equityGrantCount: 0,
    equityGrantAmount: 0,
    optionGrantAmount: 0,
    shareGrantQuantity: 0,
    orderFlowStats: [],
    businessComposition: [],
    levelDistribution: [],
    trendList: []
  }
}

export default {
  name: 'DistReportCenter',
  components: { InsightDonutChart },
  data() {
    return {
      loading: false,
    defaultCommissionRemark: '佣金统计卡汇总转介绍收益与车辆交付服务费；保险分佣已进入统一财务台账及代理团队分红选单。',
      dateRange: getDefaultDateRange(),
      queryParams: {
        beginDate: '',
        endDate: '',
        provinceName: '',
        cityName: '',
        districtName: '',
        level: null,
        businessTypes: [...allBusinessTypes]
      },
      trendPageNum: 1,
      trendPageSize: 10,
      businessTypeOptions: [
        { label: '新车', value: 'new_car' },
        { label: '保险', value: 'insurance' },
        { label: '配件', value: 'accessory' },
        { label: '充电', value: 'charging' },
        { label: '售后', value: 'after_sale' },
        { label: '转介绍', value: 'referral' },
        { label: '佣金', value: 'commission' },
        { label: '股权期权', value: 'equity' }
      ],
      levelOptions: [
        { label: '业务员', value: 1 },
        { label: '门店', value: 2 },
        { label: '区县代', value: 3 },
        { label: '市代', value: 4 },
        { label: '省代', value: 5 },
        { label: '总部', value: 6 }
      ],
      overview: buildDefaultOverview(),
      levelColors: ['#2563eb', '#06b6d4', '#14b8a6', '#22c55e', '#f59e0b', '#f97316', '#ef4444']
    }
  },
  computed: {
    dateRangeText() {
      return this.dateRange && this.dateRange.length === 2 ? `${this.dateRange[0]} ~ ${this.dateRange[1]}` : '本月1日至今'
    },
    orderFlowChartData() {
      return (this.overview.orderFlowStats || [])
        .filter(item => Number(item.count || item.value || 0) > 0)
        .map(item => ({
          name: item.name,
          value: Number(item.count || item.value || 0)
        }))
    },
    orderFlowLegend() {
      return (this.overview.orderFlowStats || []).map(item => ({
        name: item.name,
        count: Number(item.count || item.value || 0)
      }))
    },
    businessCompositionChartData() {
      return (this.overview.businessComposition || [])
        .filter(item => Number(item.amount || item.value || 0) > 0)
        .map(item => ({
          name: item.name,
          value: Number(item.amount || item.value || 0)
        }))
    },
    businessCompositionLegend() {
      return (this.overview.businessComposition || []).map(item => ({
        name: item.name,
        amount: Number(item.amount || item.value || 0)
      }))
    },
    levelDistributionLegend() {
      const list = (this.overview.levelDistribution || []).map((item, index) => ({
        name: item.name,
        count: Number(item.count || item.value || 0),
        color: this.levelColors[index % this.levelColors.length]
      }))
      const total = list.reduce((sum, item) => sum + item.count, 0)
      return list.map(item => ({
        ...item,
        percent: total ? Number(((item.count / total) * 100).toFixed(2)) : 0
      }))
    },
    trendTotal() {
      return (this.overview.trendList || []).length
    },
    pagedTrendList() {
      const start = (this.trendPageNum - 1) * this.trendPageSize
      return (this.overview.trendList || []).slice(start, start + this.trendPageSize)
    }
  },
  created() {
    this.getOverview()
  },
  methods: {
    buildQuery(dateRange = this.dateRange) {
      const [beginDate, endDate] = dateRange || []
      return {
        beginDate,
        endDate,
        provinceName: this.queryParams.provinceName,
        cityName: this.queryParams.cityName,
        districtName: this.queryParams.districtName,
        level: this.queryParams.level,
        businessTypes: this.queryParams.businessTypes && this.queryParams.businessTypes.length
          ? this.queryParams.businessTypes
          : [...allBusinessTypes]
      }
    },
    getOverview() {
      this.loading = true
      getDistReportOverview(this.buildQuery()).then(response => {
        this.overview = Object.assign(buildDefaultOverview(), response.data || {})
        this.trendPageNum = 1
      }).finally(() => {
        this.loading = false
      })
    },
    handleQuery() {
      this.trendPageNum = 1
      this.getOverview()
    },
    resetQuery() {
      this.queryParams = {
        beginDate: '',
        endDate: '',
        provinceName: '',
        cityName: '',
        districtName: '',
        level: null,
        businessTypes: [...allBusinessTypes]
      }
      this.dateRange = getDefaultDateRange()
      this.trendPageNum = 1
      this.getOverview()
    },
    handleExport() {
      exportDistReport(this.buildQuery())
    },
    handleExportThisMonth() {
      exportDistReport(this.buildQuery(getThisMonthDateRange()))
    },
    handleExportThisWeek() {
      exportDistReport(this.buildQuery(getThisWeekDateRange()))
    },
    formatCount(value) {
      return Number(value || 0).toLocaleString()
    },
    formatAmount(value) {
      return `¥${Number(value || 0).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
    },
    formatDecimal(value, digits = 2) {
      return Number(value || 0).toLocaleString(undefined, { minimumFractionDigits: digits, maximumFractionDigits: digits })
    }
  }
}
</script>

<style scoped>
.report-page {
  padding-bottom: 24px;
}

.hero-panel {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 18px;
  padding: 26px 28px;
  margin-bottom: 16px;
  border-radius: 24px;
  background:
    radial-gradient(circle at top right, rgba(255, 255, 255, 0.24), transparent 34%),
    linear-gradient(135deg, #102a5c 0%, #1d4ed8 48%, #60a5fa 100%);
  color: #fff;
  box-shadow: 0 18px 40px rgba(29, 78, 216, 0.18);
}

.hero-panel__content {
  min-width: 0;
}

.hero-panel__eyebrow {
  font-size: 12px;
  letter-spacing: 0.18em;
  text-transform: uppercase;
  opacity: 0.74;
}

.hero-panel__title {
  margin: 10px 0 12px;
  font-size: 30px;
  line-height: 1.28;
}

.hero-panel__desc {
  max-width: 760px;
  margin: 0;
  line-height: 1.75;
  opacity: 0.9;
}

.hero-panel__actions {
  display: grid;
  gap: 12px;
  align-content: start;
}

.hero-kpi {
  padding: 16px 18px;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.14);
  backdrop-filter: blur(8px);
}

.hero-kpi span {
  display: block;
  font-size: 12px;
  opacity: 0.78;
}

.hero-kpi strong {
  display: block;
  margin-top: 10px;
  font-size: 22px;
  line-height: 1.35;
}

.hero-panel__button {
  justify-self: stretch;
  min-height: 42px;
  border: 0;
  font-weight: 600;
  box-shadow: 0 10px 20px rgba(15, 23, 42, 0.14);
}

.hero-panel__quick-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.hero-panel__quick-button {
  margin-left: 0;
  min-height: 40px;
  border-color: rgba(255, 255, 255, 0.44);
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
}

.hero-panel__quick-button:hover,
.hero-panel__quick-button:focus {
  border-color: rgba(255, 255, 255, 0.72);
  background: rgba(255, 255, 255, 0.2);
  color: #fff;
}

.page-alert {
  margin-bottom: 16px;
}

.filter-card {
  margin-bottom: 16px;
  border-radius: 20px;
  border: 1px solid #e6edf6;
}

.filter-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0 16px;
}

.filter-grid__business {
  grid-column: 1 / -1;
}

.filter-grid__business ::v-deep .el-checkbox-group {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 18px;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-top: 6px;
}

.filter-summary {
  min-width: 0;
  margin-left: auto;
  padding: 9px 14px;
  border-radius: 999px;
  background: #f3f7fc;
  color: #5f6c80;
  font-size: 12px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.summary-card {
  border: 0;
  border-radius: 20px;
  color: #10213b;
}

.summary-card__label {
  font-size: 13px;
  color: #6b7a90;
}

.summary-card__value {
  margin-top: 12px;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.12;
}

.summary-card__foot {
  margin-top: 10px;
  font-size: 12px;
  color: #4f5f76;
}

.summary-card--blue {
  background: linear-gradient(180deg, #f2f7ff 0%, #ffffff 78%);
}

.summary-card--green {
  background: linear-gradient(180deg, #f2f7ff 0%, #ffffff 78%);
}

.summary-card--cyan {
  background: linear-gradient(180deg, #ecfeff 0%, #ffffff 78%);
}

.summary-card--orange {
  background: linear-gradient(180deg, #fff7ed 0%, #ffffff 78%);
}

.summary-card--rose {
  background: linear-gradient(180deg, #fff1f2 0%, #ffffff 78%);
}

.summary-card--gold {
  background: linear-gradient(180deg, #fffbeb 0%, #ffffff 78%);
}

.content-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.content-grid--bottom {
  align-items: start;
}

.panel-card,
.detail-card {
  border-radius: 20px;
  border: 1px solid #e6edf6;
}

.panel-card__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-weight: 600;
}

.panel-card__header em {
  font-style: normal;
  font-size: 12px;
  color: #8b96aa;
}

.chart-card {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 180px;
  gap: 8px 18px;
  align-items: center;
}

.legend-list {
  display: grid;
  gap: 10px;
}

.legend-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 14px;
  background: #f6f9fc;
}

.legend-item__label {
  color: #51627b;
}

.legend-list--amount .legend-item strong {
  font-size: 13px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.detail-metric {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  padding: 14px 0;
  border-bottom: 1px solid #eef3f8;
  font-size: 13px;
  color: #5b6b82;
}

.detail-metric:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.detail-metric strong {
  color: #14233d;
  font-size: 18px;
}

.level-stack {
  min-height: 320px;
}

.level-row + .level-row {
  margin-top: 18px;
}

.level-row__head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
  color: #4f6078;
}

.level-row__head strong {
  color: #162641;
}

.trend-table ::v-deep .el-table__cell {
  padding-top: 10px;
  padding-bottom: 10px;
}

.trend-pagination {
  margin-top: 16px;
}

.trend-cell {
  display: grid;
  gap: 4px;
}

.trend-cell strong {
  color: #13233e;
}

.trend-cell span {
  color: #7b8799;
  font-size: 12px;
}

@media (max-width: 1600px) {
  .summary-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .detail-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 1200px) {
  .hero-panel {
    grid-template-columns: 1fr;
  }

  .filter-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .content-grid,
  .detail-grid,
  .summary-grid {
    grid-template-columns: 1fr;
  }

  .chart-card {
    grid-template-columns: 1fr;
  }

  .filter-actions {
    flex-wrap: wrap;
  }

  .filter-summary {
    width: 100%;
    margin-left: 0;
  }
}

@media (max-width: 768px) {
  .hero-panel {
    padding: 22px 20px;
  }

  .hero-panel__title {
    font-size: 24px;
  }

  .hero-panel__quick-actions {
    grid-template-columns: 1fr;
  }

  .filter-grid {
    grid-template-columns: 1fr;
  }
}
</style>
