<template>
  <div class="app-container ops-page">
    <div class="page-heading">
      <div>
        <h2>代理运营配置</h2>
        <p>设置业务超时预警时限，并维护股权期权参考估值</p>
      </div>
    </div>

    <el-row :gutter="12" class="summary-row">
      <el-col :span="6">
        <div class="summary-item">
          <span class="summary-label">SLA 规则</span>
          <div class="summary-value">{{ sla.length }} <small>项</small></div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="summary-item">
          <span class="summary-label">已启用</span>
          <div class="summary-value">{{ enabledSlaCount }} <small>项</small></div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="summary-item">
          <span class="summary-label">最长预警时限</span>
          <div class="summary-value">{{ longestSlaDuration }}</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="summary-item">
          <span class="summary-label">当前参考单价</span>
          <div class="summary-value summary-price">
            <template v-if="currentValuation">{{ formatPrice(currentValuation.referenceUnitPrice) }} <small>{{ currencyLabel(currentValuation.currency) }}</small></template>
            <small v-else>暂无生效估值</small>
          </div>
        </div>
      </el-col>
    </el-row>

    <el-card shadow="never" class="section-card sla-card">
      <div slot="header" class="section-heading">
        <b>业务 SLA 规则</b>
        <span class="section-note">每 5 分钟扫描；业务状态推进后自动关闭当前预警，历史记录继续留存</span>
      </div>
      <el-table :data="sla" v-loading="loading" class="sla-table">
        <el-table-column label="规则名称" prop="ruleName" min-width="340" />
        <el-table-column label="业务类型" width="150">
          <template slot-scope="s">{{ businessTypeLabel(s.row.businessType) }}</template>
        </el-table-column>
        <el-table-column label="当前阶段" width="150">
          <template slot-scope="s">{{ stageLabel(s.row.stageCode) }}</template>
        </el-table-column>
        <el-table-column label="阈值（分钟）" width="190">
          <template slot-scope="s">
            <el-input-number v-model="s.row.thresholdMinutes" :min="1" :max="525600" size="small" controls-position="right" />
          </template>
        </el-table-column>
        <el-table-column label="启用" width="110" align="center">
          <template slot-scope="s">
            <el-switch v-model="s.row.enabled" active-value="1" inactive-value="0" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="center">
          <template slot-scope="s">
            <el-button type="text" @click="saveSla(s.row)" v-hasPermi="['dist:agentOps:edit']">保存</el-button>
          </template>
        </el-table-column>
        <template slot="empty">
          <span>{{ loading ? '正在加载规则…' : '暂无 SLA 规则' }}</span>
        </template>
      </el-table>
    </el-card>

    <el-card shadow="never" class="section-card valuation-card">
      <div slot="header" class="section-heading valuation-heading">
        <div>
          <b>股权期权参考估值</b>
          <span class="disclaimer">仅供参考，不构成收益承诺</span>
        </div>
      </div>
      <div class="subsection-title">发布新估值</div>
      <el-form ref="valuationForm" :model="valuation" :rules="valuationRules" label-position="top" size="small" class="valuation-form">
        <el-row :gutter="12" type="flex" align="bottom">
          <el-col :span="4">
            <el-form-item label="估值日" prop="valuationDate">
              <el-date-picker v-model="valuation.valuationDate" type="date" value-format="yyyy-MM-dd" placeholder="选择估值日" class="full-width" />
            </el-form-item>
          </el-col>
          <el-col :span="4">
            <el-form-item label="参考单价" prop="referenceUnitPrice">
              <el-input-number v-model="valuation.referenceUnitPrice" :min="0" :precision="6" controls-position="right" class="full-width" />
            </el-form-item>
          </el-col>
          <el-col :span="3">
            <el-form-item label="币种" prop="currency">
              <el-select v-model="valuation.currency" class="full-width">
                <el-option label="人民币" value="CNY" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="说明" prop="valuationNote">
              <el-input v-model="valuation.valuationNote" maxlength="200" show-word-limit placeholder="补充估值说明（选填）" />
            </el-form-item>
          </el-col>
          <el-col :span="5" class="publish-col">
            <el-form-item>
              <el-button type="primary" :loading="savingValuation" @click="saveValuation" v-hasPermi="['dist:agentOps:valuation']">发布新估值</el-button>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>

      <div class="subsection-title history-title">估值记录</div>
      <el-table :data="valuations" v-loading="loading" class="valuation-table">
        <el-table-column label="估值日" prop="valuationDate" width="180" />
        <el-table-column label="参考单价" min-width="180">
          <template slot-scope="s">{{ formatPrice(s.row.referenceUnitPrice) }}</template>
        </el-table-column>
        <el-table-column label="币种" width="150">
          <template slot-scope="s">{{ currencyLabel(s.row.currency) }}</template>
        </el-table-column>
        <el-table-column label="说明" prop="valuationNote" min-width="240">
          <template slot-scope="s">{{ s.row.valuationNote || '—' }}</template>
        </el-table-column>
        <el-table-column label="当前生效" width="140">
          <template slot-scope="s">
            <el-tag :type="s.row.enabled === '1' ? 'success' : 'info'" size="small">{{ s.row.enabled === '1' ? '是' : '否' }}</el-tag>
          </template>
        </el-table-column>
        <template slot="empty">
          <span>{{ loading ? '正在加载估值记录…' : '暂无估值记录' }}</span>
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<script>
import { listAgentSla, saveAgentSla, listEquityValuation, saveEquityValuation } from '@/api/dist/agentOps'

export default {
  name: 'DistAgentOps',
  data() {
    return {
      loading: false,
      savingValuation: false,
      sla: [],
      valuations: [],
      valuation: {
        valuationDate: '',
        referenceUnitPrice: 0,
        // 页面显示中文币种名称，接口仍使用稳定的 ISO 币种代码。
        currency: 'CNY',
        valuationNote: '',
        enabled: '1'
      },
      valuationRules: {
        valuationDate: [{ required: true, message: '请选择估值日', trigger: 'change' }],
        referenceUnitPrice: [{ required: true, message: '请输入参考单价', trigger: 'change' }],
        currency: [{ required: true, message: '请选择币种', trigger: 'change' }]
      }
    }
  },
  computed: {
    enabledSlaCount() {
      return this.sla.filter(rule => rule.enabled === '1').length
    },
    longestSlaDuration() {
      const minutes = this.sla.reduce((max, rule) => Math.max(max, Number(rule.thresholdMinutes) || 0), 0)
      if (!minutes) return '—'
      if (minutes % 60 === 0) return `${minutes / 60} 小时`
      return `${minutes} 分钟`
    },
    currentValuation() {
      return this.valuations.find(item => item.enabled === '1')
    }
  },
  created() {
    this.load()
  },
  methods: {
    load() {
      this.loading = true
      Promise.all([listAgentSla(), listEquityValuation()]).then(([slaResponse, valuationResponse]) => {
        this.sla = slaResponse.data || []
        this.valuations = valuationResponse.data || []
      }).finally(() => {
        this.loading = false
      })
    },
    businessTypeLabel(value) {
      return ({ new_car: '新车订单', finance: '金融', insurance: '保险', license: '牌证', accessory: '配件', charging: '充电', after_sale: '售后' })[value] || value || '—'
    },
    stageLabel(value) {
      return ({ stagnant: '未推进', review: '审核', issue: '待出单', processing: '办理中', shipment: '待发货', unfinished: '未完成', dispatch: '待派单' })[value] || value || '—'
    },
    currencyLabel(value) {
      return value === 'CNY' ? '人民币' : (value || '—')
    },
    formatPrice(value) {
      if (value === null || value === undefined || value === '') return '—'
      const number = Number(value)
      return Number.isFinite(number) ? number.toFixed(6) : value
    },
    saveSla(row) {
      saveAgentSla(row).then(() => this.$modal.msgSuccess('SLA 已保存'))
    },
    saveValuation() {
      this.$refs.valuationForm.validate(valid => {
        if (!valid || this.savingValuation) return
        this.savingValuation = true
        saveEquityValuation(this.valuation).then(() => {
          this.$modal.msgSuccess('参考估值已发布')
          this.load()
        }).finally(() => {
          this.savingValuation = false
        })
      })
    }
  }
}
</script>

<style scoped>
.ops-page {
  min-height: calc(100vh - 84px);
  background: #f5f7fa;
}

.page-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 0 0 16px;
}

.page-heading h2 {
  margin: 0;
  color: #303133;
  font-size: 20px;
  font-weight: 600;
  line-height: 28px;
}

.page-heading p {
  margin: 4px 0 0;
  color: #909399;
  font-size: 13px;
  line-height: 20px;
}

.summary-row {
  margin-bottom: 14px;
}

.summary-item {
  min-height: 74px;
  padding: 12px 16px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 4px;
}

.summary-label {
  color: #909399;
  font-size: 12px;
}

.summary-value {
  margin-top: 5px;
  color: #303133;
  font-size: 20px;
  line-height: 26px;
}

.summary-value small {
  color: #606266;
  font-size: 13px;
  font-weight: 400;
}

.summary-price {
  font-size: 17px;
}

.section-card {
  margin-bottom: 14px;
  border-color: #ebeef5;
}

.section-heading {
  display: flex;
  align-items: center;
  min-height: 22px;
}

.section-heading b {
  color: #303133;
  font-size: 15px;
  font-weight: 600;
}

.section-note {
  margin-left: 14px;
  color: #909399;
  font-size: 12px;
  font-weight: 400;
}

.disclaimer {
  margin-left: 12px;
  color: #b88230;
  font-size: 12px;
  font-weight: 400;
}

.subsection-title {
  margin: 0 0 10px;
  color: #606266;
  font-size: 13px;
  font-weight: 600;
}

.valuation-form {
  margin-bottom: 4px;
}

.valuation-form .el-form-item {
  margin-bottom: 8px;
}

.valuation-form .el-form-item__label {
  padding-bottom: 4px;
  color: #606266;
  line-height: 20px;
}

.full-width {
  width: 100%;
}

.publish-col .el-form-item {
  margin-bottom: 8px;
}

.history-title {
  margin-top: 6px;
  padding-top: 12px;
  border-top: 1px solid #ebeef5;
}

.sla-table /deep/ th,
.valuation-table /deep/ th {
  color: #606266;
  font-weight: 500;
  background: #f5f7fa;
}

.sla-table /deep/ td,
.valuation-table /deep/ td,
.sla-table /deep/ th,
.valuation-table /deep/ th {
  padding: 8px 0;
}

@media (max-width: 1200px) {
  .summary-row .el-col {
    margin-bottom: 8px;
  }

  .section-note {
    margin-left: 0;
    margin-top: 4px;
  }
}
</style>
