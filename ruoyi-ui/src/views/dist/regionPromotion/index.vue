<template>
  <div class="app-container region-promotion-page">
    <el-card shadow="never" class="config-card">
      <div slot="header" class="card-header"><span>区域公司资格门槛</span><el-button type="primary" size="mini" icon="el-icon-check" @click="saveConfig" v-hasPermi="['dist:regionPromotion:config']">保存规则</el-button></div>
      <el-form :inline="true" :model="config" size="small">
        <el-form-item label="区县门槛"><el-input-number v-model="config.districtThreshold" :min="1" controls-position="right" /></el-form-item>
        <el-form-item label="市级门槛"><el-input-number v-model="config.cityThreshold" :min="1" controls-position="right" /></el-form-item>
        <el-form-item label="省级门槛"><el-input-number v-model="config.provinceThreshold" :min="1" controls-position="right" /></el-form-item>
      </el-form>
      <div class="hint">已提交申请使用提交时规则快照；已通过申请不因后续规则调整回退。</div>
    </el-card>
    <el-card shadow="never">
      <div class="toolbar"><el-select v-model="query.status" clearable size="small" placeholder="全部状态" @change="load"><el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" /></el-select><el-select v-model="query.targetLevel" clearable size="small" placeholder="全部级别" @change="load"><el-option v-for="item in levels" :key="item.value" :label="item.label" :value="item.value" /></el-select><el-button icon="el-icon-refresh" size="small" @click="load">刷新</el-button></div>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column label="来源门店" prop="sourceStoreId" width="110" />
        <el-table-column label="申请级别" width="120"><template slot-scope="scope">{{ levelLabel(scope.row.targetLevel) }}</template></el-table-column>
        <el-table-column label="目标区域" min-width="220"><template slot-scope="scope">{{ areaLabel(scope.row) }}</template></el-table-column>
        <el-table-column label="门槛" prop="thresholdStoreCount" width="80" />
        <el-table-column label="规则版本" prop="ruleVersion" min-width="150" show-overflow-tooltip />
        <el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="mini" :type="statusType(scope.row.status)">{{ statusLabel(scope.row.status) }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="180" fixed="right"><template slot-scope="scope"><el-button v-if="scope.row.status === 'pending'" type="text" size="mini" @click="openAudit(scope.row)" v-hasPermi="['dist:regionPromotion:audit']">审核</el-button><span v-else class="muted">-</span></template></el-table-column>
      </el-table>
    </el-card>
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
import { approveRegionPromotionApplication, getRegionPromotionBindingOptions, getRegionPromotionConfig, listRegionPromotionApplications, rejectRegionPromotionApplication, saveRegionPromotionConfig } from '@/api/dist/regionPromotion'
export default {
  name: 'DistRegionPromotion',
  data() { return { loading: false, rows: [], config: { districtThreshold: 6, cityThreshold: 9, provinceThreshold: 12 }, query: { status: undefined, targetLevel: undefined }, statuses: [{ label: '待审核', value: 'pending' }, { label: '已通过', value: 'approved' }, { label: '已驳回', value: 'rejected' }, { label: '已撤销', value: 'cancelled' }, { label: '已失效', value: 'invalidated' }], levels: [{ label: '区县分公司', value: 'district' }, { label: '市级分公司', value: 'city' }, { label: '省级分公司', value: 'province' }], auditVisible: false, audit: { row: null, companyId: undefined, agentUserId: undefined, reason: '' }, options: { companies: [], agents: [] } } },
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
    load() { this.loading = true; listRegionPromotionApplications(this.query).then(r => { this.rows = r.data || [] }).finally(() => { this.loading = false }) },
    saveConfig() { saveRegionPromotionConfig(this.config).then(() => { this.$modal.msgSuccess('资格门槛已保存'); this.loadConfig() }) },
    openAudit(row) { this.audit = { row, companyId: undefined, agentUserId: undefined, reason: '' }; this.options = { companies: [], agents: [] }; this.auditVisible = true; getRegionPromotionBindingOptions(row.id).then(r => { this.options = r.data || { companies: [], agents: [] } }) },
    approve() { if (!this.audit.companyId || !this.audit.agentUserId) return this.$modal.msgError('请选择分公司和代理账号'); approveRegionPromotionApplication(this.audit.row.id, { companyId: this.audit.companyId, agentUserId: this.audit.agentUserId, reason: this.audit.reason }).then(() => { this.$modal.msgSuccess('申请已通过'); this.auditVisible = false; this.load() }) },
    reject() { this.$prompt('请填写驳回原因', '驳回申请', { inputValue: this.audit.reason || '资料需要补充' }).then(({ value }) => rejectRegionPromotionApplication(this.audit.row.id, value)).then(() => { this.$modal.msgSuccess('申请已驳回'); this.auditVisible = false; this.load() }).catch(() => {}) },
    levelLabel(v) { return (this.levels.find(item => item.value === v) || {}).label || v },
    statusLabel(v) { return (this.statuses.find(item => item.value === v) || {}).label || v },
    statusType(v) { return v === 'approved' ? 'success' : (v === 'rejected' || v === 'invalidated' ? 'danger' : 'warning') },
    areaLabel(row) { return [row.provinceName, row.cityName, row.districtName].filter(Boolean).join(' / ') }
  }
}
</script>

<style scoped>
.region-promotion-page { min-height: calc(100vh - 84px); background: #f5f7fa; }.config-card { margin-bottom: 14px; }.card-header, .toolbar { display: flex; align-items: center; justify-content: space-between; }.toolbar { justify-content: flex-start; gap: 10px; margin-bottom: 12px; }.hint, .muted { color: #909399; font-size: 12px; }.el-input-number { width: 150px; }.el-select { width: 170px; }
</style>
