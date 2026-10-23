<template>
  <div class="app-container ops-alert-page">
    <div class="hero-panel">
      <div class="hero-panel__content">
        <div class="hero-panel__eyebrow">全网异常预警与运维管控</div>
        <h2 class="hero-panel__title">异常自动识别、风险集中看板、关键流水统一追溯</h2>
        <p class="hero-panel__desc">
          自动识别滞留订单、逾期月供、到期未续保、未保养客户、过期权益和超期未跟进线索，
          同时把操作日志、订单变更、佣金流水、消息推送记录统一沉淀到后台做复盘。
        </p>
      </div>
      <div class="hero-panel__stats">
        <div class="hero-stat">
          <span>当前活跃预警</span>
          <strong>{{ summary.totalActiveCount || 0 }}</strong>
        </div>
        <div class="hero-stat">
          <span>高优先级</span>
          <strong>{{ summary.highSeverityCount || 0 }}</strong>
        </div>
        <div class="hero-stat">
          <span>最近扫描</span>
          <strong class="hero-stat__time">{{ summary.lastScanTime ? formatDateTime(summary.lastScanTime, '{m}-{d} {h}:{i}') : '--' }}</strong>
        </div>
      </div>
    </div>

    <div class="summary-grid">
      <el-card shadow="hover" class="summary-card accent-red">
        <div class="summary-label">滞留订单</div>
        <div class="summary-value">{{ summary.stagnantOrderCount || 0 }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-orange">
        <div class="summary-label">逾期月供</div>
        <div class="summary-value">{{ summary.overdueRepaymentCount || 0 }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-blue">
        <div class="summary-label">到期未续保</div>
        <div class="summary-value">{{ summary.insuranceExpiredCount || 0 }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-green">
        <div class="summary-label">未保养客户</div>
        <div class="summary-value">{{ summary.maintenanceDueCount || 0 }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-purple">
        <div class="summary-label">过期权益</div>
        <div class="summary-value">{{ summary.benefitExpiredCount || 0 }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-slate">
        <div class="summary-label">超期未跟进线索</div>
        <div class="summary-value">{{ summary.leadFollowUpOverdueCount || 0 }}</div>
      </el-card>
    </div>

    <el-card shadow="never" class="panel-card">
      <div slot="header" class="panel-card__header">
        <span>异常预警台账</span>
        <el-button
          type="primary"
          size="mini"
          icon="el-icon-refresh"
          @click="handleRefreshWarnings"
          v-hasPermi="['dist:opsAlert:refresh']"
        >
          立即重扫
        </el-button>
      </div>

      <el-form :model="warningQuery" :inline="true" size="small" class="filter-form">
        <el-form-item label="预警类型">
          <el-select v-model="warningQuery.warningType" clearable placeholder="全部类型" style="width: 180px">
            <el-option v-for="item in warningTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="warningQuery.severity" clearable placeholder="全部优先级" style="width: 140px">
            <el-option label="高" value="high" />
            <el-option label="中" value="medium" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="warningQuery.warningStatus" clearable placeholder="全部状态" style="width: 140px">
            <el-option label="活跃" value="active" />
            <el-option label="已恢复" value="resolved" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="warningQuery.keyword"
            clearable
            placeholder="订单号 / 人员 / 门店 / 标题"
            style="width: 260px"
            @keyup.enter.native="handleWarningQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" size="mini" icon="el-icon-search" @click="handleWarningQuery">搜索</el-button>
          <el-button size="mini" icon="el-icon-refresh-left" @click="resetWarningQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="warningLoading" :data="warningList">
        <el-table-column label="类型" width="140" align="center">
          <template slot-scope="scope">
            <el-tag size="small" effect="plain">{{ formatWarningType(scope.row.warningType, scope.row.warningName) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="优先级" width="100" align="center">
          <template slot-scope="scope">
            <el-tag size="small" :type="scope.row.severity === 'high' ? 'danger' : 'warning'">
              {{ scope.row.severity === 'high' ? '高' : '中' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template slot-scope="scope">
            <el-tag size="small" :type="scope.row.warningStatus === 'active' ? 'danger' : 'success'">
              {{ scope.row.warningStatus === 'active' ? '活跃' : '已恢复' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="预警信息" min-width="300" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="info-cell">
              <strong>{{ scope.row.warningTitle || '-' }}</strong>
              <span>{{ scope.row.warningContent || '-' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="责任主体" min-width="180">
          <template slot-scope="scope">
            <div class="info-cell">
              <strong>{{ scope.row.subjectName || '-' }}</strong>
              <span>{{ scope.row.subjectPhone || '-' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="关联单号" min-width="170" show-overflow-tooltip>
          <template slot-scope="scope">
            {{ scope.row.businessNo || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="区域 / 门店" min-width="180" show-overflow-tooltip>
          <template slot-scope="scope">
            <div>{{ scope.row.regionText || '-' }}</div>
            <div class="sub-cell">{{ scope.row.storeName || '-' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="指标" width="120" align="center" prop="metricValue" />
        <el-table-column label="最近扫描" width="170" align="center">
          <template slot-scope="scope">
            {{ formatDateTime(scope.row.lastDetectedTime) }}
          </template>
        </el-table-column>
      </el-table>

      <pagination
        v-show="warningTotal > 0"
        :total="warningTotal"
        :page.sync="warningQuery.pageNum"
        :limit.sync="warningQuery.pageSize"
        @pagination="getWarningList"
      />
    </el-card>

    <el-card shadow="never" class="panel-card panel-card--trace">
      <div slot="header" class="panel-card__header">
        <span>追溯复盘中心</span>
        <div class="trace-counts">
          <el-tag size="mini" effect="plain">操作日志 {{ summary.operationTraceCount || 0 }}</el-tag>
          <el-tag size="mini" effect="plain">订单变更 {{ summary.orderChangeTraceCount || 0 }}</el-tag>
          <el-tag size="mini" effect="plain">佣金流水 {{ summary.commissionTraceCount || 0 }}</el-tag>
          <el-tag size="mini" effect="plain">消息推送 {{ summary.messageTraceCount || 0 }}</el-tag>
        </div>
      </div>

      <el-form :model="traceQuery" :inline="true" size="small" class="filter-form">
        <el-form-item label="追溯类型">
          <el-select v-model="traceQuery.traceType" placeholder="全部类型" style="width: 170px">
            <el-option label="全部" value="all" />
            <el-option label="操作日志" value="operation" />
            <el-option label="订单变更" value="order_change" />
            <el-option label="佣金流水" value="commission" />
            <el-option label="消息推送" value="message" />
          </el-select>
        </el-form-item>
        <el-form-item label="时间范围">
          <el-date-picker
            v-model="traceDateRange"
            type="daterange"
            value-format="yyyy-MM-dd"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 260px"
          />
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="traceQuery.keyword"
            clearable
            placeholder="业务号 / 操作人 / 主题"
            style="width: 240px"
            @keyup.enter.native="handleTraceQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" size="mini" icon="el-icon-search" @click="handleTraceQuery">搜索</el-button>
          <el-button size="mini" icon="el-icon-refresh-left" @click="resetTraceQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="traceLoading" :data="traceList">
        <el-table-column label="类型" width="110" align="center">
          <template slot-scope="scope">
            <el-tag size="small" effect="plain">{{ scope.row.traceTypeName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="追溯信息" min-width="260" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="info-cell">
              <strong>{{ scope.row.title || '-' }}</strong>
              <span>{{ scope.row.content || '-' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="关联单号" min-width="180" show-overflow-tooltip>
          <template slot-scope="scope">
            {{ scope.row.businessNo || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作人" min-width="120" prop="operatorName" show-overflow-tooltip />
        <el-table-column label="关联主体" min-width="150" show-overflow-tooltip>
          <template slot-scope="scope">
            {{ scope.row.subjectName || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="结果" width="120" align="center" prop="status" />
        <el-table-column label="发生时间" width="170" align="center">
          <template slot-scope="scope">
            {{ formatDateTime(scope.row.occurredTime) }}
          </template>
        </el-table-column>
      </el-table>

      <pagination
        v-show="traceTotal > 0"
        :total="traceTotal"
        :page.sync="traceQuery.pageNum"
        :limit.sync="traceQuery.pageSize"
        @pagination="getTraceList"
      />
    </el-card>
  </div>
</template>

<script>
import {
  getDistOpsWarningSummary,
  listDistOpsWarnings,
  listDistOpsTraces,
  refreshDistOpsWarnings
} from '@/api/dist/opsAlert'

const buildWarningQuery = () => ({
  pageNum: 1,
  pageSize: 10,
  warningType: '',
  severity: '',
  warningStatus: 'active',
  keyword: ''
})

const buildTraceQuery = () => ({
  pageNum: 1,
  pageSize: 10,
  traceType: 'all',
  keyword: '',
  beginTime: '',
  endTime: ''
})

export default {
  name: 'DistOpsAlert',
  data() {
    return {
      summary: {},
      warningLoading: false,
      traceLoading: false,
      warningList: [],
      traceList: [],
      warningTotal: 0,
      traceTotal: 0,
      warningQuery: buildWarningQuery(),
      traceQuery: buildTraceQuery(),
      traceDateRange: [],
      warningTypeOptions: [
        { label: '滞留订单', value: 'stagnant_order' },
        { label: '逾期月供', value: 'overdue_repayment' },
        { label: '到期未续保', value: 'insurance_expired' },
        { label: '未保养客户', value: 'maintenance_due' },
        { label: '过期权益', value: 'benefit_expired' },
        { label: '超期未跟进线索', value: 'lead_follow_up_overdue' }
      ]
    }
  },
  created() {
    this.getSummary()
    this.getWarningList()
    this.getTraceList()
  },
  methods: {
    getSummary() {
      getDistOpsWarningSummary().then(response => {
        this.summary = response.data || {}
      })
    },
    getWarningList() {
      this.warningLoading = true
      listDistOpsWarnings(this.warningQuery).then(response => {
        this.warningList = (response.data && response.data.records) || []
        this.warningTotal = (response.data && response.data.total) || 0
      }).finally(() => {
        this.warningLoading = false
      })
    },
    getTraceList() {
      this.traceLoading = true
      const payload = Object.assign({}, this.traceQuery, {
        beginTime: this.traceDateRange && this.traceDateRange.length ? this.traceDateRange[0] : '',
        endTime: this.traceDateRange && this.traceDateRange.length ? this.traceDateRange[1] : ''
      })
      listDistOpsTraces(payload).then(response => {
        this.traceList = (response.data && response.data.records) || []
        this.traceTotal = (response.data && response.data.total) || 0
      }).finally(() => {
        this.traceLoading = false
      })
    },
    handleWarningQuery() {
      this.warningQuery.pageNum = 1
      this.getWarningList()
    },
    resetWarningQuery() {
      this.warningQuery = buildWarningQuery()
      this.getWarningList()
    },
    handleTraceQuery() {
      this.traceQuery.pageNum = 1
      this.getTraceList()
    },
    resetTraceQuery() {
      this.traceQuery = buildTraceQuery()
      this.traceDateRange = []
      this.getTraceList()
    },
    handleRefreshWarnings() {
      this.warningLoading = true
      refreshDistOpsWarnings().then(() => {
        this.$message.success('预警扫描已完成')
        this.getSummary()
        this.getWarningList()
      }).finally(() => {
        this.warningLoading = false
      })
    },
    formatWarningType(type, warningName) {
      const item = this.warningTypeOptions.find(option => option.value === type)
      // 后端可能新增不在前端固定选项中的预警类型；优先使用记录自带名称，避免扩展类型显示为“-”。
      return (warningName && warningName.trim()) || (item && item.label) || type || '-'
    },
    formatDateTime(value, pattern) {
      if (!value) {
        return '-'
      }
      if (typeof value === 'string') {
        const normalized = value.replace('T', ' ').replace(/\.\d+$/, '')
        if (/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(normalized)) {
          if (pattern === '{m}-{d} {h}:{i}') {
            return normalized.slice(5, 16)
          }
          return normalized
        }
      }
      return this.parseTime ? this.parseTime(value, pattern) : value
    }
  }
}
</script>

<style lang="scss" scoped>
.ops-alert-page {
  .hero-panel {
    display: flex;
    justify-content: space-between;
    gap: 24px;
    padding: 24px 28px;
    margin-bottom: 18px;
    border-radius: 20px;
    background: linear-gradient(135deg, #1f2937 0%, #274060 48%, #4b6b96 100%);
    color: #fff;

    &__content {
      max-width: 820px;
    }

    &__eyebrow {
      margin-bottom: 10px;
      font-size: 13px;
      letter-spacing: 1px;
      color: rgba(255, 255, 255, 0.78);
    }

    &__title {
      margin: 0;
      font-size: 28px;
      line-height: 1.35;
      font-weight: 600;
    }

    &__desc {
      margin: 12px 0 0;
      line-height: 1.8;
      color: rgba(255, 255, 255, 0.88);
    }

    &__stats {
      display: grid;
      grid-template-columns: repeat(3, minmax(110px, 1fr));
      gap: 14px;
      min-width: 390px;
    }
  }

  .hero-stat {
    padding: 18px 16px;
    border-radius: 16px;
    background: rgba(255, 255, 255, 0.14);
    backdrop-filter: blur(8px);

    span {
      display: block;
      color: rgba(255, 255, 255, 0.8);
      font-size: 13px;
    }

    strong {
      display: block;
      margin-top: 8px;
      font-size: 30px;
      line-height: 1;
      font-weight: 700;
    }

    &__time {
      font-size: 24px;
    }
  }

  .summary-grid {
    display: grid;
    grid-template-columns: repeat(6, minmax(0, 1fr));
    gap: 16px;
    margin-bottom: 18px;
  }

  .summary-card {
    border-radius: 18px;

    .summary-label {
      font-size: 13px;
      color: #6b7280;
    }

    .summary-value {
      margin-top: 10px;
      font-size: 28px;
      line-height: 1.2;
      font-weight: 700;
      color: #111827;
    }

    &.accent-red {
      box-shadow: inset 0 0 0 1px rgba(239, 68, 68, 0.12);
    }

    &.accent-orange {
      box-shadow: inset 0 0 0 1px rgba(249, 115, 22, 0.12);
    }

    &.accent-blue {
      box-shadow: inset 0 0 0 1px rgba(59, 130, 246, 0.12);
    }

    &.accent-green {
      box-shadow: inset 0 0 0 1px rgba(16, 185, 129, 0.12);
    }

    &.accent-purple {
      box-shadow: inset 0 0 0 1px rgba(139, 92, 246, 0.12);
    }

    &.accent-slate {
      box-shadow: inset 0 0 0 1px rgba(71, 85, 105, 0.14);
    }
  }

  .panel-card {
    margin-bottom: 18px;
    border-radius: 18px;

    &__header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 16px;
      font-weight: 600;
      color: #111827;
    }
  }

  .trace-counts {
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
  }

  .filter-form {
    margin-bottom: 8px;
  }

  .info-cell {
    display: flex;
    flex-direction: column;
    gap: 4px;

    strong {
      color: #111827;
      font-weight: 600;
    }

    span {
      color: #6b7280;
      font-size: 12px;
      line-height: 1.6;
    }
  }

  .sub-cell {
    margin-top: 4px;
    color: #8b95a7;
    font-size: 12px;
  }

  @media (max-width: 1400px) {
    .summary-grid {
      grid-template-columns: repeat(3, minmax(0, 1fr));
    }
  }

  @media (max-width: 1200px) {
    .hero-panel {
      flex-direction: column;

      &__stats {
        min-width: 0;
      }
    }
  }

  @media (max-width: 768px) {
    .summary-grid {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }
  }
}
</style>
