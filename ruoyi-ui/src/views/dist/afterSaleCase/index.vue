<template>
  <div class="app-container">
    <div class="page-head">
      <div><div class="page-title">售后业务管理</div><div class="page-subtitle">统一跟进维保、救援、配件履约与客户投诉</div></div>
      <div><el-button v-hasPermi="['dist:after-sale:edit']" size="small" icon="el-icon-finished" @click="openMaintenanceComplete">维保完工回写</el-button><el-button v-hasPermi="['dist:after-sale:edit']" size="small" icon="el-icon-finished" @click="openRescueComplete">救援完工回写</el-button><el-button v-hasPermi="['dist:after-sale:add']" type="primary" size="small" icon="el-icon-plus" @click="openCreate">新建售后案件</el-button></div>
    </div>

    <el-row :gutter="12" class="summary-row">
      <el-col v-for="item in summaryCards" :key="item.key" :xs="12" :sm="8" :md="4"><div class="summary-card" :class="{ clickable: item.query }" @click="applyWorkbenchFilter(item)"><div class="summary-label">{{ item.label }}</div><div class="summary-value">{{ workbench[item.key] || 0 }}</div></div></el-col>
    </el-row>

    <el-form ref="queryForm" :model="queryParams" :inline="true" size="small" class="filter-form">
      <el-form-item label="业务类型"><el-select v-model="queryParams.caseType" clearable placeholder="全部" style="width:130px"><el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item label="处理状态"><el-select v-model="queryParams.caseStatus" clearable placeholder="全部" style="width:140px"><el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="queryCases">搜索</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="caseList" border>
      <el-table-column prop="caseNo" label="案件编号" width="170" />
      <el-table-column prop="title" label="案件标题" min-width="180" show-overflow-tooltip />
      <el-table-column label="类型" width="100"><template slot-scope="scope"><el-tag size="mini" :type="typeMeta(scope.row.caseType).type">{{ typeMeta(scope.row.caseType).label }}</el-tag></template></el-table-column>
      <el-table-column prop="customerName" label="车主" width="100" />
      <el-table-column label="优先级" width="90"><template slot-scope="scope"><el-tag size="mini" :type="priorityMeta(scope.row.priority).type">{{ priorityMeta(scope.row.priority).label }}</el-tag></template></el-table-column>
      <el-table-column label="状态" width="120"><template slot-scope="scope"><el-tag size="mini" :type="statusMeta(scope.row.caseStatus).type">{{ statusMeta(scope.row.caseStatus).label }}</el-tag></template></el-table-column>
      <el-table-column prop="handlerName" label="处理人" width="110" />
      <el-table-column prop="slaDueTime" label="处理时限" width="165" />
      <el-table-column label="操作" width="90" fixed="right"><template slot-scope="scope"><el-button v-hasPermi="['dist:after-sale:query']" type="text" size="mini" @click="openDetail(scope.row)">处理</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getCases" />

    <el-dialog title="新建售后案件" :visible.sync="createOpen" width="680px" append-to-body>
      <el-form ref="createForm" :model="createForm" :rules="createRules" label-width="110px">
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="业务类型" prop="caseType"><el-select v-model="createForm.caseType" style="width:100%"><el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col><el-col :span="12"><el-form-item label="车主用户ID" prop="userId"><el-input-number v-model="createForm.userId" :min="1" controls-position="right" style="width:100%" /></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="关联购车订单" prop="carOrderId"><el-input-number v-model="createForm.carOrderId" :min="1" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="12"><el-form-item label="优先级" prop="priority"><el-select v-model="createForm.priority" style="width:100%"><el-option label="低" value="low" /><el-option label="普通" value="normal" /><el-option label="高" value="high" /><el-option label="紧急" value="urgent" /></el-select></el-form-item></el-col></el-row>
        <el-form-item label="案件标题" prop="title"><el-input v-model.trim="createForm.title" maxlength="128" /></el-form-item>
        <el-form-item label="问题描述" prop="content"><el-input v-model.trim="createForm.content" type="textarea" :rows="4" maxlength="2000" show-word-limit /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitCreate">创建</el-button><el-button @click="createOpen = false">取消</el-button></div>
    </el-dialog>

    <el-dialog title="维保完工与保养提醒回写" :visible.sync="maintenanceOpen" width="560px" append-to-body>
      <el-form ref="maintenanceForm" :model="maintenanceForm" :rules="maintenanceRules" label-width="130px">
        <el-form-item label="维保工单ID" prop="maintenanceOrderId"><el-input-number v-model="maintenanceForm.maintenanceOrderId" :min="1" controls-position="right" style="width:100%" /></el-form-item>
        <el-form-item label="购车订单ID" prop="carOrderId"><el-input-number v-model="maintenanceForm.carOrderId" :min="1" controls-position="right" style="width:100%" /></el-form-item>
        <el-form-item label="当前里程(km)" prop="mileageKm"><el-input-number v-model="maintenanceForm.mileageKm" :min="0" controls-position="right" style="width:100%" /></el-form-item>
        <el-form-item label="下次保养里程(km)" prop="nextMaintenanceMileageKm"><el-input-number v-model="maintenanceForm.nextMaintenanceMileageKm" :min="0" controls-position="right" placeholder="留空则按厂家规则" style="width:100%" /></el-form-item>
        <el-form-item label="完工说明"><el-input v-model.trim="maintenanceForm.content" type="textarea" :rows="3" maxlength="500" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitMaintenanceComplete">确认完工</el-button><el-button @click="maintenanceOpen = false">取消</el-button></div>
    </el-dialog>

    <el-dialog title="救援完工回写" :visible.sync="rescueOpen" width="520px" append-to-body>
      <el-form ref="rescueForm" :model="rescueForm" :rules="rescueRules" label-width="110px">
        <el-form-item label="救援工单ID" prop="rescueOrderId"><el-input-number v-model="rescueForm.rescueOrderId" :min="1" controls-position="right" style="width:100%" /></el-form-item>
        <el-form-item label="完工说明" prop="content"><el-input v-model.trim="rescueForm.content" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitRescueComplete">确认完工</el-button><el-button @click="rescueOpen = false">取消</el-button></div>
    </el-dialog>

    <el-drawer :visible.sync="detailOpen" size="680px" :with-header="false" append-to-body>
      <div v-if="detail" class="drawer-content">
        <div class="drawer-head"><div><div class="drawer-title">{{ detail.caseNo }}</div><div class="drawer-subtitle">{{ detail.title }}</div></div><el-tag :type="statusMeta(detail.caseStatus).type">{{ statusMeta(detail.caseStatus).label }}</el-tag></div>
        <el-descriptions :column="2" border size="small"><el-descriptions-item label="车主">{{ detail.customerName || '-' }}</el-descriptions-item><el-descriptions-item label="优先级">{{ priorityMeta(detail.priority).label }}</el-descriptions-item><el-descriptions-item label="处理人">{{ detail.handlerName || '-' }}</el-descriptions-item><el-descriptions-item label="处理时限">{{ detail.slaDueTime || '-' }}</el-descriptions-item><el-descriptions-item label="问题描述" :span="2">{{ detail.content }}</el-descriptions-item></el-descriptions>
        <section>
          <div class="section-title">案件处理</div>
          <el-form ref="handleFormRef" :model="handleForm" :rules="handleRules" inline size="small" class="handle-form">
            <el-form-item label="下一状态" prop="targetStatus">
              <el-select v-model="handleForm.targetStatus" placeholder="请选择" style="width:150px">
                <el-option v-for="item in nextStatuses(detail.caseStatus)" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="处理人" prop="handlerName">
              <el-input v-model.trim="handleForm.handlerName" placeholder="请输入处理人" maxlength="32" style="width:120px" />
            </el-form-item>
            <el-form-item label="处理说明" prop="content">
              <el-input v-model.trim="handleForm.content" placeholder="请输入处理说明" maxlength="500" show-word-limit style="width:280px" />
            </el-form-item>
            <el-form-item>
              <el-button v-hasPermi="['dist:after-sale:edit']" type="primary" @click="submitHandle">提交</el-button>
            </el-form-item>
          </el-form>
        </section>
        <section><div class="section-title">处理时间线</div><el-timeline><el-timeline-item v-for="item in detail.events || []" :key="item.id" :timestamp="item.createTime">{{ statusMeta(item.fromStatus).label }} → {{ statusMeta(item.toStatus).label }}：{{ item.eventContent }} <span class="operator">{{ item.operatorName }}</span></el-timeline-item></el-timeline></section>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { completeAfterSaleMaintenance, completeAfterSaleRescue, createAfterSaleCase, getAfterSaleCase, getAfterSaleWorkbench, handleAfterSaleCase, listAfterSaleCases } from '@/api/dist/afterSaleCase'
import { requiredSelect, requiredString, lengthRule } from '@/utils/dist-form-rules'
const TYPES = [['maintenance', '维保', 'success'], ['rescue', '救援', 'danger'], ['accessory', '配件', 'warning'], ['complaint', '投诉', 'danger'], ['other', '其他', 'info']]
const STATUSES = [['pending', '待受理', 'warning'], ['assigned', '已分派', 'primary'], ['processing', '处理中', 'primary'], ['waiting_customer', '待客户确认', 'warning'], ['closed', '已关闭', 'success'], ['cancelled', '已取消', 'info']]
export default {
  name: 'DistAfterSaleCase',
  data() {
    return {
      loading: false,
      createOpen: false,
      maintenanceOpen: false,
      rescueOpen: false,
      detailOpen: false,
      total: 0,
      caseList: [],
      detail: null,
      workbench: {},
      queryParams: { pageNum: 1, pageSize: 10, caseType: undefined, caseStatus: undefined },
      createForm: this.emptyCreate(),
      maintenanceForm: this.emptyMaintenance(),
      rescueForm: this.emptyRescue(),
      handleForm: { targetStatus: '', handlerName: '', content: '' },
      typeOptions: TYPES.map(item => ({ value: item[0], label: item[1] })),
      statusOptions: STATUSES.map(item => ({ value: item[0], label: item[1] })),
      summaryCards: [
        { key: 'pendingCount', label: '待受理', query: { caseStatus: 'pending' } },
        { key: 'processingCount', label: '处理中', query: { caseStatus: 'processing' } },
        { key: 'waitingCustomerCount', label: '待客户确认', query: { caseStatus: 'waiting_customer' } },
        { key: 'overdueCount', label: '已超时' },
        { key: 'complaintCount', label: '投诉处理中', query: { caseType: 'complaint' } },
        { key: 'maintenanceFollowupCount', label: '维保待回访', query: { caseType: 'maintenance', caseStatus: 'waiting_customer' } },
        { key: 'rescueFollowupCount', label: '救援待回访', query: { caseType: 'rescue', caseStatus: 'waiting_customer' } },
        { key: 'accessoryFulfillmentCount', label: '配件履约中', query: { caseType: 'accessory' } },
        { key: 'maintenanceReminderCount', label: '保养提醒车辆' }
      ],
      // 创建案件表单校验：
      // - caseType/userId：必选/必填（change 触发）
      // - carOrderId：关联购车订单必填（案件需关联到订单便于追溯履约链路）
      // - priority：优先级必选（默认 normal，但必须显式校验）
      // - title：必填 + 长度 128（与 maxlength 一致）
      // - content：必填 + 长度 2000（与 maxlength 一致）
      createRules: {
        caseType: [{ required: true, message: '请选择业务类型', trigger: 'change' }],
        userId: [{ required: true, message: '请输入车主用户ID', trigger: 'change' }],
        carOrderId: [{ required: true, message: '请输入关联购车订单', trigger: 'change' }],
        priority: requiredSelect('优先级'),
        title: [...requiredString('案件标题', 128)],
        content: [...requiredString('问题描述', 2000)]
      },
      // 维保完工表单校验：所有 ID/里程字段必填（el-input-number 已限制 min=0，仍保留校验）
      maintenanceRules: {
        maintenanceOrderId: [{ required: true, message: '请输入维保工单ID', trigger: 'change' }],
        carOrderId: [{ required: true, message: '请输入购车订单ID', trigger: 'change' }],
        mileageKm: [{ required: true, message: '请输入当前里程', trigger: 'change' }],
        nextMaintenanceMileageKm: [{ validator: (rule, value, done) => value != null && this.maintenanceForm.mileageKm != null && value <= this.maintenanceForm.mileageKm ? done(new Error('下次保养里程必须大于当前里程')) : done(), trigger: 'change' }]
      },
      rescueRules: {
        rescueOrderId: [{ required: true, message: '请输入救援工单ID', trigger: 'change' }],
        content: [...requiredString('完工说明', 500)]
      },
      // 案件处理表单校验：
      // - targetStatus：必选（决定流转方向）
      // - handlerName：必填 + 长度 32
      // - content：必填 + 长度 500（处理说明，限制不能过长）
      handleRules: {
        targetStatus: requiredSelect('下一状态'),
        handlerName: [...requiredString('处理人', 32)],
        content: [...requiredString('处理说明', 500)]
      }
    }
  },
  created() { this.getCases(); this.getWorkbench(); this.openCaseFromRoute(this.$route.query.id) },
  watch: {
    '$route.query.id'(caseId) { this.openCaseFromRoute(caseId) }
  },
  methods: {
    // 通知深链只接受正整数案件 ID，避免将任意查询参数传入详情接口。
    openCaseFromRoute(caseId) {
      const id = Number(caseId)
      if (Number.isSafeInteger(id) && id > 0) this.openDetail({ id })
    },
    emptyCreate() { return { caseType: 'complaint', userId: undefined, carOrderId: undefined, priority: 'normal', title: '', content: '' } },
    emptyMaintenance() { return { maintenanceOrderId: undefined, carOrderId: undefined, mileageKm: undefined, nextMaintenanceMileageKm: undefined, content: '' } },
    emptyRescue() { return { rescueOrderId: undefined, content: '' } },
    getCases() { this.loading = true; listAfterSaleCases(this.queryParams).then(res => { const page = res.data || {}; this.caseList = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) },
    getWorkbench() { getAfterSaleWorkbench().then(res => { this.workbench = res.data || {} }) },
    queryCases() { this.queryParams.pageNum = 1; this.getCases() },
    resetQuery() { this.queryParams = { pageNum: 1, pageSize: 10, caseType: undefined, caseStatus: undefined }; this.getCases() },
    applyWorkbenchFilter(item) {
      if (!item.query) return
      this.queryParams = Object.assign({ pageNum: 1, pageSize: 10, caseType: undefined, caseStatus: undefined }, item.query)
      this.getCases()
    },
    openCreate() { this.createForm = this.emptyCreate(); this.createOpen = true; this.$nextTick(() => this.resetForm('createForm')) },
    openMaintenanceComplete() { this.maintenanceForm = this.emptyMaintenance(); this.maintenanceOpen = true; this.$nextTick(() => this.resetForm('maintenanceForm')) },
    openRescueComplete() { this.rescueForm = this.emptyRescue(); this.rescueOpen = true; this.$nextTick(() => this.resetForm('rescueForm')) },
    submitCreate() { this.$refs.createForm.validate(valid => { if (!valid) return; createAfterSaleCase(this.createForm).then(() => { this.$modal.msgSuccess('售后案件已创建'); this.createOpen = false; this.getCases(); this.getWorkbench() }) }) },
    submitMaintenanceComplete() { this.$refs.maintenanceForm.validate(valid => { if (!valid) return; completeAfterSaleMaintenance(this.maintenanceForm).then(() => { this.$modal.msgSuccess('维保已完工，保养提醒已回写'); this.maintenanceOpen = false; this.getCases(); this.getWorkbench() }) }) },
    submitRescueComplete() { this.$refs.rescueForm.validate(valid => { if (!valid) return; completeAfterSaleRescue(this.rescueForm).then(() => { this.$modal.msgSuccess('救援已完工，已进入客户确认'); this.rescueOpen = false; this.getCases(); this.getWorkbench() }) }) },
    openDetail(row) {
      getAfterSaleCase(row.id).then(res => {
        this.detail = res.data
        this.handleForm = { targetStatus: '', handlerName: this.detail.handlerName || '', content: '' }
        this.detailOpen = true
        this.$nextTick(() => {
          if (this.$refs.handleFormRef) this.$refs.handleFormRef.clearValidate()
        })
      })
    },
    submitHandle() {
      this.$refs.handleFormRef.validate(valid => {
        if (!valid) return
        handleAfterSaleCase({
          caseId: this.detail.id,
          targetStatus: this.handleForm.targetStatus,
          handlerName: this.handleForm.handlerName,
          content: this.handleForm.content
        }).then(() => {
          this.$modal.msgSuccess('案件已更新')
          this.openDetail(this.detail)
          this.getCases()
          this.getWorkbench()
        })
      })
    },
    typeMeta(value) { const item = TYPES.find(item => item[0] === value); return item ? { label: item[1], type: item[2] } : { label: value || '-', type: 'info' } },
    statusMeta(value) { const item = STATUSES.find(item => item[0] === value); return item ? { label: item[1], type: item[2] } : { label: value || '-', type: 'info' } },
    priorityMeta(value) { return { low: { label: '低', type: 'info' }, normal: { label: '普通', type: '' }, high: { label: '高', type: 'warning' }, urgent: { label: '紧急', type: 'danger' } }[value] || { label: '普通', type: '' } },
    nextStatuses(status) { const map = { pending: ['assigned', 'processing', 'cancelled'], assigned: ['processing', 'cancelled'], processing: ['waiting_customer', 'closed', 'cancelled'], waiting_customer: ['processing', 'closed'] }; return (map[status] || []).map(value => ({ value, label: this.statusMeta(value).label })) }
  }
}
</script>

<style scoped>
.page-head,.drawer-head { display:flex; align-items:flex-start; justify-content:space-between; margin-bottom:20px; }
.page-title,.drawer-title { color:#303133; font-size:20px; font-weight:600; }
.page-subtitle,.drawer-subtitle { margin-top:7px; color:#909399; font-size:13px; }
.summary-row { margin-bottom:16px; }
.summary-card { min-height:82px; padding:14px; border:1px solid #e4e7ed; border-radius:4px; background:#fff; }.summary-card.clickable { cursor:pointer; }.summary-card.clickable:hover { border-color:#409eff; box-shadow:0 2px 8px rgba(64,158,255,.12); }
.summary-label { color:#909399; font-size:13px; }
.summary-value { margin-top:8px; color:#303133; font-size:24px; font-weight:600; }
.filter-form { margin-bottom:16px; padding:16px 16px 4px; background:#f8fafc; }
.drawer-content { padding:22px; }
section { margin-top:24px; }.section-title { margin-bottom:12px; font-size:15px; font-weight:600; }.action-row { display:flex; gap:8px; }.action-row .el-input { flex:1; }.operator { margin-left:8px; color:#909399; }
</style>
