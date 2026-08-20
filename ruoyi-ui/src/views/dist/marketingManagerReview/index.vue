<template>
  <div class="app-container manager-review-page">
    <el-alert
      class="process-alert"
      title="审核通过后立即成为营销主管，不创建合同，也不会切换申请人的车主或业务员账号。"
      type="info"
      :closable="false"
      show-icon
    />

    <el-form ref="queryForm" :model="query" :inline="true" size="small" class="query-form">
      <el-form-item label="申请人">
        <el-input
          v-model.trim="query.keyword"
          clearable
          placeholder="姓名、账号或手机号"
          prefix-icon="el-icon-search"
          @keyup.enter.native="handleQuery"
        />
      </el-form-item>
      <el-form-item label="申请门店">
        <el-select v-model="query.storeId" clearable filterable placeholder="全部门店">
          <el-option v-for="store in stores" :key="store.storeId" :label="store.storeName" :value="store.storeId" />
        </el-select>
      </el-form-item>
      <el-form-item label="申请状态">
        <el-select v-model="query.status" placeholder="请选择状态">
          <el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button>
        <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column label="申请人" min-width="150" show-overflow-tooltip>
        <template slot-scope="scope">
          <div class="applicant-name">{{ displayName(scope.row) }}</div>
          <div class="secondary-text">{{ scope.row.username || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="手机号" prop="phone" width="135" />
      <el-table-column label="基础身份" width="100" align="center">
        <template slot-scope="scope">
          <el-tag size="mini" effect="plain">{{ roleLabel(scope.row.baseRole) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="达标进度" width="110" align="center">
        <template slot-scope="scope">
          {{ scope.row.qualifiedOrderCount || 0 }} / {{ scope.row.targetOrderCount || 0 }} 单
        </template>
      </el-table-column>
      <el-table-column label="申请门店" min-width="190" show-overflow-tooltip>
        <template slot-scope="scope">
          <div>{{ scope.row.storeName || '-' }}</div>
          <div class="secondary-text">{{ scope.row.companyName || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="申请时间" prop="applyTime" width="165" align="center" />
      <el-table-column label="状态" width="100" align="center">
        <template slot-scope="scope">
          <el-tag :type="statusType(scope.row.status)" size="mini">{{ statusLabel(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="审核信息" min-width="190" show-overflow-tooltip>
        <template slot-scope="scope">
          <span v-if="scope.row.status === 'pending_store_review'" class="secondary-text">等待审核</span>
          <template v-else>
            <div>{{ scope.row.rejectReason || (scope.row.status === 'effective' ? '审核通过，已生效' : '-') }}</div>
            <div v-if="scope.row.approvedAt" class="secondary-text">{{ scope.row.approvedAt }}</div>
          </template>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="130" fixed="right" align="center">
        <template slot-scope="scope">
          <template v-if="scope.row.status === 'pending_store_review'">
            <el-button type="text" size="mini" @click="handleApprove(scope.row)" v-hasPermi="['dist:marketingManager:audit']">通过</el-button>
            <el-button type="text" size="mini" class="reject-button" @click="openReject(scope.row)" v-hasPermi="['dist:marketingManager:audit']">拒绝</el-button>
          </template>
          <span v-else class="secondary-text">已处理</span>
        </template>
      </el-table-column>
      <template slot="empty">
        <div class="empty-state">当前筛选条件下没有营销主管申请</div>
      </template>
    </el-table>

    <pagination
      v-show="total > 0"
      :total="total"
      :page.sync="query.pageNum"
      :limit.sync="query.pageSize"
      @pagination="load"
    />

    <el-dialog title="拒绝营销主管申请" :visible.sync="rejectVisible" width="480px" append-to-body>
      <el-form ref="rejectForm" :model="rejectForm" :rules="rejectRules" label-width="82px">
        <el-form-item label="申请人">{{ rejectForm.row ? displayName(rejectForm.row) : '-' }}</el-form-item>
        <el-form-item label="驳回原因" prop="reason">
          <el-input
            v-model.trim="rejectForm.reason"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请说明未通过原因，申请人可在 App 中查看并重新选择门店"
          />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="submitReject">确认拒绝</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { approveMarketingManager, listMarketingManagerApplications, listMarketingManagerStores, rejectMarketingManager } from '@/api/dist/marketingManager'

const DEFAULT_QUERY = () => ({ pageNum: 1, pageSize: 10, keyword: '', storeId: undefined, status: 'pending_store_review' })

export default {
  name: 'DistMarketingManagerReview',
  data() {
    return {
      loading: false,
      submitting: false,
      rows: [],
      stores: [],
      total: 0,
      query: DEFAULT_QUERY(),
      statuses: [
        { label: '待审核', value: 'pending_store_review' },
        { label: '已驳回', value: 'rejected' },
        { label: '已生效', value: 'effective' }
      ],
      rejectVisible: false,
      rejectForm: { row: null, reason: '' },
      rejectRules: { reason: [{ required: true, message: '请填写驳回原因', trigger: 'blur' }] }
    }
  },
  created() {
    this.loadStores()
    this.load()
  },
  methods: {
    loadStores() {
      listMarketingManagerStores().then(response => { this.stores = response.data || [] })
    },
    load() {
      this.loading = true
      listMarketingManagerApplications(this.query).then(response => {
        const data = response.data || {}
        this.rows = data.records || []
        this.total = Number(data.total || 0)
      }).finally(() => { this.loading = false })
    },
    handleQuery() {
      this.query.pageNum = 1
      this.load()
    },
    resetQuery() {
      this.query = DEFAULT_QUERY()
      this.load()
    },
    handleApprove(row) {
      const name = this.displayName(row)
      this.$confirm(`确认通过 ${name} 的申请吗？通过后营销主管资格立即生效，无需签署合同。`, '通过申请', {
        confirmButtonText: '确认通过',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => approveMarketingManager(row.userId)).then(() => {
        this.$modal.msgSuccess('审核已通过，营销主管资格已生效')
        this.load()
      }).catch(() => {})
    },
    openReject(row) {
      this.rejectForm = { row, reason: '' }
      this.rejectVisible = true
      this.$nextTick(() => this.$refs.rejectForm && this.$refs.rejectForm.clearValidate())
    },
    submitReject() {
      this.$refs.rejectForm.validate(valid => {
        if (!valid || this.submitting) return
        this.submitting = true
        rejectMarketingManager(this.rejectForm.row.userId, this.rejectForm.reason).then(() => {
          this.$modal.msgSuccess('申请已拒绝')
          this.rejectVisible = false
          this.load()
        }).finally(() => { this.submitting = false })
      })
    },
    displayName(row) { return row.realName || row.username || `用户 ${row.userId}` },
    roleLabel(role) { return role === 'owner' ? '车主' : (role === 'salesman' ? '业务员' : role || '-') },
    statusLabel(status) { return (this.statuses.find(item => item.value === status) || {}).label || status },
    statusType(status) { return status === 'effective' ? 'success' : (status === 'rejected' ? 'danger' : 'warning') }
  }
}
</script>

<style scoped>
.manager-review-page { min-height: calc(100vh - 84px); }
.process-alert { margin-bottom: 16px; }
.query-form { padding: 14px 14px 0; margin-bottom: 14px; background: #f7f8fa; border: 1px solid #ebeef5; }
.query-form .el-input { width: 220px; }
.query-form .el-select { width: 190px; }
.applicant-name { color: #303133; font-weight: 600; }
.secondary-text { color: #909399; font-size: 12px; line-height: 20px; }
.reject-button { color: #f56c6c; }
.empty-state { padding: 22px 0; color: #909399; }
@media (max-width: 768px) {
  .query-form .el-input,
  .query-form .el-select { width: 100%; }
}
</style>
