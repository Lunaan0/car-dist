<template>
  <div class="app-container upgrade-page">
    <el-card shadow="never" class="toolbar-card">
      <el-form :inline="true" size="small" :model="query" label-width="72px">
        <el-form-item label="关键词"><el-input v-model.trim="query.keyword" clearable placeholder="门店、申请人或手机号" @keyup.enter.native="handleQuery" /></el-form-item>
        <el-form-item label="申请状态"><el-select v-model="query.status" clearable placeholder="全部状态"><el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
        <el-form-item label="申请级别"><el-select v-model="query.targetLevel" clearable placeholder="全部级别"><el-option v-for="item in levelOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card shadow="never" class="table-card">
      <div class="table-head"><div><div class="table-title">门店升级代理申请</div><div class="table-tip">数据来源于区域公司资格申请，审核通过后绑定对应分公司主体和代理账号。</div></div><el-button size="small" icon="el-icon-refresh" :loading="loading" @click="load">刷新</el-button></div>
      <el-alert v-if="errorMessage" type="error" show-icon :closable="false" class="state-alert"><template slot="title"><span>{{ errorMessage }}</span><el-button type="text" size="small" @click="load">重新加载</el-button></template></el-alert>
      <el-table v-loading="loading" :data="rows" border stripe empty-text="暂无门店升级代理申请">
        <el-table-column label="门店" min-width="160" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.storeName || `门店 ${scope.row.sourceStoreId || '-'}` }}</template></el-table-column>
        <el-table-column label="申请人" min-width="150" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.applicantName || scope.row.applicantUserId || '-' }}<div v-if="scope.row.applicantPhone" class="secondary-text">{{ scope.row.applicantPhone }}</div></template></el-table-column>
        <el-table-column label="申请级别" width="110" align="center"><template slot-scope="scope">{{ levelLabel(scope.row.targetLevel) }}</template></el-table-column>
        <el-table-column label="升级来源" min-width="130" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.upgradeFromLevel ? `${levelLabel(scope.row.upgradeFromLevel)}账号升级` : '首次申请' }}</template></el-table-column>
        <el-table-column label="资格区域" min-width="180" show-overflow-tooltip><template slot-scope="scope">{{ formatRegion(scope.row) }}</template></el-table-column>
        <el-table-column label="门店门槛" width="110" align="center"><template slot-scope="scope">{{ scope.row.reservedStoreCount || 0 }} / {{ scope.row.thresholdStoreCount || 0 }}</template></el-table-column>
        <el-table-column label="状态" width="100" align="center"><template slot-scope="scope"><el-tag size="mini" :type="statusType(scope.row.status)">{{ statusLabel(scope.row.status) }}</el-tag></template></el-table-column>
        <el-table-column label="提交时间" width="165" align="center"><template slot-scope="scope">{{ parseTime(scope.row.submittedAt) || '-' }}</template></el-table-column>
        <el-table-column label="操作" width="260" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:storeAgentUpgrade:detail']" type="text" size="mini" icon="el-icon-view" @click="detail(scope.row)">详情</el-button><el-button v-if="scope.row.status === 'pending'" v-hasPermi="['dist:storeAgentUpgrade:approve']" type="text" size="mini" icon="el-icon-check" @click="approve(scope.row)">审核</el-button><el-button v-if="scope.row.status === 'pending'" v-hasPermi="['dist:storeAgentUpgrade:reject']" type="text" size="mini" class="danger" icon="el-icon-close" @click="reject(scope.row)">驳回</el-button><el-button v-if="scope.row.status === 'pending'" v-hasPermi="['dist:storeAgentUpgrade:reject']" type="text" size="mini" class="danger" icon="el-icon-refresh-left" @click="cancel(scope.row)">撤回</el-button></template></el-table-column>
      </el-table>
      <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="load" />
    </el-card>
    <el-drawer title="门店升级代理申请详情" :visible.sync="drawer" size="520px" append-to-body>
      <div v-loading="detailLoading" class="drawer-content"><template v-if="current.application"><div class="detail-section"><el-descriptions :column="1" border size="small"><el-descriptions-item label="门店">{{ current.application.storeName || current.application.sourceStoreId || '-' }}</el-descriptions-item><el-descriptions-item label="申请人">{{ current.application.applicantName || current.application.applicantUserId || '-' }}</el-descriptions-item><el-descriptions-item label="手机号">{{ current.application.applicantPhone || '-' }}</el-descriptions-item><el-descriptions-item label="申请级别">{{ levelLabel(current.application.targetLevel) }}</el-descriptions-item><el-descriptions-item label="升级来源">{{ current.application.upgradeFromLevel ? `${levelLabel(current.application.upgradeFromLevel)}代理账号（${current.application.upgradeFromAgentUserId || '-'}）` : '首次申请' }}</el-descriptions-item><el-descriptions-item label="资格区域">{{ formatRegion(current.application) }}</el-descriptions-item><el-descriptions-item label="门店门槛">{{ current.application.reservedStoreCount || 0 }} / {{ current.application.thresholdStoreCount || 0 }}</el-descriptions-item><el-descriptions-item label="分公司主体">{{ current.application.targetCompanyName || current.application.targetCompanyId || '尚未绑定' }}</el-descriptions-item><el-descriptions-item label="代理账号">{{ current.application.agentName || current.application.agentUserId || '尚未绑定' }}</el-descriptions-item><el-descriptions-item v-if="current.application.agentUsername" label="登录账号">{{ current.application.agentUsername }}</el-descriptions-item><el-descriptions-item v-if="current.application.agentUserId" label="账号状态">{{ current.application.activationStatus || '已创建，待开通' }} / 密码{{ current.application.passwordSetupStatus === 'completed' ? '已设置' : '待设置' }}</el-descriptions-item><el-descriptions-item label="申请状态"><el-tag size="mini" :type="statusType(current.application.status)">{{ statusLabel(current.application.status) }}</el-tag></el-descriptions-item><el-descriptions-item v-if="current.application.decisionReason" label="处理意见">{{ current.application.decisionReason }}</el-descriptions-item></el-descriptions></div><div class="timeline-title"><span>处理记录</span><span class="timeline-count">{{ (current.logs || []).length }} 条</span></div><div class="timeline-section"><el-timeline v-if="(current.logs || []).length"><el-timeline-item v-for="log in current.logs" :key="log.id" :timestamp="parseTime(log.createTime)">{{ eventLabel(log.toStatus) }}：{{ log.reason || '-' }}</el-timeline-item></el-timeline><el-empty v-else :image-size="64" description="暂无处理记录" /></div></template><el-empty v-else-if="!detailLoading" :image-size="72" description="暂无详情数据" /></div>
      <div v-if="current.application && current.application.bindingStatus" class="detail-section">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="期望主体">{{ levelLabel(current.application.expectedCompanyType) }}分公司</el-descriptions-item>
          <el-descriptions-item label="当前主体类型">{{ current.application.targetCompanyType ? levelLabel(current.application.targetCompanyType) : '未绑定或已删除' }}</el-descriptions-item>
          <el-descriptions-item label="主体绑定状态">
            <el-tag size="mini" :type="current.application.bindingStatus === 'valid' ? 'success' : 'warning'">{{ current.application.bindingStatus === 'valid' ? '正常' : current.application.bindingStatus === 'pending_auto_repair' ? '待自动修复' : '需人工处理' }}</el-tag>
            <span class="secondary-text">{{ current.application.bindingMessage }}</span>
          </el-descriptions-item>
        </el-descriptions>
      </div>
    </el-drawer>
    <el-dialog title="审核门店升级代理申请" :visible.sync="approveDialog" width="520px" append-to-body>
      <el-alert v-if="options.message" class="options-alert" type="warning" :closable="false" show-icon>
        <template slot="title">
          <div class="alert-content">
            <div class="alert-message">{{ options.message }}</div>
          </div>
        </template>
      </el-alert>
      <el-alert v-if="options.companyBlockReason && !hasUsableCompany" class="options-alert" type="warning" :closable="false" show-icon>
        <template slot="title">
          <div class="alert-content">
            <div class="alert-message">{{ companyBlockText }}</div>
            <div class="company-actions">
              <el-button v-if="options.canCreateDraftCompany" v-hasPermi="['dist:company:add']" type="warning" plain size="mini" icon="el-icon-office-building" @click="goCreateCompany">创建匹配主体草稿</el-button>
              <el-button type="text" size="mini" icon="el-icon-refresh" :loading="optionsLoading" @click="reloadOptions">刷新审核选项</el-button>
            </div>
          </div>
        </template>
      </el-alert>
      <el-alert v-if="hasUsableCompany && selectedCompany && selectedCompany.configurationReady === false" class="options-alert" type="warning" :closable="false" show-icon>
        <template slot="title"><div class="alert-content"><div class="alert-message">主体营业执照或电子签配置尚未完成，当前仍可通过代理资格审核；后续签约前请补齐资料并完成联机校验</div><el-button v-hasPermi="['dist:company:edit']" type="text" size="mini" icon="el-icon-edit" @click="goMaintainCompany">维护主体</el-button></div></template>
      </el-alert>
      <el-alert v-if="options.upgradeAgentError" class="options-alert" type="error" :closable="false" show-icon :title="options.upgradeAgentError" />
      <el-alert v-if="options.preCreatedAgent" class="options-alert" type="info" :closable="false" show-icon title="当前申请已存在待签约代理账号，不能重复创建" />
      <el-alert v-if="hasUsableCompany && selectedCompany && selectedCompany.parentError" class="options-alert" type="error" :closable="false" show-icon :title="selectedCompany.parentError" />
      <el-alert v-if="selectedCompany && selectedCompany.parentFallback" class="options-alert" type="info" :closable="false" show-icon :title="fallbackNotice" />
      <el-form :model="approveForm" label-width="90px" size="small"><el-form-item label="申请门店">{{ approveRow && (approveRow.storeName || approveRow.sourceStoreId) || '-' }}</el-form-item><el-form-item label="申请人">{{ approveRow && (approveRow.applicantName || approveRow.applicantUserId) || '-' }}<span v-if="approveRow && approveRow.applicantPhone" class="form-secondary">（{{ approveRow.applicantPhone }}）</span></el-form-item><el-form-item label="目标级别">{{ levelLabel(approveRow && approveRow.targetLevel) }}</el-form-item><el-form-item v-if="approveRow && approveRow.upgradeFromLevel" label="升级来源"><el-alert type="info" :closable="false" show-icon :title="`${levelLabel(approveRow.upgradeFromLevel)}代理账号将直接升级，保留原登录凭证和历史记录`" /></el-form-item><el-form-item label="目标区域">{{ formatRegion(approveRow || {}) }}</el-form-item><el-form-item label="分公司" required><el-select v-model="approveForm.companyId" filterable :loading="optionsLoading" placeholder="请选择符合区域的分公司主体" :disabled="!options.companies.length" @change="handleCompanyChange"><el-option v-for="item in options.companies" :key="item.id" :label="companyOptionLabel(item)" :value="item.id"><span>{{ companyOptionLabel(item) }}</span><span v-if="item.expectedParent" class="option-meta">直属：{{ parentNodeText(item.expectedParent) }}</span><span v-else-if="item.parentError" class="option-meta option-error">{{ item.parentError }}</span></el-option></el-select></el-form-item><el-form-item label="直属上级"><div class="parent-preview"><span v-if="selectedCompany && selectedCompany.expectedParent" class="parent-preview__value">{{ parentNodeText(selectedCompany.expectedParent) }}</span><span v-else class="muted-text">请先选择分公司主体</span></div><div v-if="selectedCompany && selectedCompany.parentFallback && selectedCompany.actualParent" class="parent-fallback">当前临时承接：{{ parentNodeText(selectedCompany.actualParent, false) }}</div></el-form-item><el-form-item v-if="selectedCompany && selectedCompany.organizationChain && selectedCompany.organizationChain.length" label="组织链路"><div class="organization-chain">{{ organizationChainText(selectedCompany.organizationChain) }}</div></el-form-item><el-form-item label="代理账号" required><el-select v-model="approveForm.agentUserId" filterable clearable :disabled="!approveForm.companyId || !!options.upgradeAgent" :placeholder="options.upgradeAgent ? '沿用原代理账号' : '请选择已创建的同级代理账号'"><el-option v-for="item in (options.upgradeAgent ? [options.upgradeAgent] : filteredAgents)" :key="item.id" :label="agentOptionLabel(item)" :value="item.id"><span>{{ agentOptionLabel(item) }}</span><span v-if="item.phone" class="option-meta">{{ item.phone }}</span></el-option></el-select><div v-if="!approveForm.companyId" class="muted-text">请先选择已有分公司主体，再查看可绑定的代理账号。</div><div v-if="options.upgradeAgent" class="muted-text">将沿用原账号，不新建第二个代理身份。</div><div v-else-if="approveForm.companyId && !filteredAgents.length" class="agent-empty"><div class="agent-empty__message">已选分公司尚无可绑定的同级代理账号</div><div class="agent-empty__desc">分公司主体已存在；首次申请仍需创建独立的待签约代理账号，门店原账号继续用于申请和签约。</div><div class="agent-empty__actions"><el-button v-hasPermi="['dist:user:add']" type="primary" plain size="mini" icon="el-icon-plus" :disabled="!canCreateAgent" @click="goCreateAgent">新增{{ agentLevelShort(approveRow && approveRow.targetLevel) }}代理账号</el-button></div><div v-if="selectedCompany && selectedCompany.parentError" class="muted-text agent-empty__hint">主体组织链未完善，暂不能新增账号，请先维护上级代理。</div></div></el-form-item><el-form-item label="审批备注"><el-input v-model="approveForm.reason" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="可填写审批说明" /></el-form-item></el-form>
      <div slot="footer"><el-button @click="approveDialog = false">取消</el-button><el-button type="primary" :loading="approving" :disabled="!canApprove" @click="submitApprove">确认通过</el-button></div>
    </el-dialog>
    <el-dialog title="新增代理账号" :visible.sync="agentDialog" width="560px" append-to-body>
      <el-alert title="账号信息根据当前申请自动带入，代理级别和申请区域不可修改。" type="info" :closable="false" show-icon class="options-alert" />
      <el-form ref="agentFormRef" :model="agentForm" :rules="agentRules" label-width="96px" size="small">
        <el-form-item label="申请级别"><el-input :value="levelLabel(agentForm.targetLevel)" disabled /></el-form-item>
        <el-form-item label="申请区域"><el-input :value="formatRegion(agentForm)" disabled /></el-form-item>
        <el-form-item label="姓名"><el-input v-model="agentForm.realName" disabled /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="agentForm.phone" disabled /></el-form-item>
        <el-form-item label="分公司主体" required><el-input v-if="agentForm.companyId" :value="agentForm.companyName || '-'" disabled /><el-select v-else v-model="agentForm.companyId" filterable :loading="optionsLoading" placeholder="请选择符合申请区域的分公司主体" @change="handleAgentCompanyChange"><el-option v-for="item in options.companies" :key="item.id" :label="companyOptionLabel(item)" :value="item.id"><span>{{ companyOptionLabel(item) }}</span><span v-if="item.parentError" class="option-meta option-error">{{ item.parentError }}</span></el-option></el-select><div v-if="!options.companies.length" class="muted-text">{{ options.message || '当前没有可用的匹配主体，请先维护主体区域和组织链。' }}</div></el-form-item>
        <el-form-item label="直属上级"><el-input :value="parentNodeText(agentForm.expectedParent)" disabled /><div v-if="agentForm.parentFallback && agentForm.actualParent" class="muted-text">当前临时承接：{{ parentNodeText(agentForm.actualParent, false) }}；直属上级启用后自动调整</div></el-form-item>
        <el-form-item v-if="agentForm.organizationChain && agentForm.organizationChain.length" label="组织链路"><div class="organization-chain">{{ organizationChainText(agentForm.organizationChain) }}</div></el-form-item>
        <el-form-item label="登录账号" prop="username"><el-input v-model.trim="agentForm.username" maxlength="32" placeholder="请输入代理登录账号（默认使用姓名）" /></el-form-item>
        <el-alert title="该账号会以待签约状态创建。经营协议签署完成后，由原申请门店设置登录密码并正式开通。" type="warning" :closable="false" show-icon class="options-alert" />
      </el-form>
      <div slot="footer"><el-button @click="agentDialog = false">取消</el-button><el-button type="primary" :loading="agentCreating" @click="submitAgentCreate">创建代理账号</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import auth from '@/plugins/auth'
import { listStoreAgentUpgradeApplications, getStoreAgentUpgradeDetail, getStoreAgentUpgradeOptions, createStoreAgentUpgradeAccount, approveStoreAgentUpgradeApplication, rejectStoreAgentUpgradeApplication, cancelStoreAgentUpgradeApplication } from '@/api/dist/storeAgentUpgrade'
import { findAuthorizedRoute } from '@/utils/businessNotificationNavigation'

export default {
  name: 'StoreAgentUpgrade',
  data() { return { loading: false, errorMessage: '', rows: [], total: 0, drawer: false, detailLoading: false, current: {}, approveDialog: false, agentDialog: false, optionsLoading: false, optionsRequestId: 0, approving: false, agentCreating: false, approveRow: null, returnHandled: false, options: { companies: [], agents: [], parentPreview: null }, approveForm: { companyId: null, agentUserId: null, applicationVersion: null, reason: '' }, agentForm: { targetLevel: '', provinceName: '', cityName: '', districtName: '', realName: '', phone: '', companyId: null, companyName: '', parentId: null, parentName: '', expectedParent: null, actualParent: null, organizationChain: [], username: '' }, agentRules: { username: [{ required: true, message: '请输入登录账号', trigger: 'blur' }, { min: 2, max: 32, message: '登录账号长度为2到32个字符', trigger: 'blur' }] }, query: { keyword: undefined, status: undefined, targetLevel: undefined, pageNum: 1, pageSize: 20 }, statusOptions: [{ value: 'pending', label: '待审核' }, { value: 'approved', label: '已通过' }, { value: 'rejected', label: '已驳回' }, { value: 'cancelled', label: '已撤销' }, { value: 'invalidated', label: '已失效' }], levelOptions: [{ value: 'district', label: '区县分公司' }, { value: 'city', label: '市级分公司' }, { value: 'province', label: '省级分公司' }] } },
  computed: {
    selectedCompany() { return (this.options.companies || []).find(item => String(item.id) === String(this.approveForm.companyId)) || null },
    filteredAgents() {
      if (this.options.preCreatedAgent && String(this.options.preCreatedAgent.companyId) === String(this.approveForm.companyId)) return [this.options.preCreatedAgent]
      return (this.options.agents || []).filter(item => String(item.companyId) === String(this.approveForm.companyId))
    },
    hasUsableCompany() { return (this.options.companies || []).some(item => item.id) },
    canAddCompany() { return auth.hasPermi('dist:company:add') },
    canCreateAgent() {
      return !!this.approveRow && !this.optionsLoading && !!this.selectedCompany
        && !this.approveForm.agentUserId
        && !this.options.preCreatedAgent
        && !this.selectedCompany.parentError
        && !this.options.upgradeAgentError
    },
    companyBlockText() {
      const messages = { missing_company: '尚未创建匹配的省/市/区县分公司主体', incomplete_area: '主体已创建，但省市区资料不完整', inactive_company: '匹配主体已停用，请启用后刷新审核选项', area_mismatch: '已有同级主体，但行政区域与申请不匹配', occupied_area: '该申请区域已有其它有效代理占用' }
      if (this.options.groupAdminStatus && this.options.groupAdminStatus !== 'ready') return (this.options.groupAdmin && this.options.groupAdmin.message) || '组织配置检查未通过，请刷新后重试'
      return messages[this.options.companyBlockReason] || this.options.message || '当前暂无可用于审核的主体'
    },
    fallbackNotice() {
      if (!this.selectedCompany || !this.selectedCompany.parentFallback) return ''
      const actual = this.parentNodeText(this.selectedCompany.actualParent, false)
      const expected = this.parentNodeText(this.selectedCompany.expectedParent)
      return `当前由${actual}临时承接；业务直属上级仍为${expected}，直属账号启用后将自动调整`
    },
    canApprove() {
      return !!this.approveForm.companyId && !!this.approveForm.agentUserId && !!this.selectedCompany
        && !this.optionsLoading
        && this.options.applicationStatus === 'pending'
        && !this.selectedCompany.parentError && !this.options.upgradeAgentError
    }
  },
  created() { this.load() },
  methods: {
    load() { this.loading = true; this.errorMessage = ''; listStoreAgentUpgradeApplications(this.query).then(res => { const data = res.data || {}; this.rows = data.records || []; this.total = Number(data.total || 0); this.openReturnApproval() }).catch(() => { this.rows = []; this.total = 0; this.errorMessage = '申请列表加载失败，请检查网络后重试。' }).finally(() => { this.loading = false }) },
    handleQuery() { this.query.pageNum = 1; this.load() },
    resetQuery() { this.query = { keyword: undefined, status: undefined, targetLevel: undefined, pageNum: 1, pageSize: 20 }; this.load() },
    formatRegion(row) { return [row.provinceName, row.cityName, row.districtName].filter(Boolean).join(' / ') || '区域待完善' },
    levelLabel(value) { return (this.levelOptions.find(item => item.value === value) || {}).label || value || '-' },
    statusLabel(value) { return (this.statusOptions.find(item => item.value === value) || {}).label || value || '未知状态' },
    statusType(value) { return { approved: 'success', rejected: 'danger', cancelled: 'info', invalidated: 'danger', pending: 'warning' }[value] || 'info' },
    eventLabel(value) { return { pending: '提交申请', approved: '审核通过', rejected: '驳回申请', cancelled: '撤销申请', invalidated: '申请失效' }[value] || value || '处理' },
    detail(row) { this.drawer = true; this.current = {}; this.detailLoading = true; getStoreAgentUpgradeDetail(row.id).then(res => { this.current = res.data || {} }).catch(() => { this.$modal.msgError('详情加载失败，请稍后重试') }).finally(() => { this.detailLoading = false }) },
     approve(row, preset = {}) { this.approveRow = row; this.approveForm = { companyId: preset.companyId || row.targetCompanyId || null, agentUserId: preset.agentUserId || row.agentUserId || null, applicationVersion: null, reason: preset.reason || '' }; this.options = { companies: [], agents: [], parentPreview: null, upgradeAgent: null, preCreatedAgent: null, companyRequirement: null, companyBlockReason: null, canCreateDraftCompany: false, message: '' }; this.approveDialog = true; this.reloadOptions() },
     reloadOptions() { if (!this.approveRow) return; const requestId = ++this.optionsRequestId; this.optionsLoading = true; return getStoreAgentUpgradeOptions(this.approveRow.id).then(res => { if (requestId !== this.optionsRequestId || !this.approveDialog) return; this.options = { companies: [], agents: [], parentPreview: null, upgradeAgent: null, preCreatedAgent: null, companyRequirement: null, companyBlockReason: null, canCreateDraftCompany: false, ...(res.data || {}) }; this.approveForm.applicationVersion = this.options.applicationVersion || null; if (this.options.upgradeAgent) { this.approveForm.agentUserId = this.options.upgradeAgent.id } else if (this.options.preCreatedAgent) { this.approveForm.agentUserId = this.options.preCreatedAgent.id } if (!this.approveForm.companyId && this.options.companies.length === 1) { this.approveForm.companyId = this.options.companies[0].id } }).catch(() => { if (requestId !== this.optionsRequestId) return; this.options = { companies: [], agents: [], parentPreview: null, companyBlockReason: 'load_error', message: '审核选项加载失败，请点击刷新审核选项重试' }; this.$modal.msgError('审核选项加载失败，请稍后重试') }).finally(() => { if (requestId === this.optionsRequestId) this.optionsLoading = false }) },
    handleCompanyChange() { this.approveForm.agentUserId = null },
    handleAgentCompanyChange(companyId) { const company = (this.options.companies || []).find(item => String(item.id) === String(companyId)) || {}; this.agentForm.companyName = company.companyName || company.label || ''; this.agentForm.parentId = company.parentUserId || null; this.agentForm.parentName = company.parentUserName || ''; this.agentForm.parentSource = company.parentSource || ''; this.agentForm.parentFallback = !!company.parentFallback; this.agentForm.expectedParent = company.expectedParent || null; this.agentForm.actualParent = company.actualParent || null; this.agentForm.organizationChain = company.organizationChain || []; },
    goCreateCompany() {
      if (!this.approveRow) return
      if (!this.canAddCompany) return this.$modal.msgError('暂无新增分公司主体权限，请联系管理员')
      // 菜单迁移前后主体页分别使用 DistCompanyAdmin / DistCompany；从已注册权限路由中选实际存在的名称，避免落到根地址。
      const routes = this.$store && this.$store.state && this.$store.state.permission ? this.$store.state.permission.routes : []
      const routeName = ['DistCompany', 'DistCompanyAdmin'].find(name => findAuthorizedRoute(routes, name))
      if (!routeName) return this.$modal.msgError('分公司主体维护页面未注册，请刷新页面或联系管理员配置菜单权限')
      const query = { action: 'add-agent-company', returnRoute: 'StoreAgentUpgrade', applicationId: this.approveRow.id, targetLevel: this.approveRow.targetLevel, provinceName: this.approveRow.provinceName || '', cityName: this.approveRow.cityName || '', districtName: this.approveRow.districtName || '', reason: this.approveForm.reason || '' }
      this.$router.push({ name: routeName, query }).catch(() => { this.$modal.msgError('分公司主体维护页面打开失败，请刷新页面后重试') })
    },
    goMaintainCompany() {
      const company = this.selectedCompany || (this.options.companies || [])[0]
      if (!company || !company.id) return this.$modal.msgWarning('暂无可维护的匹配主体')
      const routes = this.$store && this.$store.state && this.$store.state.permission ? this.$store.state.permission.routes : []
      const routeName = ['DistCompany', 'DistCompanyAdmin'].find(name => findAuthorizedRoute(routes, name))
      if (!routeName) return this.$modal.msgError('分公司主体维护页面未注册，请刷新页面或联系管理员配置菜单权限')
      this.$router.push({ name: routeName, query: { action: 'edit-agent-company', companyId: company.id, returnRoute: 'StoreAgentUpgrade', applicationId: this.approveRow && this.approveRow.id } }).catch(() => { this.$modal.msgError('分公司主体维护页面打开失败，请刷新页面后重试') })
    },
    companyOptionLabel(item) { return `${item.companyName || item.label || '分公司主体'}（ID ${item.id}）` },
    agentOptionLabel(item) { return item.label || item.realName || item.username || `账号 ${item.id}` },
    agentLevelShort(level) { return ({ district: '区县', city: '市级', province: '省级' })[level] || '' },
    roleLabel(roleType) { return ({ admin: '集团主公司', province_agent: '省级代理', city_agent: '市级代理', district_agent: '区县代理' })[roleType] || '上级代理' },
    parentStateLabel(node) {
      if (!node) return '未配置'
      if (node.state === 'resolved') return ''
      if (node.state === 'pending_activation') return node.jobStatus === 'pending_contract' ? '待签约' : '未启用'
      if (node.state === 'data_conflict') return '数据冲突'
      return '未创建'
    },
    parentNodeText(node, includeState = true) {
      if (!node) return '未配置'
      const name = node.realName || node.username
      const region = node.level === 'province' ? node.provinceName : node.level === 'city' ? node.cityName : node.level === 'district' ? node.districtName : ''
      const base = name ? `${name}（${this.roleLabel(node.roleType)}）` : `${region || ''}${this.roleLabel(node.roleType)}`
      const state = includeState ? this.parentStateLabel(node) : ''
      return state ? `${base}（${state}）` : base
    },
    organizationChainText(chain) { return (chain || []).map(item => this.parentNodeText(item)).join(' → ') || '-' },
    defaultAgentUsername(row) { return String(row.applicantName || '').trim() || `agent_${row.id}` },
    goCreateAgent() { if (!this.approveRow) return; const fallbackCompany = !this.approveForm.companyId && this.options.companies && this.options.companies.length === 1 ? this.options.companies[0] : null; if (fallbackCompany) this.approveForm.companyId = fallbackCompany.id; const company = this.selectedCompany || fallbackCompany || {}; this.agentForm = { targetLevel: this.approveRow.targetLevel, provinceName: this.approveRow.provinceName || '', cityName: this.approveRow.cityName || '', districtName: this.approveRow.districtName || '', realName: this.approveRow.applicantName || '', phone: this.approveRow.applicantPhone || '', companyId: this.approveForm.companyId || null, companyName: company.companyName || company.label || '', parentId: company.parentUserId || null, parentName: company.parentUserName || '', parentSource: company.parentSource || '', parentFallback: !!company.parentFallback, expectedParent: company.expectedParent || null, actualParent: company.actualParent || null, organizationChain: company.organizationChain || [], username: this.defaultAgentUsername(this.approveRow) }; this.agentDialog = true; this.$nextTick(() => { if (this.$refs.agentFormRef) this.$refs.agentFormRef.clearValidate() }) },
     submitAgentCreate() { this.$refs.agentFormRef.validate(valid => { if (!valid || this.agentCreating || this.options.preCreatedAgent) return; if (!this.agentForm.companyId) return this.$modal.msgError('请先选择符合申请区域的分公司主体'); const company = (this.options.companies || []).find(item => String(item.id) === String(this.agentForm.companyId)); if (!company) return this.$modal.msgError('当前分公司主体已失效，请刷新审核选项后重试'); this.agentCreating = true; createStoreAgentUpgradeAccount(this.approveRow.id, { companyId: this.agentForm.companyId, username: this.agentForm.username, realName: this.agentForm.realName, phone: this.agentForm.phone }).then(res => { const data = res.data || {}; this.approveForm.companyId = this.agentForm.companyId; this.approveForm.agentUserId = data.userId; this.agentDialog = false; const actual = this.parentNodeText(data.actualParent, false); this.$modal.msgSuccess(data.parentFallback ? `待开通代理账号已创建，当前由${actual}临时承接，直属上级启用后自动调整` : '待开通代理账号已创建，签约完成后由门店设置密码'); return this.reloadOptions() }).catch(error => { this.$modal.msgError((error && error.message) || '代理账号创建或绑定选项刷新失败，请稍后重试') }).finally(() => { this.agentCreating = false }) }) },
    openReturnApproval() {
      const q = this.$route.query || {}
      if (this.returnHandled || !q.applicationId || (!q.agentUserId && !q.companyId)) return
      const row = this.rows.find(item => String(item.id) === String(q.applicationId))
      this.returnHandled = true
      if (!row) {
        this.$modal.msgError('原门店升级申请未找到，可能已处理或当前账号无权查看')
        this.$router.replace({ name: 'StoreAgentUpgrade', query: {} }).catch(() => {})
        return
      }
      if (row.status && row.status !== 'pending') {
        this.$router.replace({ name: 'StoreAgentUpgrade', query: {} }).catch(() => {})
        return
      }
      this.approve(row, { companyId: q.companyId, agentUserId: q.agentUserId, reason: q.reason })
      this.$router.replace({ name: 'StoreAgentUpgrade', query: {} }).catch(() => {})
    },
     submitApprove() { if (!this.canApprove) return this.$modal.msgError(this.options.message || '请选择分公司主体和已创建的代理账号'); this.approving = true; approveStoreAgentUpgradeApplication(this.approveRow.id, this.approveForm).then(res => { this.approveDialog = false; const data = res.data || {}; const phone = data.agentPhone ? data.agentPhone.replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2') : ''; this.returnHandled = true; this.$router.replace({ name: 'StoreAgentUpgrade', query: {} }).catch(() => {}); this.$modal.msgSuccess(this.approveRow.upgradeFromLevel ? `审核已通过，等待原申请门店完成${this.levelLabel(this.approveRow.targetLevel)}经营协议签署` : `审核已通过，待开通代理账号已绑定${data.agentName ? '：' + data.agentName : ''}${phone ? '（' + phone + '）' : ''}，等待原申请门店签署经营协议`); this.load() }).catch(error => { const message = (error && error.message) || ''; this.approveDialog = false; if (message.indexOf('推荐门店') >= 0 || message.indexOf('审核数据已变化') >= 0) { if (!(error && error.__alreadyNotified)) this.$modal.msgWarning(`${message}，已刷新申请状态，请重新打开审核`); this.load() } else if (!(error && error.__alreadyNotified)) this.$modal.msgError(message || '审批失败，请刷新后重试') }).finally(() => { this.approving = false }) },
    reject(row) { this.$prompt('请填写驳回原因', '驳回申请', { inputPlaceholder: '请输入驳回原因', inputValidator: value => value && value.trim() ? true : '驳回原因不能为空' }).then(({ value }) => rejectStoreAgentUpgradeApplication(row.id, value.trim())).then(() => { this.$modal.msgSuccess('申请已驳回'); this.load() }).catch(() => {}) },
    cancel(row) { this.$prompt('请填写撤回原因', '撤回申请', { inputPlaceholder: '请输入撤回原因', inputValidator: value => value && value.trim() ? true : '撤回原因不能为空' }).then(({ value }) => cancelStoreAgentUpgradeApplication(row.id, value.trim())).then(() => { this.$modal.msgSuccess('申请已撤回'); this.load() }).catch(() => {}) }
  }
}
</script>

<style scoped>
.upgrade-page { min-height: calc(100vh - 84px); background: #f5f7fa; }.toolbar-card, .table-card { margin-bottom: 14px; }.table-head { display: flex; align-items: center; justify-content: space-between; min-height: 38px; margin-bottom: 12px; }.table-title { color: #303133; font-size: 16px; font-weight: 600; }.table-tip, .secondary-text, .muted-text, .form-secondary { color: #909399; font-size: 12px; }.secondary-text { margin-top: 3px; }.form-secondary { margin-left: 4px; }.option-meta { float: right; margin-left: 16px; color: #909399; font-size: 12px; }.option-error { color: #e6a23c; }.agent-empty { margin-top: 8px; padding: 10px 12px; border: 1px dashed #dcdfe6; border-radius: 4px; background: #fafafa; color: #606266; font-size: 12px; line-height: 20px; }.agent-empty__message, .agent-empty__desc { display: block; white-space: normal; word-break: break-word; }.agent-empty__message { color: #606266; font-weight: 500; }.agent-empty__desc { margin-top: 2px; color: #909399; }.agent-empty__actions { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-top: 9px; }.agent-empty__actions .el-button { flex: 0 0 auto; margin: 0; }.agent-empty__hint { display: block; margin-top: 7px; white-space: normal; word-break: break-word; }.parent-preview { min-height: 32px; display: flex; align-items: center; line-height: 20px; }.parent-preview__value { color: #606266; }.parent-fallback { margin-top: 3px; color: #909399; font-size: 12px; line-height: 20px; }.organization-chain { padding: 7px 10px; border-radius: 4px; background: #f5f7fa; color: #606266; font-size: 12px; line-height: 20px; word-break: break-word; }.state-alert { margin-bottom: 12px; }.state-alert /deep/ .el-alert__title { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; line-height: 20px; }.state-alert /deep/ .el-alert__title > span { min-width: 0; white-space: normal; word-break: break-word; }.state-alert /deep/ .el-alert__title .el-button { flex: 0 0 auto; margin-left: 0; }.options-alert { margin: 0 0 18px; }.options-alert /deep/ .el-alert__content { min-width: 0; width: 100%; }.options-alert /deep/ .el-alert__title { display: block; line-height: 20px; }.alert-content { width: 100%; }.alert-message { white-space: normal; word-break: break-word; }.drawer-content { min-height: 240px; padding: 4px 20px 28px; box-sizing: border-box; background: #f7f8fa; }.detail-section { overflow: hidden; border: 1px solid #ebeef5; border-radius: 6px; background: #fff; }.drawer-content /deep/ .el-descriptions__label { width: 108px; color: #606266; background: #fafbfd; }.drawer-content /deep/ .el-descriptions__content { color: #303133; line-height: 20px; word-break: break-word; }.timeline-title { display: flex; align-items: baseline; justify-content: space-between; margin: 24px 2px 12px; padding-bottom: 9px; border-bottom: 1px solid #ebeef5; color: #303133; font-size: 15px; font-weight: 600; }.timeline-count { color: #909399; font-size: 12px; font-weight: 400; }.timeline-section { padding: 0 8px 0 4px; }.timeline-section /deep/ .el-timeline { margin: 0; padding-left: 18px; }.timeline-section /deep/ .el-timeline-item__content { color: #303133; line-height: 20px; word-break: break-word; }.timeline-section /deep/ .el-timeline-item__timestamp { color: #909399; font-size: 12px; }.danger { color: #f56c6c; }.el-select, .el-input { width: 100%; } @media (max-width: 768px) { .table-head { align-items: flex-start; gap: 12px; } .table-tip { max-width: 240px; line-height: 1.5; } .agent-empty__actions { align-items: stretch; flex-direction: column; } .agent-empty__actions .el-button { width: 100%; margin-left: 0; } } @media (max-width: 600px) { .upgrade-page /deep/ .el-dialog { width: calc(100vw - 24px) !important; margin-top: 8vh !important; } }
</style>
