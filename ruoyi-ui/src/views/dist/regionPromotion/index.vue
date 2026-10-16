<template>
  <div class="app-container region-promotion-page">
    <el-card shadow="never" class="config-card">
      <div slot="header" class="card-header"><div><span class="card-title">区域公司资格规则</span><span class="card-subtitle">门店用直推并已签约的有效门店数，申请所在区域的代理资格</span></div><el-button type="primary" size="mini" icon="el-icon-check" @click="saveConfig" v-hasPermi="['dist:regionPromotion:config']">保存规则</el-button></div>
      <el-alert class="business-alert" type="info" :closable="false" show-icon>
        <template slot="title"><div class="business-title">这项业务怎么运作</div><div class="business-copy">门店只能申请自己门店档案所在的区县、市或省。系统只统计该门店直接推荐、已签约且未被其他申请占用的门店；达到对应门槛后提交申请，后台审核通过才会绑定分公司主体和代理账号。资格按“区县 → 市级 → 省级”逐级升级，已有同级或更高级代理时不能重复申请。</div></template>
      </el-alert>
      <div class="rule-steps"><div class="rule-step"><span class="step-index">1</span><div><b>产生有效推荐</b><p>被推荐门店完成签约，才计入资格进度。</p></div></div><div class="rule-step"><span class="step-index">2</span><div><b>提交申请并预占名额</b><p>提交时冻结所需门店，避免同一门店被重复兑换。</p></div></div><div class="rule-step"><span class="step-index">3</span><div><b>审核通过后生效</b><p>绑定对应区域主体和代理账号，已通过资格不会因门槛调整回退。</p></div></div></div>
      <div class="rule-snapshot-title">当前生效门槛</div>
      <div class="rule-snapshot"><span>区县资格：<b>{{ config.districtThreshold }} 家</b></span><span>市级资格：<b>{{ config.cityThreshold }} 家</b></span><span>省级资格：<b>{{ config.provinceThreshold }} 家</b></span></div>
      <el-form :inline="true" :model="config" size="small">
        <el-form-item><span slot="label">区县门槛<el-tooltip content="申请当前门店所在区县代理资格所需的有效推荐门店数" placement="top"><i class="el-icon-question label-help" /></el-tooltip></span><el-input-number v-model="config.districtThreshold" :min="1" controls-position="right" /></el-form-item>
        <el-form-item><span slot="label">市级门槛<el-tooltip content="申请当前门店所在城市代理资格所需的有效推荐门店数" placement="top"><i class="el-icon-question label-help" /></el-tooltip></span><el-input-number v-model="config.cityThreshold" :min="1" controls-position="right" /></el-form-item>
        <el-form-item><span slot="label">省级门槛<el-tooltip content="申请当前门店所在省份代理资格所需的有效推荐门店数" placement="top"><i class="el-icon-question label-help" /></el-tooltip></span><el-input-number v-model="config.provinceThreshold" :min="1" controls-position="right" /></el-form-item>
      </el-form>
      <div class="hint">门槛可独立设置，不要求区县、市、省级之间递增。申请提交后会保存当时的规则版本，后续改规则只影响新申请。</div>
    </el-card>
    <el-card shadow="never">
      <div class="table-head"><div><div class="table-title">区域资格申请台账</div><div class="table-tip">目标区域不是自由选择项，由申请门店当前省、市、区县档案自动带出。</div></div><el-button icon="el-icon-refresh" size="small" :loading="loading" @click="load">刷新</el-button></div>
      <div class="toolbar"><el-select v-model="query.status" clearable size="small" placeholder="全部状态" @change="handleFilterChange"><el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" /></el-select><el-select v-model="query.targetLevel" clearable size="small" placeholder="全部级别" @change="handleFilterChange"><el-option v-for="item in levels" :key="item.value" :label="item.label" :value="item.value" /></el-select></div>
      <el-table v-loading="loading" :data="rows" border empty-text="暂无区域资格申请">
        <el-table-column label="来源门店" prop="sourceStoreId" width="100" />
        <el-table-column label="申请级别" width="120"><template slot-scope="scope">{{ levelLabel(scope.row.targetLevel) }}</template></el-table-column>
        <el-table-column label="目标区域" min-width="220"><template slot-scope="scope"><span>{{ areaLabel(scope.row) }}</span><div class="secondary-text">门店所在区域</div></template></el-table-column>
        <el-table-column label="资格进度" min-width="150" align="center"><template slot-scope="scope"><span class="progress-primary">{{ scope.row.progressText || progressText(scope.row) }}</span><div class="secondary-text">需 {{ scope.row.thresholdStoreCount || 0 }} 家</div></template></el-table-column>
        <el-table-column label="规则快照" min-width="210" show-overflow-tooltip><template slot-scope="scope"><span>{{ (scope.row.ruleSnapshot && scope.row.ruleSnapshot.displayText) || readableRule(scope.row) }}</span><div class="secondary-text">{{ (scope.row.ruleSnapshot && scope.row.ruleSnapshot.targetText) || targetRuleText(scope.row) }}</div></template></el-table-column>
        <el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="mini" :type="statusType(scope.row.status)">{{ statusLabel(scope.row.status) }}</el-tag></template></el-table-column>
        <el-table-column label="提交时间" width="160"><template slot-scope="scope">{{ parseTime(scope.row.submittedAt) || '-' }}</template></el-table-column>
        <el-table-column label="操作" width="250" fixed="right"><template slot-scope="scope"><el-button type="text" size="mini" icon="el-icon-view" @click="openDetail(scope.row)" v-hasPermi="['dist:regionPromotion:list']">详情</el-button><el-button v-if="scope.row.status === 'pending'" type="text" size="mini" icon="el-icon-check" @click="openAudit(scope.row)" v-hasPermi="['dist:regionPromotion:audit']">审核</el-button><el-button v-if="scope.row.status === 'pending'" type="text" size="mini" class="danger" icon="el-icon-refresh-left" @click="cancel(scope.row)" v-hasPermi="['dist:regionPromotion:audit']">撤回</el-button></template></el-table-column>
      </el-table>
      <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="load" />
    </el-card>
    <el-drawer title="区域资格申请详情" :visible.sync="detailVisible" size="520px" append-to-body><div v-loading="detailLoading" class="drawer-content"><template v-if="detail.application"><el-descriptions :column="1" border size="small"><el-descriptions-item label="来源门店">{{ detail.application.storeName || detail.application.sourceStoreId || '-' }}</el-descriptions-item><el-descriptions-item label="申请级别">{{ levelLabel(detail.application.targetLevel) }}</el-descriptions-item><el-descriptions-item label="目标区域">{{ areaLabel(detail.application) }}</el-descriptions-item><el-descriptions-item label="资格进度"><span class="progress-primary">{{ detail.application.progressText || progressText(detail.application) }}</span></el-descriptions-item><el-descriptions-item label="数量明细"><div>本次要求：{{ progressValue(detail.application, 'requiredCount', detail.application.thresholdStoreCount) }} 家</div><div>当前可用：{{ progressValue(detail.application, 'currentEligibleCount') }} 家</div><div>已预占：{{ progressValue(detail.application, 'reservedCount', detail.application.reservedStoreCount) }} 家</div><div>已兑换：{{ progressValue(detail.application, 'consumedCount') }} 家</div><div>已释放：{{ progressValue(detail.application, 'releasedCount') }} 家</div></el-descriptions-item><el-descriptions-item label="规则快照"><div>{{ (detail.application.ruleSnapshot && detail.application.ruleSnapshot.displayText) || readableRule(detail.application) }}</div><div class="secondary-text">{{ (detail.application.ruleSnapshot && detail.application.ruleSnapshot.targetText) || targetRuleText(detail.application) }}</div><div class="rule-id">原始编号：{{ detail.application.ruleVersion || '未记录' }}</div></el-descriptions-item><el-descriptions-item label="分公司主体">{{ detail.application.targetCompanyName || detail.application.targetCompanyId || '尚未绑定' }}</el-descriptions-item><el-descriptions-item label="代理账号">{{ detail.application.agentName || detail.application.agentUserId || '尚未绑定' }}</el-descriptions-item><el-descriptions-item label="状态"><el-tag size="mini" :type="statusType(detail.application.status)">{{ statusLabel(detail.application.status) }}</el-tag></el-descriptions-item><el-descriptions-item v-if="detail.application.decisionReason" label="处理意见">{{ detail.application.decisionReason }}</el-descriptions-item></el-descriptions><div class="timeline-title">处理记录</div><el-timeline v-if="(detail.logs || []).length"><el-timeline-item v-for="log in detail.logs" :key="log.id" :timestamp="parseTime(log.createTime)">{{ statusLabel(log.toStatus) }}：{{ log.reason || '-' }}</el-timeline-item></el-timeline><el-empty v-else :image-size="64" description="暂无处理记录" /></template><el-empty v-else-if="!detailLoading" description="暂无详情数据" /></div></el-drawer>
    <el-dialog title="审核区域公司资格申请" :visible.sync="auditVisible" width="560px" append-to-body>
      <el-form :model="audit" label-width="105px" size="small">
        <el-form-item label="目标区域">{{ areaLabel(audit.row || {}) }}</el-form-item>
        <el-form-item label="分公司"><el-select v-model="audit.companyId" filterable placeholder="请选择已维护分公司"><el-option v-for="item in options.companies" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="代理账号"><el-select v-model="audit.agentUserId" filterable placeholder="请选择已绑定该公司的账号"><el-option v-for="item in filteredAgents" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="审批备注"><el-input v-model="audit.reason" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="auditVisible = false">取消</el-button><el-button type="danger" plain @click="reject">驳回</el-button><el-button type="primary" @click="approve">通过</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { approveRegionPromotionApplication, cancelRegionPromotionApplication, getRegionPromotionBindingOptions, getRegionPromotionConfig, getRegionPromotionDetail, listRegionPromotionApplications, rejectRegionPromotionApplication, saveRegionPromotionConfig } from '@/api/dist/regionPromotion'
export default {
  name: 'DistRegionPromotion',
  data() { return { loading: false, rows: [], total: 0, config: { districtThreshold: 6, cityThreshold: 9, provinceThreshold: 12 }, query: { status: undefined, targetLevel: undefined, pageNum: 1, pageSize: 20 }, statuses: [{ label: '待审核', value: 'pending' }, { label: '已通过', value: 'approved' }, { label: '已驳回', value: 'rejected' }, { label: '已撤销', value: 'cancelled' }, { label: '已失效', value: 'invalidated' }], levels: [{ label: '区县分公司', value: 'district' }, { label: '市级分公司', value: 'city' }, { label: '省级分公司', value: 'province' }], detailVisible: false, detailLoading: false, detail: {}, auditVisible: false, audit: { row: null, companyId: undefined, agentUserId: undefined, reason: '' }, options: { companies: [], agents: [] } } },
  computed: {
    filteredAgents() {
      if (!this.audit.companyId) return []
      return this.options.agents.filter(item => String(item.companyId) === String(this.audit.companyId))
    }
  },
  watch: {
    'audit.companyId'() {
      if (!this.filteredAgents.some(item => item.id === this.audit.agentUserId)) this.audit.agentUserId = undefined
    }
  },
  created() { this.loadConfig(); this.load() },
  methods: {
    loadConfig() { getRegionPromotionConfig().then(r => { this.config = { ...this.config, ...(r.data || {}) } }) },
    load() { this.loading = true; listRegionPromotionApplications(this.query).then(r => { const data = r.data || {}; this.rows = data.records || []; this.total = Number(data.total || 0) }).finally(() => { this.loading = false }) },
    handleFilterChange() { this.query.pageNum = 1; this.load() },
    saveConfig() { saveRegionPromotionConfig(this.config).then(() => { this.$modal.msgSuccess('资格门槛已保存'); this.loadConfig() }) },
    openAudit(row) { this.audit = { row, companyId: undefined, agentUserId: undefined, reason: '' }; this.options = { companies: [], agents: [] }; this.auditVisible = true; getRegionPromotionBindingOptions(row.id).then(r => { this.options = r.data || { companies: [], agents: [] } }) },
    openDetail(row) { this.detailVisible = true; this.detail = {}; this.detailLoading = true; getRegionPromotionDetail(row.id).then(r => { this.detail = r.data || {} }).catch(() => this.$modal.msgError('详情加载失败，请稍后重试')).finally(() => { this.detailLoading = false }) },
    approve() { if (!this.audit.companyId || !this.audit.agentUserId) return this.$modal.msgError('请选择分公司和代理账号'); approveRegionPromotionApplication(this.audit.row.id, { companyId: this.audit.companyId, agentUserId: this.audit.agentUserId, reason: this.audit.reason }).then(() => { this.$modal.msgSuccess('申请已通过'); this.auditVisible = false; this.load() }) },
    reject() { this.$prompt('请填写驳回原因', '驳回申请', { inputValue: this.audit.reason || '资料需要补充' }).then(({ value }) => rejectRegionPromotionApplication(this.audit.row.id, value)).then(() => { this.$modal.msgSuccess('申请已驳回'); this.auditVisible = false; this.load() }).catch(() => {}) },
    cancel(row) { this.$prompt('请填写撤回原因', '撤回申请', { inputPlaceholder: '请输入撤回原因', inputValidator: value => value && value.trim() ? true : '撤回原因不能为空' }).then(({ value }) => cancelRegionPromotionApplication(row.id, value.trim())).then(() => { this.$modal.msgSuccess('申请已撤回，预占门店已释放'); this.load() }).catch(() => {}) },
    levelLabel(v) { return (this.levels.find(item => item.value === v) || {}).label || v },
    statusLabel(v) { return (this.statuses.find(item => item.value === v) || {}).label || v },
    statusType(v) { return v === 'approved' ? 'success' : (v === 'rejected' || v === 'invalidated' ? 'danger' : 'warning') },
    areaLabel(row) { return [row.provinceName, row.cityName, row.districtName].filter(Boolean).join(' / ') },
    progressValue(row, key, fallback) { return row && row.progress && row.progress[key] !== undefined ? row.progress[key] : (fallback || 0) },
    progressText(row) {
      const required = this.progressValue(row, 'requiredCount', row && row.thresholdStoreCount)
      if (row && row.status === 'pending') return `已锁定 ${this.progressValue(row, 'reservedCount', row.reservedStoreCount)} / ${required} 家`
      if (row && row.status === 'approved') return `已兑换 ${this.progressValue(row, 'consumedCount')} / ${required} 家`
      if (row && ['rejected', 'cancelled', 'invalidated'].includes(row.status)) return `已释放 ${this.progressValue(row, 'releasedCount')} / ${required} 家`
      return `当前可用 ${this.progressValue(row, 'currentEligibleCount')} 家 / 需 ${required} 家`
    },
    readableRule(row) { const match = String(row && row.ruleVersion || '').match(/^REGION-PROMOTION-(\d+)-(\d+)-(\d+)$/i); return match ? `区县 ${match[1]} 家 · 市级 ${match[2]} 家 · 省级 ${match[3]} 家` : `历史规则版本：${row && row.ruleVersion || '未记录'}` },
    targetRuleText(row) { return `${this.levelLabel(row && row.targetLevel)}资格，需要 ${row && row.thresholdStoreCount || 0} 家` }
  }
}
</script>

<style scoped>
.region-promotion-page { min-height: calc(100vh - 84px); background: #f5f7fa; }.config-card { margin-bottom: 14px; }.card-header, .table-head, .toolbar { display: flex; align-items: center; justify-content: space-between; }.card-title, .table-title { color: #303133; font-size: 16px; font-weight: 600; }.card-subtitle, .table-tip, .secondary-text { display: block; margin-top: 4px; color: #909399; font-size: 12px; font-weight: 400; }.business-alert { margin: 4px 0 16px; }.business-title { color: #303133; font-weight: 600; }.business-copy { margin-top: 4px; color: #606266; line-height: 21px; white-space: normal; }.rule-steps { display: flex; gap: 24px; margin: 0 0 14px; padding: 12px 14px; border: 1px solid #ebeef5; background: #fafbfd; }.rule-step { display: flex; flex: 1; gap: 9px; min-width: 0; }.step-index { flex: 0 0 22px; width: 22px; height: 22px; border-radius: 50%; background: #409eff; color: #fff; font-size: 12px; line-height: 22px; text-align: center; }.rule-step b { color: #303133; font-size: 13px; }.rule-step p { margin: 4px 0 0; color: #909399; font-size: 12px; line-height: 18px; }.rule-snapshot-title { margin: 14px 0 8px; color: #606266; font-size: 13px; font-weight: 600; }.rule-snapshot { display: flex; flex-wrap: wrap; gap: 24px; margin-bottom: 14px; padding: 10px 14px; border: 1px solid #ebeef5; background: #fafbfd; color: #606266; font-size: 13px; }.rule-snapshot b { color: #303133; font-weight: 600; }.progress-primary { color: #303133; font-weight: 600; }.rule-id { margin-top: 5px; color: #909399; font-size: 12px; }.hint, .muted { color: #909399; font-size: 12px; line-height: 20px; }.label-help { margin-left: 3px; color: #909399; cursor: help; }.table-head { margin-bottom: 12px; }.toolbar { justify-content: flex-start; gap: 10px; margin-bottom: 12px; }.el-input-number { width: 150px; }.el-select { width: 170px; }.danger { color: #f56c6c; }.drawer-content { min-height: 240px; padding: 4px 20px 28px; background: #f7f8fa; }.timeline-title { margin: 22px 2px 12px; padding-bottom: 9px; border-bottom: 1px solid #ebeef5; color: #303133; font-size: 15px; font-weight: 600; }.drawer-content /deep/ .el-descriptions__label { width: 108px; color: #606266; background: #fafbfd; }.drawer-content /deep/ .el-descriptions__content { color: #303133; line-height: 20px; word-break: break-word; }.drawer-content /deep/ .el-timeline-item__content { color: #303133; line-height: 20px; word-break: break-word; }.drawer-content /deep/ .el-timeline-item__timestamp { color: #909399; font-size: 12px; }
@media (max-width: 900px) { .rule-steps { gap: 12px; } }
@media (max-width: 680px) { .card-header, .table-head { align-items: flex-start; gap: 12px; }.card-subtitle, .table-tip { line-height: 18px; }.rule-steps { flex-direction: column; gap: 12px; }.region-promotion-page /deep/ .el-dialog { width: calc(100vw - 24px) !important; margin-top: 8vh !important; } }
</style>
