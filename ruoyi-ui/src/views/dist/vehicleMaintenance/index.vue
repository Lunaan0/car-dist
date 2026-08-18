<template>
  <div class="app-container maintenance-page">
    <div class="page-head">
      <div>
        <div class="page-title">车辆保养计划</div>
        <div class="page-subtitle">维护人工登记里程、厂家规则和客户提醒记录</div>
      </div>
    </div>

    <el-tabs v-model="activeTab" @tab-click="handleTabChange">
      <el-tab-pane label="车辆计划" name="plans">
        <el-form :model="query" inline size="small" class="filter-form">
          <el-form-item label="车辆/客户"><el-input v-model.trim="query.keyword" clearable placeholder="客户、手机号、VIN、车牌" @keyup.enter.native="searchPlans" /></el-form-item>
          <el-form-item label="车型"><el-select v-model="query.modelId" clearable filterable placeholder="全部车型" @change="handleQueryModelChange"><el-option v-for="item in models" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
          <el-form-item label="版本"><el-select v-model="query.variantId" clearable filterable placeholder="全部版本"><el-option v-for="item in queryVariants" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
          <el-form-item label="计划状态"><el-select v-model="query.planStatus" clearable placeholder="全部状态"><el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="searchPlans">查询</el-button><el-button icon="el-icon-refresh" @click="resetPlans">重置</el-button></el-form-item>
        </el-form>

        <el-table v-loading="planLoading" :data="plans" border>
          <el-table-column label="车辆" min-width="190"><template slot-scope="s"><div class="primary-cell">{{ vehicleName(s.row) }}</div><div class="secondary-cell">{{ s.row.plateNo || s.row.vin || '-' }}</div></template></el-table-column>
          <el-table-column label="客户" min-width="140"><template slot-scope="s"><div>{{ s.row.customerName || '-' }}</div><div class="secondary-cell">{{ s.row.customerPhone || '-' }}</div></template></el-table-column>
          <el-table-column label="登记里程" width="150" align="right"><template slot-scope="s"><div class="number-cell">{{ formatKm(s.row.currentMileageKm) }}</div><div class="secondary-cell">{{ sourceText(s.row.mileageSource) }} {{ formatTime(s.row.mileageUpdateTime) }}</div></template></el-table-column>
          <el-table-column label="目标 / 剩余" width="150" align="right"><template slot-scope="s"><div class="number-cell">{{ formatKm(s.row.targetMileageKm) }}</div><div :class="remainingClass(s.row.remainingMileageKm)">{{ remainingText(s.row.remainingMileageKm) }}</div></template></el-table-column>
          <el-table-column prop="cycleNo" label="周期" width="70" align="center" />
          <el-table-column label="状态" width="115"><template slot-scope="s"><el-tag size="mini" :type="statusMeta(s.row.planStatus).type">{{ statusMeta(s.row.planStatus).label }}</el-tag></template></el-table-column>
          <el-table-column label="自动提醒" width="115"><template slot-scope="s"><span>{{ Number(s.row.maintenanceEnabled) === 1 ? `${s.row.maintenanceKmBefore} km` : '车主已关闭' }}</span></template></el-table-column>
          <el-table-column label="操作" width="330" fixed="right"><template slot-scope="s"><el-button v-hasPermi="['dist:vehicleMaintenance:mileage']" type="text" size="mini" @click="openMileage(s.row)">更新里程</el-button><el-button v-hasPermi="['dist:vehicleMaintenance:edit']" type="text" size="mini" @click="openPlan(s.row)">调整计划</el-button><el-button v-hasPermi="['dist:vehicleMaintenance:remind']" type="text" size="mini" @click="openReminder(s.row)">立即提醒</el-button><el-button v-hasPermi="['dist:vehicleMaintenance:history']" type="text" size="mini" @click="openHistory(s.row)">操作历史</el-button></template></el-table-column>
        </el-table>
        <pagination v-show="planTotal > 0" :total="planTotal" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="loadPlans" />
      </el-tab-pane>

      <el-tab-pane label="厂家规则" name="rules">
        <div class="toolbar"><el-input v-model.trim="ruleQuery.keyword" clearable size="small" placeholder="车型或版本" style="width:240px" @keyup.enter.native="loadRules" /><el-select v-model="ruleQuery.enabled" clearable size="small" placeholder="全部状态" style="width:130px"><el-option label="启用" :value="true" /><el-option label="停用" :value="false" /></el-select><el-button size="small" icon="el-icon-search" @click="loadRules">查询</el-button><el-button v-hasPermi="['dist:vehicleMaintenance:ruleEdit']" type="primary" size="small" icon="el-icon-plus" @click="openRule()">新增规则</el-button></div>
        <el-table v-loading="ruleLoading" :data="rules" border>
          <el-table-column prop="modelName" label="车型" min-width="150" /><el-table-column prop="variantName" label="版本" min-width="170" />
          <el-table-column label="首保目标" width="130" align="right"><template slot-scope="s">{{ formatKm(s.row.firstMaintenanceMileageKm) }}</template></el-table-column>
          <el-table-column label="后续间隔" width="130" align="right"><template slot-scope="s">{{ formatKm(s.row.regularIntervalKm) }}</template></el-table-column>
          <el-table-column prop="ruleVersion" label="版本号" width="90" align="center" />
          <el-table-column label="状态" width="90"><template slot-scope="s"><el-tag size="mini" :type="s.row.enabled ? 'success' : 'info'">{{ s.row.enabled ? '启用' : '停用' }}</el-tag></template></el-table-column>
          <el-table-column prop="updateTime" label="更新时间" width="165" /><el-table-column label="操作" width="80"><template slot-scope="s"><el-button v-hasPermi="['dist:vehicleMaintenance:ruleEdit']" type="text" size="mini" @click="openRule(s.row)">编辑</el-button></template></el-table-column>
        </el-table>
        <pagination v-show="ruleTotal > 0" :total="ruleTotal" :page.sync="ruleQuery.pageNum" :limit.sync="ruleQuery.pageSize" @pagination="loadRules" />
      </el-tab-pane>

      <el-tab-pane label="提醒记录" name="events">
        <el-table v-loading="eventLoading" :data="events" border>
          <el-table-column prop="eventTime" label="提醒时间" width="165" />
          <el-table-column label="车辆" min-width="185"><template slot-scope="s"><div class="primary-cell">{{ vehicleName(s.row) }}</div><div class="secondary-cell">{{ s.row.plateNo || s.row.vin || '-' }}</div></template></el-table-column>
          <el-table-column label="客户" min-width="135"><template slot-scope="s"><div>{{ s.row.customerName || '-' }}</div><div class="secondary-cell">{{ s.row.customerPhone || '-' }}</div></template></el-table-column>
          <el-table-column label="来源" width="100"><template slot-scope="s"><el-tag size="mini" :type="s.row.eventType === 'auto_reminder' ? 'success' : 'warning'">{{ s.row.eventType === 'auto_reminder' ? '自动提醒' : '人工提醒' }}</el-tag></template></el-table-column>
          <el-table-column label="里程 / 目标" width="145" align="right"><template slot-scope="s"><div>{{ formatKm(s.row.currentMileageKm) }}</div><div class="secondary-cell">{{ formatKm(s.row.targetMileageKm) }}</div></template></el-table-column>
          <el-table-column label="分发状态" width="115"><template slot-scope="s"><el-tag size="mini" :type="dispatchMeta(s.row.dispatchStatus).type">{{ dispatchMeta(s.row.dispatchStatus).label }}</el-tag></template></el-table-column>
          <el-table-column label="站内消息" width="100"><template slot-scope="s">{{ s.row.appPushTitle ? '已生成' : '未生成' }}</template></el-table-column>
          <el-table-column label="短信" min-width="135"><template slot-scope="s"><div>{{ channelText(s.row.smsAttempted, s.row.smsSuccess) }}</div><div class="secondary-cell text-ellipsis" :title="s.row.smsMessage">{{ s.row.smsMessage || '-' }}</div></template></el-table-column>
          <el-table-column label="微信" min-width="135"><template slot-scope="s"><div>{{ channelText(s.row.wechatAttempted, s.row.wechatSuccess) }}</div><div class="secondary-cell text-ellipsis" :title="s.row.wechatMessage">{{ s.row.wechatMessage || '-' }}</div></template></el-table-column>
          <el-table-column prop="reason" label="提醒原因" min-width="180" show-overflow-tooltip />
        </el-table>
        <pagination v-show="eventTotal > 0" :total="eventTotal" :page.sync="eventQuery.pageNum" :limit.sync="eventQuery.pageSize" @pagination="loadReminderEvents" />
      </el-tab-pane>
    </el-tabs>

    <el-dialog :title="mileageForm.correction ? '纠正车辆里程' : '更新车辆里程'" :visible.sync="mileageOpen" width="520px" append-to-body><el-form ref="mileageForm" :model="mileageForm" :rules="mileageRules" label-width="110px"><el-form-item label="当前里程" prop="currentMileageKm"><el-input-number v-model="mileageForm.currentMileageKm" :min="0" :max="3000000" controls-position="right" style="width:100%" /></el-form-item><el-form-item label="纠正里程"><el-switch v-model="mileageForm.correction" /></el-form-item><el-form-item v-if="mileageForm.correction" label="纠正原因" prop="reason"><el-input v-model.trim="mileageForm.reason" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item></el-form><div slot="footer"><el-button @click="mileageOpen=false">取消</el-button><el-button type="primary" @click="submitMileage">保存</el-button></div></el-dialog>
    <el-dialog title="调整车辆保养计划" :visible.sync="planOpen" width="520px" append-to-body><el-form ref="planForm" :model="planForm" :rules="planRules" label-width="110px"><el-form-item label="目标里程" prop="targetMileageKm"><el-input-number v-model="planForm.targetMileageKm" :min="1" :max="3000000" controls-position="right" style="width:100%" /></el-form-item><el-form-item label="计划状态" prop="planStatus"><el-select v-model="planForm.planStatus" style="width:100%"><el-option v-for="item in editableStatuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item label="调整原因" prop="reason"><el-input v-model.trim="planForm.reason" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item></el-form><div slot="footer"><el-button @click="planOpen=false">取消</el-button><el-button type="primary" @click="submitPlan">保存</el-button></div></el-dialog>
    <el-dialog title="立即发送保养提醒" :visible.sync="reminderOpen" width="500px" append-to-body><el-alert title="该操作不受车主里程阈值限制，站内消息会立即进入发送队列。" type="warning" :closable="false" show-icon /><el-form ref="reminderForm" :model="reminderForm" :rules="reminderRules" label-width="90px" class="dialog-form"><el-form-item label="提醒原因" prop="reason"><el-input v-model.trim="reminderForm.reason" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item></el-form><div slot="footer"><el-button @click="reminderOpen=false">取消</el-button><el-button type="primary" @click="submitReminder">确认发送</el-button></div></el-dialog>
    <el-dialog title="厂家保养规则" :visible.sync="ruleOpen" width="560px" append-to-body><el-form ref="ruleForm" :model="ruleForm" :rules="ruleRules" label-width="110px"><el-form-item label="车型" prop="modelId"><el-select v-model="ruleForm.modelId" filterable style="width:100%" :disabled="!!ruleForm.id" @change="loadRuleVariants"><el-option v-for="item in models" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item><el-form-item label="车型版本" prop="variantId"><el-select v-model="ruleForm.variantId" filterable style="width:100%" :disabled="!!ruleForm.id"><el-option v-for="item in ruleVariants" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item><el-form-item label="首保目标" prop="firstMaintenanceMileageKm"><el-input-number v-model="ruleForm.firstMaintenanceMileageKm" :min="1" :max="3000000" controls-position="right" style="width:100%" /></el-form-item><el-form-item label="后续间隔" prop="regularIntervalKm"><el-input-number v-model="ruleForm.regularIntervalKm" :min="1" :max="3000000" controls-position="right" style="width:100%" /></el-form-item><el-form-item label="启用"><el-switch v-model="ruleForm.enabled" /></el-form-item><el-form-item label="规则说明"><el-input v-model.trim="ruleForm.remark" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item></el-form><div slot="footer"><el-button @click="ruleOpen=false">取消</el-button><el-button type="primary" @click="submitRule">保存</el-button></div></el-dialog>
    <el-drawer title="车辆计划操作历史" :visible.sync="historyOpen" size="640px" append-to-body><div class="history-body"><el-timeline v-if="history.length"><el-timeline-item v-for="item in history" :key="item.id" :timestamp="item.createTime"><div class="history-title">{{ eventText(item.eventType) }}</div><div class="secondary-cell">里程 {{ valueText(item.beforeMileageKm) }} → {{ valueText(item.afterMileageKm) }}，目标 {{ valueText(item.beforeTargetMileageKm) }} → {{ valueText(item.afterTargetMileageKm) }}</div><div v-if="item.reason" class="history-reason">{{ item.reason }}</div></el-timeline-item></el-timeline><el-empty v-else description="暂无操作记录" /></div></el-drawer>
  </div>
</template>

<script>
import { listCarModels, listCarVariants } from '@/api/dist/car'
import { listMaintenancePlans, listMaintenancePlanEvents, listMaintenanceReminderEvents, updateMaintenanceMileage, updateMaintenancePlan, sendMaintenanceReminder, listMaintenanceRules, saveMaintenanceRule } from '@/api/dist/vehicleMaintenance'

const STATUS_OPTIONS = [{ value: 'pending_confirmation', label: '待确认', type: 'warning' }, { value: 'active', label: '生效', type: 'success' }, { value: 'suspended', label: '暂停', type: 'info' }, { value: 'completed', label: '完成', type: '' }]
export default {
  name: 'VehicleMaintenancePlan',
  data() {
    return {
      activeTab: 'plans', models: [], queryVariants: [], ruleVariants: [],
      planLoading: false, plans: [], planTotal: 0, query: { pageNum: 1, pageSize: 10, keyword: '', modelId: undefined, variantId: undefined, planStatus: undefined },
      ruleLoading: false, rules: [], ruleTotal: 0, ruleQuery: { pageNum: 1, pageSize: 10, keyword: '', enabled: undefined },
      eventLoading: false, events: [], eventTotal: 0, eventQuery: { pageNum: 1, pageSize: 20 },
      mileageOpen: false, mileagePlanId: null, mileageForm: {}, planOpen: false, planId: null, planForm: {}, reminderOpen: false, reminderPlanId: null, reminderForm: {}, ruleOpen: false, ruleForm: {}, historyOpen: false, history: [],
      statusOptions: STATUS_OPTIONS, editableStatuses: STATUS_OPTIONS.filter(item => item.value !== 'pending_confirmation'),
      mileageRules: { currentMileageKm: [{ required: true, message: '请输入当前里程', trigger: 'change' }], reason: [{ validator: (rule, value, done) => this.mileageForm.correction && !value ? done(new Error('纠正里程必须填写原因')) : done(), trigger: 'blur' }] },
      planRules: { targetMileageKm: [{ required: true, message: '请输入目标里程', trigger: 'change' }], planStatus: [{ required: true, message: '请选择计划状态', trigger: 'change' }], reason: [{ required: true, message: '请输入调整原因', trigger: 'blur' }] },
      reminderRules: { reason: [{ required: true, message: '请输入提醒原因', trigger: 'blur' }] },
      ruleRules: { modelId: [{ required: true, message: '请选择车型', trigger: 'change' }], variantId: [{ required: true, message: '请选择车型版本', trigger: 'change' }], firstMaintenanceMileageKm: [{ required: true, message: '请输入首保目标', trigger: 'change' }], regularIntervalKm: [{ required: true, message: '请输入后续间隔', trigger: 'change' }] }
    }
  },
  created() { this.loadModels(); this.loadPlans() },
  methods: {
    loadModels() { listCarModels({ pageNum: 1, pageSize: 1000 }).then(res => { this.models = (res.data || {}).records || [] }) },
    loadPlans() { this.planLoading = true; listMaintenancePlans(this.query).then(res => { const page = res.data || {}; this.plans = page.records || []; this.planTotal = page.total || 0 }).finally(() => { this.planLoading = false }) },
    searchPlans() { this.query.pageNum = 1; this.loadPlans() },
    resetPlans() { this.query = { pageNum: 1, pageSize: 10, keyword: '', modelId: undefined, variantId: undefined, planStatus: undefined }; this.queryVariants = []; this.loadPlans() },
    handleQueryModelChange(id) { this.query.variantId = undefined; this.queryVariants = []; if (id) listCarVariants(id).then(res => { this.queryVariants = res.data || [] }) },
    handleTabChange(tab) { if (tab.name === 'rules') this.loadRules(); if (tab.name === 'events') this.loadReminderEvents() },
    loadRules() { this.ruleLoading = true; listMaintenanceRules(this.ruleQuery).then(res => { const page = res.data || {}; this.rules = page.records || []; this.ruleTotal = page.total || 0 }).finally(() => { this.ruleLoading = false }) },
    loadReminderEvents() { this.eventLoading = true; listMaintenanceReminderEvents(this.eventQuery).then(res => { const page = res.data || {}; this.events = page.records || []; this.eventTotal = page.total || 0 }).finally(() => { this.eventLoading = false }) },
    openMileage(row) { this.mileagePlanId = row.id; this.mileageForm = { currentMileageKm: row.currentMileageKm, correction: false, reason: '', version: row.version }; this.mileageOpen = true; this.$nextTick(() => this.$refs.mileageForm && this.$refs.mileageForm.clearValidate()) },
    submitMileage() { this.$refs.mileageForm.validate(ok => { if (!ok) return; updateMaintenanceMileage(this.mileagePlanId, this.mileageForm).then(() => { this.$modal.msgSuccess('车辆里程已更新'); this.mileageOpen = false; this.loadPlans() }) }) },
    openPlan(row) { this.planId = row.id; this.planForm = { targetMileageKm: row.targetMileageKm, planStatus: row.planStatus === 'pending_confirmation' ? 'active' : row.planStatus, reason: '', version: row.version }; this.planOpen = true; this.$nextTick(() => this.$refs.planForm && this.$refs.planForm.clearValidate()) },
    submitPlan() { this.$refs.planForm.validate(ok => { if (!ok) return; updateMaintenancePlan(this.planId, this.planForm).then(() => { this.$modal.msgSuccess('车辆保养计划已更新'); this.planOpen = false; this.loadPlans() }) }) },
    openReminder(row) { if (row.currentMileageKm == null || row.targetMileageKm == null) return this.$modal.msgWarning('请先录入当前里程和目标里程'); this.reminderPlanId = row.id; this.reminderForm = { requestId: this.requestId(), reason: '' }; this.reminderOpen = true },
    submitReminder() { this.$refs.reminderForm.validate(ok => { if (!ok) return; sendMaintenanceReminder(this.reminderPlanId, this.reminderForm).then(() => { this.$modal.msgSuccess('提醒已进入发送队列'); this.reminderOpen = false; this.loadPlans() }) }) },
    openHistory(row) { this.historyOpen = true; this.history = []; listMaintenancePlanEvents(row.id, { pageNum: 1, pageSize: 100 }).then(res => { this.history = (res.data || {}).records || [] }) },
    openRule(row) { this.ruleVariants = []; this.ruleForm = row ? { id: row.id, modelId: row.modelId, variantId: row.variantId, firstMaintenanceMileageKm: row.firstMaintenanceMileageKm, regularIntervalKm: row.regularIntervalKm, enabled: row.enabled, remark: row.remark } : { id: null, modelId: null, variantId: null, firstMaintenanceMileageKm: 5000, regularIntervalKm: 5000, enabled: true, remark: '' }; this.ruleOpen = true; if (this.ruleForm.modelId) this.loadRuleVariants(this.ruleForm.modelId, true); this.$nextTick(() => this.$refs.ruleForm && this.$refs.ruleForm.clearValidate()) },
    loadRuleVariants(modelId, preserve) { if (!preserve) this.ruleForm.variantId = null; this.ruleVariants = []; if (modelId) listCarVariants(modelId).then(res => { this.ruleVariants = res.data || [] }) },
    submitRule() { this.$refs.ruleForm.validate(ok => { if (!ok) return; const payload = Object.assign({}, this.ruleForm); delete payload.modelId; saveMaintenanceRule(payload).then(() => { this.$modal.msgSuccess('厂家规则已保存，新版本仅影响后续计划'); this.ruleOpen = false; this.loadRules() }) }) },
    vehicleName(row) { return [row.modelName, row.variantName].filter(Boolean).join(' ') || '未命名车辆' },
    statusMeta(value) { return STATUS_OPTIONS.find(item => item.value === value) || { label: value || '-', type: 'info' } },
    formatKm(value) { return value == null ? '-' : `${Number(value).toLocaleString('zh-CN')} km` },
    remainingText(value) { if (value == null) return '待录入'; return value < 0 ? `已超出 ${Math.abs(value).toLocaleString('zh-CN')} km` : `剩余 ${Number(value).toLocaleString('zh-CN')} km` },
    remainingClass(value) { return value != null && value <= 0 ? 'remaining overdue' : 'remaining' },
    sourceText(value) { return ({ admin: '后台登记', maintenance: '维保工单', migration: '历史迁移' })[value] || (value ? value : '未登记') },
    formatTime(value) { return value ? String(value).replace('T', ' ').slice(0, 16) : '' },
    eventText(value) { return ({ mileage_update: '更新里程', mileage_correction: '纠正里程', plan_adjust: '调整计划', plan_status: '变更状态', maintenance_complete: '维保完工', auto_reminder: '自动提醒', manual_reminder: '人工提醒' })[value] || value },
    dispatchMeta(value) { return ({ processing: { label: '处理中', type: 'warning' }, success: { label: '成功', type: 'success' }, partial_success: { label: '部分成功', type: 'warning' }, failed: { label: '失败', type: 'danger' }, skipped: { label: '未走外部渠道', type: 'info' } })[value] || { label: value || '待分发', type: 'info' } },
    channelText(attempted, success) { if (!attempted) return '未尝试'; return success ? '成功' : '失败' },
    valueText(value) { return value == null ? '-' : `${value} km` },
    requestId() { return `vm-${Date.now()}-${Math.random().toString(36).slice(2, 10)}` }
  }
}
</script>

<style scoped>
.page-head { display:flex; justify-content:space-between; align-items:flex-start; margin-bottom:12px; }
.page-title { color:#303133; font-size:20px; font-weight:600; }
.page-subtitle { margin-top:7px; color:#606266; font-size:13px; }
.filter-form { margin-bottom:16px; padding:16px 16px 4px; background:#f7f9fc; }
.toolbar { display:flex; gap:10px; margin-bottom:16px; }
.primary-cell { color:#303133; font-weight:600; }
.secondary-cell { margin-top:4px; color:#606266; font-size:12px; }
.number-cell { font-variant-numeric:tabular-nums; }
.remaining { margin-top:4px; color:#606266; font-size:12px; }
.remaining.overdue { color:#d93025; font-weight:600; }
.dialog-form { margin-top:18px; }
.history-body { padding:8px 24px 24px; }
.history-title { color:#303133; font-weight:600; }
.history-reason { margin-top:6px; color:#606266; line-height:1.6; }
.text-ellipsis { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
</style>
