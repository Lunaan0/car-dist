<template>
  <div class="app-container manager-review-page">
    <el-alert class="process-alert" title="门店审核通过后进入营销主管合同签署；合同签署完成并建立有效门店任职后，营销主管资格才生效。" type="info" :closable="false" show-icon />
    <div class="summary-strip">
      <button v-for="item in summaryItems" :key="item.key" class="summary-item" type="button" @click="openSummary(item)"><span>{{ item.label }}</span><strong>{{ summary[item.key] || 0 }}</strong></button>
    </div>
    <el-tabs v-model="activeTab" class="manager-tabs" @tab-click="loadActiveTab">
      <el-tab-pane label="待审核" name="pending">
        <el-form :model="pendingQuery" :inline="true" size="small" class="query-form">
          <el-form-item label="申请人"><el-input v-model.trim="pendingQuery.keyword" clearable placeholder="姓名、账号或手机号" prefix-icon="el-icon-search" @keyup.enter.native="searchPending" /></el-form-item>
          <el-form-item label="申请门店"><el-select v-model="pendingQuery.storeId" clearable filterable placeholder="全部门店"><el-option v-for="store in stores" :key="store.storeId" :label="store.storeName" :value="store.storeId" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="searchPending">查询</el-button><el-button icon="el-icon-refresh" @click="resetPending">重置</el-button></el-form-item>
        </el-form>
        <el-table v-loading="pendingLoading" :data="pendingRows" border stripe>
          <el-table-column label="申请人" min-width="150" show-overflow-tooltip><template slot-scope="scope"><div class="primary-text">{{ nameOf(scope.row) }}</div><div class="secondary-text">{{ scope.row.username || '-' }}</div></template></el-table-column>
          <el-table-column label="手机号" prop="phone" width="135" />
          <el-table-column label="基础身份" width="100" align="center"><template slot-scope="scope"><el-tag size="mini" effect="plain">{{ roleLabel(scope.row.baseRole) }}</el-tag></template></el-table-column>
          <el-table-column label="达标进度" width="110" align="center"><template slot-scope="scope">{{ scope.row.qualifiedOrderCount || 0 }} / {{ scope.row.targetOrderCount || 0 }} 单</template></el-table-column>
          <el-table-column label="申请门店" min-width="180" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.storeName || '-' }}</div><div class="secondary-text">{{ scope.row.companyName || '-' }}</div></template></el-table-column>
          <el-table-column label="申请时间" prop="applyTime" width="165" align="center" />
          <el-table-column label="操作" width="145" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:marketingManager:audit']" type="text" size="mini" @click="approve(scope.row)">通过</el-button><el-button v-hasPermi="['dist:marketingManager:audit']" type="text" size="mini" class="reject-button" @click="openReject(scope.row)">驳回</el-button></template></el-table-column>
          <template slot="empty"><div class="empty-state">当前没有待审核的营销主管申请</div></template>
        </el-table>
        <pagination v-show="pendingTotal > 0" :total="pendingTotal" :page.sync="pendingQuery.pageNum" :limit.sync="pendingQuery.pageSize" @pagination="loadPending" />
      </el-tab-pane>
      <el-tab-pane label="申请记录" name="history">
        <el-form :model="historyQuery" :inline="true" size="small" class="query-form">
          <el-form-item label="关键词"><el-input v-model.trim="historyQuery.keyword" clearable placeholder="申请人、手机号或合同编号" prefix-icon="el-icon-search" @keyup.enter.native="searchHistory" /></el-form-item>
          <el-form-item label="签约主体"><el-select v-model="historyQuery.companyId" clearable filterable placeholder="全部主体"><el-option v-for="company in companies" :key="company.companyId" :label="company.companyName" :value="company.companyId" /></el-select></el-form-item>
          <el-form-item label="申请门店"><el-select v-model="historyQuery.storeId" clearable filterable placeholder="全部门店"><el-option v-for="store in stores" :key="store.storeId" :label="store.storeName" :value="store.storeId" /></el-select></el-form-item>
          <el-form-item label="申请状态"><el-select v-model="historyQuery.status" clearable placeholder="全部状态"><el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
          <el-form-item label="审核人"><el-input v-model.trim="historyQuery.approverKeyword" clearable placeholder="姓名或账号" @keyup.enter.native="searchHistory" /></el-form-item>
          <el-form-item label="记录来源"><el-select v-model="historyQuery.sourceType" clearable placeholder="全部来源"><el-option label="正常申请" value="app_submission" /><el-option label="历史状态初始化" value="legacy_initialization" /></el-select></el-form-item>
          <el-form-item label="申请时间"><el-date-picker v-model="historyRange" type="daterange" value-format="yyyy-MM-dd HH:mm:ss" range-separator="至" start-placeholder="开始时间" end-placeholder="结束时间" /></el-form-item>
          <el-form-item label="审核时间"><el-date-picker v-model="reviewedRange" type="daterange" value-format="yyyy-MM-dd HH:mm:ss" range-separator="至" start-placeholder="开始时间" end-placeholder="结束时间" /></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="searchHistory">查询</el-button><el-button icon="el-icon-refresh" @click="resetHistory">重置</el-button></el-form-item>
        </el-form>
        <el-table v-loading="historyLoading" :data="historyRows" border stripe>
          <el-table-column label="申请人" min-width="145" show-overflow-tooltip><template slot-scope="scope"><div class="primary-text">{{ nameOf(scope.row) }}</div><div class="secondary-text">{{ scope.row.username || '-' }}</div></template></el-table-column>
          <el-table-column label="申请门店" min-width="175" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.storeName || '-' }}</div><div class="secondary-text">{{ scope.row.companyName || '-' }}</div></template></el-table-column>
          <el-table-column label="达标快照" width="105" align="center"><template slot-scope="scope">{{ scope.row.qualifiedOrderCount || 0 }} / {{ scope.row.targetOrderCount || 0 }} 单</template></el-table-column>
          <el-table-column label="申请状态" width="110" align="center"><template slot-scope="scope"><el-tag size="mini" :type="statusType(scope.row.applicationStatus)">{{ statusLabel(scope.row.applicationStatus) }}</el-tag></template></el-table-column>
          <el-table-column label="审核信息" min-width="180" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.approverName || '-' }}</div><div class="secondary-text">{{ scope.row.reviewedAt || scope.row.rejectReason || '-' }}</div></template></el-table-column>
          <el-table-column label="合同状态" width="100" align="center"><template slot-scope="scope">{{ contractLabel(scope.row.contractStatus) }}</template></el-table-column>
          <el-table-column label="申请时间" prop="appliedAt" width="165" align="center" />
          <el-table-column label="来源" width="120" align="center"><template slot-scope="scope"><span class="secondary-text">{{ sourceLabel(scope.row.sourceType) }}</span></template></el-table-column>
          <el-table-column label="操作" width="90" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:marketingManager:query']" type="text" size="mini" @click="openApplication(scope.row.id)">详情</el-button></template></el-table-column>
          <template slot="empty"><div class="empty-state">当前筛选条件下没有申请记录</div></template>
        </el-table>
        <pagination v-show="historyTotal > 0" :total="historyTotal" :page.sync="historyQuery.pageNum" :limit.sync="historyQuery.pageSize" @pagination="loadHistory" />
      </el-tab-pane>
      <el-tab-pane label="主管名册" name="roster">
        <el-form :model="rosterQuery" :inline="true" size="small" class="query-form">
          <el-form-item label="营销主管"><el-input v-model.trim="rosterQuery.keyword" clearable placeholder="姓名、账号、手机号或合同编号" prefix-icon="el-icon-search" @keyup.enter.native="searchRoster" /></el-form-item>
          <el-form-item label="所属门店"><el-select v-model="rosterQuery.storeId" clearable filterable placeholder="全部门店"><el-option v-for="store in stores" :key="store.storeId" :label="store.storeName" :value="store.storeId" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="searchRoster">查询</el-button><el-button icon="el-icon-refresh" @click="resetRoster">重置</el-button></el-form-item>
        </el-form>
        <el-table v-loading="rosterLoading" :data="rosterRows" border stripe>
          <el-table-column label="营销主管" min-width="150" show-overflow-tooltip><template slot-scope="scope"><div class="primary-text">{{ nameOf(scope.row) }}</div><div class="secondary-text">{{ scope.row.username || '-' }} · {{ roleLabel(scope.row.baseRole) }}</div></template></el-table-column>
          <el-table-column label="所属门店" min-width="190" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.storeName || '-' }}</div><div class="secondary-text">{{ scope.row.companyName || '-' }}</div></template></el-table-column>
          <el-table-column label="任职时间" prop="effectiveAt" width="165" align="center" />
          <el-table-column label="合同" min-width="145" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.contractNo || '-' }}</div><div class="secondary-text">{{ contractLabel(scope.row.contractStatus) }}</div></template></el-table-column>
          <el-table-column label="团队规模" width="110" align="center"><template slot-scope="scope">{{ scope.row.directTeamCount || 0 }} / {{ scope.row.teamTotalCount || 0 }}</template></el-table-column>
          <el-table-column label="累计管理奖" width="125" align="right"><template slot-scope="scope">{{ money(scope.row.managerBonusTotalCents) }}</template></el-table-column>
          <el-table-column label="操作" width="90" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:marketingManager:query']" type="text" size="mini" @click="openManager(scope.row.userId)">详情</el-button></template></el-table-column>
          <template slot="empty"><div class="empty-state">当前没有已生效的营销主管</div></template>
        </el-table>
        <pagination v-show="rosterTotal > 0" :total="rosterTotal" :page.sync="rosterQuery.pageNum" :limit.sync="rosterQuery.pageSize" @pagination="loadRoster" />
      </el-tab-pane>
    </el-tabs>
    <el-dialog title="驳回营销主管申请" :visible.sync="rejectVisible" width="480px" append-to-body>
      <el-form ref="rejectForm" :model="rejectForm" :rules="rejectRules" label-width="82px"><el-form-item label="申请人">{{ rejectForm.row ? nameOf(rejectForm.row) : '-' }}</el-form-item><el-form-item label="驳回原因" prop="reason"><el-input v-model.trim="rejectForm.reason" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="请说明未通过原因，申请人可在 App 中查看并重新选择门店" /></el-form-item></el-form>
      <div slot="footer"><el-button @click="rejectVisible = false">取消</el-button><el-button type="danger" :loading="submitting" @click="submitReject">确认驳回</el-button></div>
    </el-dialog>
    <el-drawer title="申请详情" :visible.sync="applicationVisible" size="680px" append-to-body>
      <div v-loading="applicationLoading" class="drawer-content" v-if="application">
        <el-alert v-if="application.sourceType === 'legacy_initialization'" title="该记录为历史状态初始化，仅表示发布前可确定的当前事实，不代表完整审批过程。" type="warning" :closable="false" show-icon class="drawer-alert" />
        <el-descriptions :column="2" border size="small" title="申请信息">
          <el-descriptions-item label="申请人">{{ nameOf(application) }}</el-descriptions-item><el-descriptions-item label="基础身份">{{ roleLabel(application.baseRole) }}</el-descriptions-item>
          <el-descriptions-item label="申请门店">{{ application.storeName || '-' }}</el-descriptions-item><el-descriptions-item label="签约主体">{{ application.companyName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="达标快照">{{ application.qualifiedOrderCount || 0 }} / {{ application.targetOrderCount || 0 }} 单</el-descriptions-item><el-descriptions-item label="申请状态">{{ statusLabel(application.applicationStatus) }}</el-descriptions-item>
          <el-descriptions-item label="申请时间">{{ application.appliedAt || '-' }}</el-descriptions-item><el-descriptions-item label="审核人">{{ application.approverName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="合同编号">{{ application.contractNo || '-' }}</el-descriptions-item><el-descriptions-item label="合同状态">{{ contractLabel(application.contractStatus) }}</el-descriptions-item>
          <el-descriptions-item label="驳回原因" :span="2">{{ application.rejectReason || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div class="drawer-title">处理记录</div>
        <el-timeline v-if="application.logs && application.logs.length"><el-timeline-item v-for="item in application.logs" :key="item.id" :timestamp="item.occurredAt" :type="timelineType(item.eventType)"><div class="primary-text">{{ eventLabel(item.eventType) }}</div><div class="secondary-text">{{ item.operatorName || item.reason || '-' }}</div></el-timeline-item></el-timeline><div v-else class="empty-state">暂无处理记录</div>
      </div>
    </el-drawer>
    <el-drawer title="营销主管详情" :visible.sync="managerVisible" size="760px" append-to-body>
      <div v-loading="managerLoading" class="drawer-content" v-if="manager">
        <el-descriptions :column="2" border size="small" title="主管信息">
          <el-descriptions-item label="姓名">{{ nameOf(manager) }}</el-descriptions-item><el-descriptions-item label="手机号">{{ manager.phone || '-' }}</el-descriptions-item>
          <el-descriptions-item label="所属门店">{{ manager.storeName || '-' }}</el-descriptions-item><el-descriptions-item label="签约主体">{{ manager.companyName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="任职状态">{{ manager.employmentStatus === 'effective' ? '有效任职' : '-' }}</el-descriptions-item><el-descriptions-item label="生效时间">{{ manager.effectiveAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="合同编号">{{ manager.contractNo || '-' }}</el-descriptions-item><el-descriptions-item label="本月管理奖">{{ money(manager.monthlyManagerBonusCents) }}</el-descriptions-item>
          <el-descriptions-item label="团队规模">直属 {{ manager.directTeamCount || 0 }} 人，全部 {{ manager.teamTotalCount || 0 }} 人</el-descriptions-item><el-descriptions-item label="可计奖成员">{{ manager.rewardEligibleCount || 0 }} 人</el-descriptions-item>
        </el-descriptions>
        <el-tabs v-model="managerTab" class="detail-tabs" @tab-click="loadManagerTab">
          <el-tab-pane label="团队成员" name="members"><el-table v-loading="memberLoading" :data="memberRows" size="mini" border><el-table-column label="成员" prop="username" min-width="130" /><el-table-column label="身份" width="90"><template slot-scope="scope">{{ roleLabel(scope.row.roleType) }}</template></el-table-column><el-table-column label="层级" prop="depth" width="70" align="center" /><el-table-column label="达标单" prop="qualifiedOrderCount" width="90" align="center" /><el-table-column label="平级截止" width="95" align="center"><template slot-scope="scope">{{ scope.row.peerManagerStop ? '是' : '否' }}</template></el-table-column></el-table><pagination v-show="memberTotal > 0" :small="true" :total="memberTotal" :page.sync="memberQuery.pageNum" :limit.sync="memberQuery.pageSize" @pagination="loadMembers" /></el-tab-pane>
          <el-tab-pane label="团队订单" name="orders"><el-table v-loading="orderLoading" :data="orderRows" size="mini" border><el-table-column label="订单编号" prop="orderNo" min-width="145" /><el-table-column label="客户" prop="ownerName" width="100" /><el-table-column label="支付方式" width="100"><template slot-scope="scope">{{ paymentLabel(scope.row.paymentType) }}</template></el-table-column><el-table-column label="订单状态" width="100"><template slot-scope="scope">{{ orderStatusLabel(scope.row.orderStatus) }}</template></el-table-column><el-table-column label="订金支付" prop="depositPaidTime" width="160" /></el-table><pagination v-show="orderTotal > 0" :small="true" :total="orderTotal" :page.sync="orderQuery.pageNum" :limit.sync="orderQuery.pageSize" @pagination="loadOrders" /></el-tab-pane>
        </el-tabs>
      </div>
    </el-drawer>
  </div>
</template>
<script>
import { approveMarketingManager, getMarketingManager, getMarketingManagerApplication, getMarketingManagerSummary, listMarketingManagerApplications, listMarketingManagerHistory, listMarketingManagerMembers, listMarketingManagerOrders, listMarketingManagerStores, listMarketingManagers, rejectMarketingManager } from '@/api/dist/marketingManager'
const query = () => ({ pageNum: 1, pageSize: 10, keyword: '', storeId: undefined })
const history = () => ({ ...query(), companyId: undefined, status: undefined, approverKeyword: '', sourceType: undefined, appliedBegin: undefined, appliedEnd: undefined, reviewedBegin: undefined, reviewedEnd: undefined })
export default {
  name: 'DistMarketingManagerReview',
  data() {
    return {
      activeTab: 'pending', summary: {}, stores: [], companies: [], submitting: false,
      summaryItems: [{ key: 'pendingReviewCount', label: '待审核', tab: 'pending' }, { key: 'pendingContractCount', label: '待签合同', tab: 'history', status: 'pending_contract' }, { key: 'effectiveCount', label: '已生效主管', tab: 'roster' }, { key: 'rejectedCount', label: '已驳回', tab: 'history', status: 'rejected' }, { key: 'applicationCount', label: '申请记录', tab: 'history' }],
      pendingLoading: false, pendingRows: [], pendingTotal: 0, pendingQuery: query(),
      historyLoading: false, historyRows: [], historyTotal: 0, historyQuery: history(), historyRange: [], reviewedRange: [],
      rosterLoading: false, rosterRows: [], rosterTotal: 0, rosterQuery: query(),
      statusOptions: [{ label: '待审核', value: 'pending_store_review' }, { label: '待签合同', value: 'pending_contract' }, { label: '已驳回', value: 'rejected' }, { label: '已生效', value: 'effective' }, { label: '资格失效', value: 'not_qualified' }],
      rejectVisible: false, rejectForm: { row: null, reason: '' }, rejectRules: { reason: [{ required: true, message: '请填写驳回原因', trigger: 'blur' }] },
      applicationVisible: false, applicationLoading: false, application: null,
      managerVisible: false, managerLoading: false, manager: null, managerTab: 'members',
      memberLoading: false, memberRows: [], memberTotal: 0, memberQuery: { pageNum: 1, pageSize: 10 },
      orderLoading: false, orderRows: [], orderTotal: 0, orderQuery: { pageNum: 1, pageSize: 10 }
    }
  },
  created() { this.loadStores(); this.loadSummary(); this.loadPending() },
  methods: {
    loadStores() { listMarketingManagerStores().then(res => { this.stores = res.data || []; const seen = {}; this.companies = this.stores.filter(item => item.companyId && !seen[item.companyId] && (seen[item.companyId] = true)).map(item => ({ companyId: item.companyId, companyName: item.companyName })) }) },
    loadSummary() { getMarketingManagerSummary().then(res => { this.summary = res.data || {} }) },
    loadPending() { this.pendingLoading = true; listMarketingManagerApplications({ ...this.pendingQuery, status: 'pending_store_review' }).then(res => { const d = res.data || {}; this.pendingRows = d.records || []; this.pendingTotal = Number(d.total || 0) }).finally(() => { this.pendingLoading = false }) },
    loadHistory() { this.historyLoading = true; const p = { ...this.historyQuery }; if (this.historyRange.length === 2) { p.appliedBegin = this.historyRange[0]; p.appliedEnd = this.historyRange[1] }; if (this.reviewedRange.length === 2) { p.reviewedBegin = this.reviewedRange[0]; p.reviewedEnd = this.reviewedRange[1] }; listMarketingManagerHistory(p).then(res => { const d = res.data || {}; this.historyRows = d.records || []; this.historyTotal = Number(d.total || 0) }).finally(() => { this.historyLoading = false }) },
    loadRoster() { this.rosterLoading = true; listMarketingManagers(this.rosterQuery).then(res => { const d = res.data || {}; this.rosterRows = d.records || []; this.rosterTotal = Number(d.total || 0) }).finally(() => { this.rosterLoading = false }) },
    loadActiveTab() { if (this.activeTab === 'pending') this.loadPending(); else if (this.activeTab === 'history') this.loadHistory(); else this.loadRoster() },
    openSummary(item) { this.activeTab = item.tab; if (item.tab === 'history') { this.historyQuery.status = item.status; this.historyQuery.pageNum = 1 }; this.loadActiveTab() },
    searchPending() { this.pendingQuery.pageNum = 1; this.loadPending() }, resetPending() { this.pendingQuery = query(); this.loadPending() },
    searchHistory() { this.historyQuery.pageNum = 1; this.loadHistory() }, resetHistory() { this.historyQuery = history(); this.historyRange = []; this.reviewedRange = []; this.loadHistory() },
    searchRoster() { this.rosterQuery.pageNum = 1; this.loadRoster() }, resetRoster() { this.rosterQuery = query(); this.loadRoster() },
    approve(row) { this.$confirm('确认通过 ' + this.nameOf(row) + ' 的申请吗？通过后将创建待签营销主管合同。', '通过申请', { confirmButtonText: '确认通过', cancelButtonText: '取消', type: 'warning' }).then(() => approveMarketingManager(row.userId)).then(() => { this.$modal.msgSuccess('审核已通过，等待申请人签署营销主管合同'); this.loadPending(); this.loadSummary() }).catch(() => {}) },
    openReject(row) { this.rejectForm = { row, reason: '' }; this.rejectVisible = true; this.$nextTick(() => this.$refs.rejectForm && this.$refs.rejectForm.clearValidate()) },
    submitReject() { this.$refs.rejectForm.validate(valid => { if (!valid || this.submitting) return; this.submitting = true; rejectMarketingManager(this.rejectForm.row.userId, this.rejectForm.reason).then(() => { this.$modal.msgSuccess('申请已驳回'); this.rejectVisible = false; this.loadPending(); this.loadSummary() }).finally(() => { this.submitting = false }) }) },
    openApplication(id) { this.applicationVisible = true; this.application = null; this.applicationLoading = true; getMarketingManagerApplication(id).then(res => { this.application = res.data || null }).finally(() => { this.applicationLoading = false }) },
    openManager(id) { this.managerVisible = true; this.manager = null; this.managerTab = 'members'; this.memberQuery.pageNum = 1; this.orderQuery.pageNum = 1; this.managerLoading = true; getMarketingManager(id).then(res => { this.manager = res.data || null; this.loadMembers() }).finally(() => { this.managerLoading = false }) },
    loadManagerTab() { this.managerTab === 'members' ? this.loadMembers() : this.loadOrders() },
    loadMembers() { if (!this.manager) return; this.memberLoading = true; listMarketingManagerMembers(this.manager.userId, this.memberQuery).then(res => { const d = res.data || {}; this.memberRows = d.records || []; this.memberTotal = Number(d.total || 0) }).finally(() => { this.memberLoading = false }) },
    loadOrders() { if (!this.manager) return; this.orderLoading = true; listMarketingManagerOrders(this.manager.userId, this.orderQuery).then(res => { const d = res.data || {}; this.orderRows = d.records || []; this.orderTotal = Number(d.total || 0) }).finally(() => { this.orderLoading = false }) },
    nameOf(row) { return row.realName || row.applicantName || row.username || ('用户 ' + row.userId) },
    roleLabel(role) { return ({ owner: '车主', salesman: '业务员', store: '门店人员', district_agent: '区级代理', city_agent: '市级代理', province_agent: '省级代理', admin: '管理员' })[role] || '未知身份' },
    statusLabel(status) { return ({ pending_store_review: '待审核', pending_contract: '待签合同', approved_pending_contract: '待签合同', rejected: '已驳回', effective: '已生效', not_qualified: '资格失效' })[status] || '未知状态' },
    statusType(status) { return ({ effective: 'success', rejected: 'danger', not_qualified: 'info', pending_contract: 'primary', approved_pending_contract: 'primary' })[status] || 'warning' },
    contractLabel(status) { return ({ pending_sign: '待签署', signed: '已签署', cancelled: '已取消', processing: '处理中', failed: '签署失败' })[status] || (status ? '未知状态' : '-') },
    paymentLabel(type) { return ({ full_payment: '全款', full: '全款', loan: '贷款', finance: '贷款', installment: '分期', deposit: '定金', free_car: '免费车', FREE_CAR: '免费车' })[type] || (type ? '未知方式' : '-') },
    orderStatusLabel(status) { return ({ pending: '待处理', created: '已创建', deposit_pending: '待付定金', deposit_paid: '定金已付', paid: '已支付', processing: '处理中', completed: '已完成', delivered: '已交付', cancelled: '已取消', closed: '已关闭', refunded: '已退款' })[status] || (status ? '未知状态' : '-') },
    sourceLabel(type) { return type === 'legacy_initialization' ? '历史状态初始化' : '正常申请' },
    eventLabel(type) { return ({ submitted: '提交申请', approved: '审核通过', rejected: '审核驳回', contract_created: '创建合同', contract_signed: '合同签署并生效', qualification_lost: '资格失效', contract_cancelled: '合同已取消', legacy_initialized: '历史状态初始化' })[type] || '状态更新' },
    timelineType(type) { return type === 'rejected' || type === 'qualification_lost' ? 'danger' : type === 'contract_signed' ? 'success' : 'primary' },
    money(cents) { return cents === null || cents === undefined ? '-' : '¥' + (Number(cents) / 100).toFixed(2) }
  }
}
</script>
<style scoped>
.manager-review-page { min-height: calc(100vh - 84px); }
.process-alert { margin-bottom: 14px; }
.summary-strip { display: flex; margin-bottom: 14px; overflow-x: auto; border: 1px solid #ebeef5; background: #fff; }
.summary-item { flex: 1; min-width: 126px; padding: 12px 16px; text-align: left; color: #606266; background: transparent; border: 0; border-right: 1px solid #ebeef5; cursor: pointer; }
.summary-item:last-child { border-right: 0; }
.summary-item:hover { background: #f5f9ff; color: #409eff; }
.summary-item span { display: block; font-size: 13px; }
.summary-item strong { display: block; margin-top: 4px; font-size: 20px; font-weight: 600; font-variant-numeric: tabular-nums; }
.query-form { padding: 14px 14px 0; margin-bottom: 14px; background: #f7f8fa; border: 1px solid #ebeef5; }
.query-form .el-input { width: 220px; }
.query-form .el-select { width: 180px; }
.query-form .el-date-editor { width: 290px; }
.primary-text { color: #303133; font-weight: 600; }
.secondary-text { color: #909399; font-size: 12px; line-height: 20px; }
.reject-button { color: #f56c6c; }
.empty-state { padding: 22px 0; color: #909399; }
.drawer-content { padding: 0 20px 24px; }
.drawer-alert { margin-bottom: 18px; }
.drawer-title { margin: 22px 0 12px; color: #303133; font-size: 14px; font-weight: 600; }
.detail-tabs { margin-top: 18px; }
@media (max-width: 768px) { .query-form .el-input, .query-form .el-select, .query-form .el-date-editor { width: 100%; } }
</style>
