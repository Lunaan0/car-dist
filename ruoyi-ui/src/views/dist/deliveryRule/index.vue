<template>
  <div class="app-container commission-rule-page">
    <div class="hero-panel">
      <div>
        <div class="hero-panel__eyebrow">全网统一配置中心</div>
        <h2 class="hero-panel__title">分佣规则、结算周期、提现门槛一次配置全网生效</h2>
        <p class="hero-panel__desc">
          覆盖新车、保险、配件、充电、售后五类业务，并支持门店 / 门店正式员工触发车辆交付服务费独立结算。
        </p>
      </div>
      <div class="hero-panel__stats">
        <div class="hero-stat">
          <span>业务规则</span>
          <strong>{{ form.businessRules.length }}</strong>
        </div>
        <div class="hero-stat">
          <span>结算周期</span>
          <strong>{{ settlementCycleLabel(form.settlementCycle) }}</strong>
        </div>
        <div class="hero-stat">
          <span>提现门槛</span>
          <strong>{{ amountText(form.withdrawThresholdYuan) }}</strong>
        </div>
      </div>
    </div>

    <el-alert
      title="保存后会立即更新后台规则中心与订单页交付服务费归属预览；正式员工一旦被打标，命中开关时将自动走无层级分佣规则。"
      type="info"
      :closable="false"
      class="page-alert"
    />

    <el-form ref="form" :model="form" :rules="rules" label-width="140px">
      <div class="config-grid">
        <el-card shadow="never" class="config-card">
          <div slot="header" class="config-card__header">
            <span>基础结算规则</span>
            <em>全网统一生效</em>
          </div>
          <el-form-item label="结算周期" prop="settlementCycle">
            <el-radio-group v-model="form.settlementCycle">
              <el-radio-button v-for="item in settlementCycleOptions" :key="item.value" :label="item.value">
                {{ item.label }}
              </el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="提现门槛" prop="withdrawThresholdYuan">
            <el-input-number v-model="form.withdrawThresholdYuan" :min="0" :precision="2" :step="100" controls-position="right" />
            <span class="form-suffix">元</span>
          </el-form-item>
          <div class="switch-stack">
            <div class="switch-item switch-item--master">
              <div>
                <strong>启用车辆交付服务费独立结算</strong>
                <p>开启后，符合条件的服务费按下方对象规则结算，不再走常规层级分佣。</p>
              </div>
              <el-switch v-model="form.deliveryFeeIndependentEnabled" />
            </div>
            <div v-if="!form.deliveryFeeIndependentEnabled" class="switch-dependency-hint">
              <i class="el-icon-info" />
              <span><strong>先开启上方总开关</strong>，门店和正式员工的独立结算规则才会生效。</span>
            </div>
            <div class="switch-item switch-item--dependent" :class="{ 'switch-item--disabled': !form.deliveryFeeIndependentEnabled }">
              <div>
                <strong>门店独立结算</strong>
                <p>门店命中交付服务费规则时独立结算，不再被上级截留分润。</p>
              </div>
              <el-switch v-model="form.storeIndependentEnabled" :disabled="!form.deliveryFeeIndependentEnabled" />
            </div>
            <div class="switch-item switch-item--dependent" :class="{ 'switch-item--disabled': !form.deliveryFeeIndependentEnabled }">
              <div>
                <strong>门店正式员工独立结算</strong>
                <p>后台手动打标为正式员工后，交付服务费直接归属员工本人。</p>
              </div>
              <el-switch v-model="form.storeEmployeeIndependentEnabled" :disabled="!form.deliveryFeeIndependentEnabled" />
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="config-card">
          <div slot="header" class="config-card__header">
            <span>车辆销售固定分佣与奖励</span>
            <em>{{ form.fixedNewCarCommissionEnabledFrom ? `自 ${form.fixedNewCarCommissionEnabledFrom} 生效` : '首次开启时由服务端记录生效时间' }}</em>
          </div>
          <div class="switch-item switch-item--compact">
            <div><strong>启用车辆销售固定金额规则</strong><p>新车、二手车和以租代购共用固定金额规则；关闭后共用下方车辆销售百分比分佣。</p></div>
            <el-switch v-model="form.fixedNewCarCommissionEnabled" />
          </div>
          <el-row :gutter="12">
            <el-col :span="12"><el-form-item label="业务员直推" prop="salesmanDirectRewardYuan"><el-input-number v-model="form.salesmanDirectRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" /><span class="form-suffix">元/单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="门店自营" prop="storeDirectRewardYuan"><el-input-number v-model="form.storeDirectRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" /><span class="form-suffix">元/单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="门店协作" prop="storeAssistRewardYuan"><el-input-number v-model="form.storeAssistRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" /><span class="form-suffix">元/单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="营销主管团队管理奖" prop="managerRewardYuan"><el-input-number v-model="form.managerRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" /><span class="form-suffix">元/有效订单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="省代分红" prop="provinceCarDividendYuan"><el-input-number v-model="form.provinceCarDividendYuan" :min="0" :precision="2" :step="100" controls-position="right" /><span class="form-suffix">元/单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="市代分红" prop="cityCarDividendYuan"><el-input-number v-model="form.cityCarDividendYuan" :min="0" :precision="2" :step="100" controls-position="right" /><span class="form-suffix">元/单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="区县代分红" prop="districtCarDividendYuan"><el-input-number v-model="form.districtCarDividendYuan" :min="0" :precision="2" :step="100" controls-position="right" /><span class="form-suffix">元/单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="主管目标单数" prop="managerTargetOrderCount"><el-input-number v-model="form.managerTargetOrderCount" :min="1" :precision="0" controls-position="right" /><span class="form-suffix">单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="门店奖励门槛" prop="storeMilestoneOrderCount"><el-input-number v-model="form.storeMilestoneOrderCount" :min="1" :precision="0" controls-position="right" /><span class="form-suffix">单</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="门店奖励" prop="storeMilestoneRewardYuan"><el-input-number v-model="form.storeMilestoneRewardYuan" :min="0" :precision="2" :step="1000" controls-position="right" /><span class="form-suffix">元</span></el-form-item></el-col>
          </el-row>
        </el-card>

        <el-card shadow="never" class="config-card">
          <div slot="header" class="config-card__header">
            <span>车主转介绍奖励</span>
            <em>奖励金额按元录入</em>
          </div>
          <div class="switch-item switch-item--compact">
            <div>
              <strong>启用自定义推荐奖励金额</strong>
              <p>关闭时使用默认金额；开启后使用下方配置的购车奖励和业务员/门店荐店奖励。</p>
            </div>
            <el-switch v-model="form.ownerReferralEnabled" />
          </div>
          <el-form-item label="下单奖励" prop="referralOrderRewardYuan">
            <el-input-number v-model="form.referralOrderRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" />
            <span class="form-suffix">元</span>
          </el-form-item>
          <el-form-item label="交付奖励" prop="referralDeliveryRewardYuan">
            <el-input-number v-model="form.referralDeliveryRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" />
            <span class="form-suffix">元</span>
          </el-form-item>
          <el-form-item label="免费车达标台数" prop="freeCarTargetCount">
            <el-input-number v-model="form.freeCarTargetCount" :min="1" :precision="0" controls-position="right" />
            <span class="form-suffix">台</span>
          </el-form-item>
          <el-form-item label="免费车补贴上限" prop="freeCarPriceLimitYuan">
            <el-input-number v-model="form.freeCarPriceLimitYuan" :min="0.01" :precision="2" :step="1000" controls-position="right" />
            <span class="form-suffix">元</span>
            <div class="form-help">赠车订单原价不变，超出上限及保险、税费等由用户承担。</div>
          </el-form-item>
          <el-form-item label="贷款结清累计成交台数" prop="loanSettlementTargetCount">
            <el-input-number v-model="form.loanSettlementTargetCount" :min="1" :precision="0" controls-position="right" />
            <span class="form-suffix">台</span>
          </el-form-item>
          <el-form-item label="贷款结清累计周期" prop="loanSettlementWindowMonths">
            <el-input-number v-model="form.loanSettlementWindowMonths" :min="1" :precision="0" controls-position="right" />
            <span class="form-suffix">月</span>
          </el-form-item>
          <el-form-item label="贷款结清车型价格上限" prop="loanSettlementCarPriceLimitYuan">
            <el-input-number v-model="form.loanSettlementCarPriceLimitYuan" :min="0.01" :precision="2" :step="1000" controls-position="right" />
            <span class="form-suffix">元</span>
          </el-form-item>
          <el-form-item label="业务员荐店奖励" prop="distributorStoreRewardYuan">
            <el-input-number v-model="form.distributorStoreRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" />
            <span class="form-suffix">元</span>
          </el-form-item>
          <el-form-item label="门店荐店奖励" prop="storeStoreRewardYuan">
            <el-input-number v-model="form.storeStoreRewardYuan" :min="0" :precision="2" :step="100" controls-position="right" />
            <span class="form-suffix">元</span>
          </el-form-item>
        </el-card>
      </div>

      <el-card shadow="never" class="config-card ratio-card">
        <div slot="header" class="config-card__header">
          <span>五类业务分佣比例</span>
          <em>每类业务六级分佣总和不能超过 100%</em>
        </div>
        <el-table :data="form.businessRules" border class="ratio-table">
          <el-table-column label="业务" min-width="140">
            <template slot-scope="{ row }">
              <div class="business-cell">
                <strong>{{ row.businessName }}</strong>
                <el-tag size="mini" :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '启用' : '停用' }}</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="启用" width="90" align="center">
            <template slot-scope="{ row }">
              <el-switch v-model="row.enabled" />
            </template>
          </el-table-column>
          <el-table-column v-for="item in levelColumns" :key="item.key" :label="item.label" min-width="130" align="center">
            <template slot-scope="{ row }">
              <el-input-number
                v-model="row.levelRates[item.key]"
                :min="0"
                :max="100"
                :precision="2"
                :step="0.5"
                controls-position="right"
                class="ratio-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="合计" width="110" align="center">
            <template slot-scope="{ row }">
              <span :class="['ratio-total', { danger: calcBusinessTotal(row) > 100 }]">
                {{ calcBusinessTotal(row).toFixed(2) }}%
              </span>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <div class="action-bar">
        <el-button type="primary" :disabled="saveButtonDisabled" @click="submitForm" v-hasPermi="['dist:deliveryRule:edit']">保存规则</el-button>
        <el-button @click="getConfig">重新加载</el-button>
      </div>
    </el-form>
  </div>
</template>

<script>
import { getDeliveryRule, updateDeliveryRule } from '@/api/dist/deliveryRule'
// 引入通用金额校验，与后端 DeliveryRuleConfigDTO 的 @NotNull @Min(0) 注解对齐
// 说明：表格内 levelRates 各层级比例已有 :min="0" :max="100" 输入限制，
//       合计列 danger 提示 + submitForm 拦截 + 后端比例校验形成多重保障
import { amountRule } from '@/utils/dist-form-rules'

const buildBusinessRules = () => ([
  {
    businessType: 'new_car',
    businessName: '新车',
    enabled: true,
    salesmanOrderRewardYuan: 0,
    levelRates: { headquartersRate: 0, provinceRate: 0, cityRate: 0, districtRate: 0, storeRate: 0, salesmanRate: 0 }
  },
  {
    businessType: 'accessory',
    businessName: '配件',
    enabled: true,
    salesmanOrderRewardYuan: 0,
    levelRates: { headquartersRate: 0, provinceRate: 0, cityRate: 0, districtRate: 0, storeRate: 0, salesmanRate: 0 }
  },
  {
    businessType: 'charging',
    businessName: '充电',
    enabled: true,
    salesmanOrderRewardYuan: 0,
    levelRates: { headquartersRate: 0, provinceRate: 0, cityRate: 0, districtRate: 0, storeRate: 0, salesmanRate: 0 }
  },
  {
    businessType: 'insurance',
    businessName: '保险',
    enabled: true,
    salesmanOrderRewardYuan: 0,
    levelRates: { headquartersRate: 0, provinceRate: 0, cityRate: 0, districtRate: 0, storeRate: 0, salesmanRate: 0 }
  },
  {
    businessType: 'after_sale',
    businessName: '售后',
    enabled: true,
    salesmanOrderRewardYuan: 0,
    levelRates: { headquartersRate: 0, provinceRate: 0, cityRate: 0, districtRate: 0, storeRate: 0, salesmanRate: 0 }
  }
])

const buildDefaultForm = () => ({
  deliveryFeeIndependentEnabled: false,
  storeIndependentEnabled: false,
  storeEmployeeIndependentEnabled: false,
  settlementCycle: 'monthly',
  withdrawThresholdYuan: 100,
  ownerReferralEnabled: false,
  referralOrderRewardYuan: 2000,
  referralDeliveryRewardYuan: 3000,
  freeCarTargetCount: 10,
  freeCarPriceLimitYuan: 110000,
  loanSettlementTargetCount: 10,
  loanSettlementWindowMonths: 36,
  loanSettlementCarPriceLimitYuan: 200000,
  distributorStoreRewardYuan: 10000,
  storeStoreRewardYuan: 30000,
  fixedNewCarCommissionEnabled: true,
  fixedNewCarCommissionEnabledFrom: '',
  salesmanDirectRewardYuan: 5000,
  storeDirectRewardYuan: 5000,
  storeAssistRewardYuan: 1000,
  managerRewardYuan: 1000,
  provinceCarDividendYuan: 500,
  cityCarDividendYuan: 500,
  districtCarDividendYuan: 500,
  managerTargetOrderCount: 3,
  storeMilestoneOrderCount: 10,
  storeMilestoneRewardYuan: 110000,
  businessRules: buildBusinessRules()
})

export default {
  name: 'DeliveryRuleConfig',
  data() {
    return {
      form: buildDefaultForm(),
      configLoaded: false,
      saveLoading: false,
      originalPayloadSnapshot: '',
      settlementCycleOptions: [
        { label: '按日', value: 'daily' },
        { label: '按周', value: 'weekly' },
        { label: '按月', value: 'monthly' },
        { label: '手动', value: 'manual' }
      ],
      levelColumns: [
        { label: '总部', key: 'headquartersRate' },
        { label: '省代', key: 'provinceRate' },
        { label: '市代', key: 'cityRate' },
        { label: '区县代', key: 'districtRate' },
        { label: '门店', key: 'storeRate' },
        { label: '业务员', key: 'salesmanRate' }
      ],
      // 表单校验：与后端 DeliveryRuleConfigDTO 的 @NotBlank/@NotNull/@Min(0) 注解对齐
      rules: {
        settlementCycle: [
          { required: true, message: '请选择结算周期', trigger: 'change' }
        ],
        // 提现门槛对应后端 withdrawThresholdCents @NotNull @Min(0)
        withdrawThresholdYuan: amountRule('提现门槛', { min: 0.01, allowZero: false }),
        // 奖励金额统一按分提交，页面以元录入。
        referralOrderRewardYuan: amountRule('下单奖励', { min: 0.01, allowZero: false }),
        referralDeliveryRewardYuan: amountRule('交付奖励', { min: 0.01, allowZero: false }),
        freeCarTargetCount: [{ required: true, type: 'number', min: 1, message: '免费车达标台数不能小于1', trigger: 'change' }],
        freeCarPriceLimitYuan: amountRule('免费车补贴上限', { min: 0.01, allowZero: false }),
        distributorStoreRewardYuan: amountRule('业务员荐店奖励', { min: 0, allowZero: true }),
        storeStoreRewardYuan: amountRule('门店荐店奖励', { min: 0, allowZero: true }),
        salesmanDirectRewardYuan: amountRule('业务员直推奖励', { min: 0, allowZero: true }),
        storeDirectRewardYuan: amountRule('门店自营奖励', { min: 0, allowZero: true }),
        storeAssistRewardYuan: amountRule('门店协作奖励', { min: 0, allowZero: true }),
        managerRewardYuan: amountRule('营销主管团队管理奖', { min: 0, allowZero: true }),
        provinceCarDividendYuan: amountRule('省代分红', { min: 0, allowZero: true }),
        cityCarDividendYuan: amountRule('市代分红', { min: 0, allowZero: true }),
        districtCarDividendYuan: amountRule('区县代分红', { min: 0, allowZero: true }),
        managerTargetOrderCount: [{ required: true, type: 'number', min: 1, message: '主管目标单数不能小于1', trigger: 'change' }],
        storeMilestoneOrderCount: [{ required: true, type: 'number', min: 1, message: '门店奖励门槛不能小于1', trigger: 'change' }],
        storeMilestoneRewardYuan: amountRule('门店里程碑奖励', { min: 0, allowZero: true })
      }
    }
  },
  computed: {
    hasFormChanged() {
      return this.configLoaded && this.serializePayload(this.buildPayload()) !== this.originalPayloadSnapshot
    },
    saveButtonDisabled() {
      return !this.configLoaded || this.saveLoading || !this.hasFormChanged
    }
  },
  created() {
    this.getConfig()
  },
  methods: {
    getConfig() {
      this.configLoaded = false
      getDeliveryRule().then(response => {
        this.form = this.normalizeForm(response.data || {})
        this.originalPayloadSnapshot = this.serializePayload(this.buildPayload())
        this.configLoaded = true
      })
    },
    normalizeForm(data) {
      const base = buildDefaultForm()
      const incomingMap = {}
      ;(data.businessRules || []).forEach(item => {
        incomingMap[item.businessType] = item
      })
      base.businessRules = base.businessRules.map(item => {
        const current = incomingMap[item.businessType] || {}
        return {
          businessType: item.businessType,
          // 业务名称由 businessType 唯一决定。不能让旧系统参数中已损坏的展示文字覆盖页面内置中文。
          businessName: item.businessName,
          enabled: current.enabled !== undefined ? current.enabled : item.enabled,
          salesmanOrderRewardYuan: this.fenToYuanNumber(current.salesmanOrderRewardCents, item.salesmanOrderRewardYuan),
          levelRates: Object.assign({}, item.levelRates, current.levelRates || {})
        }
      })
      return Object.assign({}, base, {
        deliveryFeeIndependentEnabled: !!data.deliveryFeeIndependentEnabled,
        storeIndependentEnabled: !!data.storeIndependentEnabled,
        storeEmployeeIndependentEnabled: !!data.storeEmployeeIndependentEnabled,
        settlementCycle: data.settlementCycle || base.settlementCycle,
        withdrawThresholdYuan: this.fenToYuanNumber(data.withdrawThresholdCents, base.withdrawThresholdYuan),
        ownerReferralEnabled: !!data.ownerReferralEnabled,
        referralOrderRewardYuan: this.fenToYuanNumber(data.referralOrderRewardCents, base.referralOrderRewardYuan),
        referralDeliveryRewardYuan: this.fenToYuanNumber(data.referralDeliveryRewardCents, base.referralDeliveryRewardYuan),
        freeCarTargetCount: Number(data.freeCarTargetCount || base.freeCarTargetCount),
        freeCarPriceLimitYuan: this.fenToYuanNumber(data.freeCarPriceLimitCents, base.freeCarPriceLimitYuan),
        loanSettlementTargetCount: Number(data.loanSettlementTargetCount || base.loanSettlementTargetCount),
        loanSettlementWindowMonths: Number(data.loanSettlementWindowMonths || base.loanSettlementWindowMonths),
        loanSettlementCarPriceLimitYuan: this.fenToYuanNumber(data.loanSettlementCarPriceLimitCents, base.loanSettlementCarPriceLimitYuan),
        distributorStoreRewardYuan: this.fenToYuanNumber(data.distributorStoreRewardCents !== undefined ? data.distributorStoreRewardCents : data.referralStoreRewardCents, base.distributorStoreRewardYuan),
        storeStoreRewardYuan: this.fenToYuanNumber(data.storeStoreRewardCents, base.storeStoreRewardYuan),
        fixedNewCarCommissionEnabled: data.fixedNewCarCommissionEnabled !== false,
        fixedNewCarCommissionEnabledFrom: data.fixedNewCarCommissionEnabledFrom || '',
        salesmanDirectRewardYuan: this.fenToYuanNumber(data.salesmanDirectRewardCents, base.salesmanDirectRewardYuan),
        storeDirectRewardYuan: this.fenToYuanNumber(data.storeDirectRewardCents, base.storeDirectRewardYuan),
        storeAssistRewardYuan: this.fenToYuanNumber(data.storeAssistRewardCents, base.storeAssistRewardYuan),
        managerRewardYuan: this.fenToYuanNumber(data.managerRewardCents, base.managerRewardYuan),
        provinceCarDividendYuan: this.fenToYuanNumber(data.provinceCarDividendCents, base.provinceCarDividendYuan),
        cityCarDividendYuan: this.fenToYuanNumber(data.cityCarDividendCents, base.cityCarDividendYuan),
        districtCarDividendYuan: this.fenToYuanNumber(data.districtCarDividendCents, base.districtCarDividendYuan),
        managerTargetOrderCount: Number(data.managerTargetOrderCount || base.managerTargetOrderCount),
        storeMilestoneOrderCount: Number(data.storeMilestoneOrderCount || base.storeMilestoneOrderCount),
        storeMilestoneRewardYuan: this.fenToYuanNumber(data.storeMilestoneRewardCents, base.storeMilestoneRewardYuan),
        businessRules: base.businessRules
      })
    },
    submitForm() {
      if (this.saveButtonDisabled) {
        return
      }
      this.$refs.form.validate(valid => {
        if (!valid) {
          return
        }
        const invalidRule = this.form.businessRules.find(item => this.calcBusinessTotal(item) > 100)
        if (invalidRule) {
          this.$modal.msgError(`${invalidRule.businessName}业务分佣总比例不能超过100%`)
          return
        }
        this.saveLoading = true
        updateDeliveryRule(this.buildPayload()).then(() => {
          this.$modal.msgSuccess('保存成功')
          this.getConfig()
        }).finally(() => {
          this.saveLoading = false
        })
      })
    },
    buildPayload() {
      return {
        deliveryFeeIndependentEnabled: this.form.deliveryFeeIndependentEnabled,
        storeIndependentEnabled: this.form.storeIndependentEnabled,
        storeEmployeeIndependentEnabled: this.form.storeEmployeeIndependentEnabled,
        settlementCycle: this.form.settlementCycle,
        withdrawThresholdCents: this.yuanToFen(this.form.withdrawThresholdYuan),
        ownerReferralEnabled: this.form.ownerReferralEnabled,
        referralOrderRewardCents: this.yuanToFen(this.form.referralOrderRewardYuan),
        referralDeliveryRewardCents: this.yuanToFen(this.form.referralDeliveryRewardYuan),
        freeCarTargetCount: this.form.freeCarTargetCount,
        freeCarPriceLimitCents: this.yuanToFen(this.form.freeCarPriceLimitYuan),
        loanSettlementTargetCount: this.form.loanSettlementTargetCount,
        loanSettlementWindowMonths: this.form.loanSettlementWindowMonths,
        loanSettlementCarPriceLimitCents: this.yuanToFen(this.form.loanSettlementCarPriceLimitYuan),
        // 旧字段继续跟随业务员荐店奖励，避免旧客户端保存时覆盖新规则。
        referralStoreRewardCents: this.yuanToFen(this.form.distributorStoreRewardYuan),
        distributorStoreRewardCents: this.yuanToFen(this.form.distributorStoreRewardYuan),
        storeStoreRewardCents: this.yuanToFen(this.form.storeStoreRewardYuan),
        fixedNewCarCommissionEnabled: this.form.fixedNewCarCommissionEnabled,
        fixedNewCarCommissionEnabledFrom: this.form.fixedNewCarCommissionEnabledFrom || undefined,
        salesmanDirectRewardCents: this.yuanToFen(this.form.salesmanDirectRewardYuan),
        storeDirectRewardCents: this.yuanToFen(this.form.storeDirectRewardYuan),
        storeAssistRewardCents: this.yuanToFen(this.form.storeAssistRewardYuan),
        managerRewardCents: this.yuanToFen(this.form.managerRewardYuan),
        provinceCarDividendCents: this.yuanToFen(this.form.provinceCarDividendYuan),
        cityCarDividendCents: this.yuanToFen(this.form.cityCarDividendYuan),
        districtCarDividendCents: this.yuanToFen(this.form.districtCarDividendYuan),
        managerTargetOrderCount: this.form.managerTargetOrderCount,
        storeMilestoneOrderCount: this.form.storeMilestoneOrderCount,
        storeMilestoneRewardCents: this.yuanToFen(this.form.storeMilestoneRewardYuan),
        businessRules: this.form.businessRules.map(item => ({
          businessType: item.businessType,
          businessName: item.businessName,
          enabled: item.enabled,
          salesmanOrderRewardCents: item.businessType === 'new_car' ? this.yuanToFen(item.salesmanOrderRewardYuan) : 0,
          levelRates: Object.assign({}, item.levelRates)
        }))
      }
    },
    calcBusinessTotal(row) {
      const rates = row.levelRates || {}
      const values = ['headquartersRate', 'provinceRate', 'cityRate', 'districtRate', 'storeRate', 'salesmanRate']
      return values.reduce((sum, key) => sum + Number(rates[key] || 0), 0)
    },
    settlementCycleLabel(value) {
      const item = this.settlementCycleOptions.find(option => option.value === value)
      return item ? item.label : '-'
    },
    amountText(value) {
      return `¥${Number(value || 0).toFixed(2)}`
    },
    yuanToFen(value) {
      return Math.round(Number(value || 0) * 100)
    },
    serializePayload(payload) {
      return JSON.stringify(payload)
    },
    fenToYuanNumber(value, fallback) {
      if (value === undefined || value === null || value === '') {
        return fallback
      }
      return Number((Number(value) / 100).toFixed(2))
    }
  }
}
</script>

<style scoped>
.commission-rule-page {
  padding-bottom: 24px;
}

.hero-panel {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  padding: 24px 28px;
  margin-bottom: 16px;
  border-radius: 20px;
  background: linear-gradient(135deg, #0f3f8c 0%, #1f6fe5 55%, #66a6ff 100%);
  color: #fff;
}

.hero-panel__eyebrow {
  font-size: 12px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  opacity: 0.72;
}

.hero-panel__title {
  margin: 8px 0 10px;
  font-size: 28px;
  line-height: 1.3;
}

.hero-panel__desc {
  max-width: 760px;
  margin: 0;
  opacity: 0.88;
  line-height: 1.7;
}

.hero-panel__stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(120px, 1fr));
  gap: 12px;
  min-width: 360px;
}

.hero-stat {
  padding: 18px 16px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.14);
  backdrop-filter: blur(8px);
}

.hero-stat span {
  display: block;
  font-size: 12px;
  opacity: 0.8;
}

.hero-stat strong {
  display: block;
  margin-top: 10px;
  font-size: 24px;
  font-weight: 700;
}

.page-alert {
  margin-bottom: 16px;
}

.config-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.config-card {
  border-radius: 18px;
  border: 1px solid #e7edf5;
}

.config-card__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
}

.config-card__header em {
  font-style: normal;
  color: #909399;
  font-size: 12px;
}

.form-suffix {
  margin-left: 10px;
  color: #606266;
}

.switch-stack {
  display: grid;
  gap: 12px;
}

.switch-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 14px 16px;
  border-radius: 14px;
  background: #f7f9fc;
}

.switch-item--master {
  padding: 16px;
  border: 1px solid #e1e8f0;
  background: #f4f8fd;
}

.switch-item--master strong {
  font-size: 14px;
}

.switch-item--dependent {
  padding-left: 18px;
  border: 1px solid #edf0f4;
  background: #fff;
}

.switch-item--disabled {
  background: #f8f9fb;
}

.switch-item--disabled strong,
.switch-item--disabled p {
  color: #a0a7b1;
}

.switch-dependency-hint {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: -2px 2px 0;
  color: #7b8592;
  font-size: 12px;
  line-height: 1.5;
}

.switch-dependency-hint i {
  color: #8c99a8;
  font-size: 14px;
}

.switch-dependency-hint strong {
  color: #606b79;
  font-weight: 600;
}

.switch-item strong {
  display: block;
  margin-bottom: 6px;
  color: #303133;
}

.switch-item p {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}

.switch-item--compact {
  margin-bottom: 18px;
}

.ratio-card {
  margin-bottom: 16px;
}

.ratio-table ::v-deep .el-input-number {
  width: 100%;
}

.business-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.ratio-total {
  font-weight: 600;
  color: #2f6df6;
}

.ratio-total.danger {
  color: #e45656;
}

.action-bar {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

@media screen and (max-width: 1200px) {
  .hero-panel {
    flex-direction: column;
  }

  .hero-panel__stats {
    min-width: 0;
  }

  .config-grid {
    grid-template-columns: 1fr;
  }
}

@media screen and (max-width: 768px) {
  .hero-panel {
    padding: 20px;
  }

  .hero-panel__title {
    font-size: 22px;
  }

  .hero-panel__stats {
    grid-template-columns: 1fr;
  }

  .switch-item {
    align-items: flex-start;
    flex-direction: column;
  }

  .action-bar {
    justify-content: stretch;
  }

  .action-bar .el-button {
    flex: 1;
  }
}
</style>
