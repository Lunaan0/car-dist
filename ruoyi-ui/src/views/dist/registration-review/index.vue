<template>
  <div class="app-container registration-review-page">
    <el-alert class="process-alert" title="港澳台居民注册时无国内短信通道，实名资料由人工核验证件照后放行；通过后用户重新微信登录即可进入。" type="info" :closable="false" show-icon />
    <el-form :model="query" :inline="true" size="small" class="query-form">
      <el-form-item label="审核状态">
        <el-select v-model="query.auditStatus" placeholder="待审核" style="width: 140px" @change="search">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="手机号">
        <el-input v-model.trim="query.phone" clearable placeholder="手机号（含区号）" prefix-icon="el-icon-search" style="width: 180px" @keyup.enter.native="search" />
      </el-form-item>
      <el-form-item label="姓名">
        <el-input v-model.trim="query.realName" clearable placeholder="真实姓名" prefix-icon="el-icon-search" style="width: 150px" @keyup.enter.native="search" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="search">查询</el-button>
        <el-button icon="el-icon-refresh" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column label="用户" min-width="150" show-overflow-tooltip>
        <template slot-scope="scope">
          <div class="primary-text">{{ scope.row.realName || '-' }}</div>
          <div class="secondary-text">{{ scope.row.username || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="手机号" min-width="140" show-overflow-tooltip>
        <template slot-scope="scope">
          <div>{{ scope.row.phone || '-' }}</div>
          <div class="secondary-text">区号 {{ scope.row.phoneRegion || '86' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="证件类型" width="180" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.idCardTypeMessage || '-' }}</template>
      </el-table-column>
      <el-table-column label="证件号" width="170" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.maskedIdCardNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="审核状态" width="110" align="center">
        <template slot-scope="scope">
          <el-tag size="mini" :type="statusType(scope.row.auditStatus)">{{ scope.row.auditStatusMessage || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="驳回原因" min-width="150" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.auditRemark || '-' }}</template>
      </el-table-column>
      <el-table-column label="注册时间" prop="createTime" width="165" align="center" />
      <el-table-column label="操作" width="160" fixed="right" align="center">
        <template slot-scope="scope">
          <el-button v-hasPermi="['dist:registration:query']" type="text" size="mini" @click="openDetail(scope.row.id)">详情</el-button>
          <el-button v-if="scope.row.auditStatus === 'PENDING'" v-hasPermi="['dist:registration:review']" type="text" size="mini" @click="approve(scope.row)">通过</el-button>
          <el-button v-if="scope.row.auditStatus === 'PENDING'" v-hasPermi="['dist:registration:review']" type="text" size="mini" class="reject-button" @click="openReject(scope.row)">驳回</el-button>
        </template>
      </el-table-column>
      <template slot="empty"><div class="empty-state">当前没有待审核的实名注册记录</div></template>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="load" />

    <el-dialog title="实名注册详情" :visible.sync="detailVisible" width="560px" append-to-body>
      <div v-loading="detailLoading">
        <el-descriptions v-if="detail" :column="2" border size="small">
          <el-descriptions-item label="用户">{{ detail.realName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="账号">{{ detail.username || '-' }}</el-descriptions-item>
          <el-descriptions-item label="手机号">{{ detail.phone || '-' }}</el-descriptions-item>
          <el-descriptions-item label="区号">{{ detail.phoneRegion || '86' }}</el-descriptions-item>
          <el-descriptions-item label="证件类型">{{ detail.idCardTypeMessage || '-' }}</el-descriptions-item>
          <el-descriptions-item label="证件号">{{ detail.idCardNo || detail.maskedIdCardNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审核状态">{{ detail.auditStatusMessage || '-' }}</el-descriptions-item>
          <el-descriptions-item label="注册时间">{{ detail.createTime || '-' }}</el-descriptions-item>
          <el-descriptions-item label="驳回原因" :span="2">{{ detail.auditRemark || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div class="drawer-title">证件照</div>
        <div v-if="detail && detail.idCardImageUrls && detail.idCardImageUrls.length" class="cert-images">
          <el-image
            v-for="(url, index) in detail.idCardImageUrls"
            :key="index"
            class="cert-image"
            :src="url"
            :preview-src-list="detail.idCardImageUrls"
            fit="cover" />
        </div>
        <div v-else class="empty-state">未上传证件照</div>
      </div>
      <div slot="footer">
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button v-if="detail && detail.auditStatus === 'PENDING'" v-hasPermi="['dist:registration:review']" type="primary" :loading="submitting" @click="approve(detail)">通过</el-button>
        <el-button v-if="detail && detail.auditStatus === 'PENDING'" v-hasPermi="['dist:registration:review']" type="danger" :loading="submitting" @click="openReject(detail)">驳回</el-button>
      </div>
    </el-dialog>

    <el-dialog title="驳回实名注册" :visible.sync="rejectVisible" width="480px" append-to-body>
      <el-form ref="rejectForm" :model="rejectForm" :rules="rejectRules" label-width="82px">
        <el-form-item label="申请人">{{ rejectForm.row ? rejectForm.row.realName : '-' }}</el-form-item>
        <el-form-item label="驳回原因" prop="remark">
          <el-input v-model.trim="rejectForm.remark" type="textarea" :rows="4" maxlength="255" show-word-limit placeholder="请说明未通过原因，用户需联系客服补充资料后重新提交" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="submitReject">确认驳回</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listRegistrationReviews, getRegistrationReview, approveRegistrationReview, rejectRegistrationReview } from '@/api/dist/registrationReview'

export default {
  name: 'RegistrationReview',
  data() {
    return {
      statusOptions: [
        { value: 'PENDING', label: '待审核' },
        { value: 'APPROVED', label: '审核通过' },
        { value: 'REJECTED', label: '审核驳回' },
        { value: 'AUTO_VERIFIED', label: '自动核验通过' }
      ],
      query: { pageNum: 1, pageSize: 10, auditStatus: 'PENDING', phone: '', realName: '' },
      rows: [],
      total: 0,
      loading: false,
      detailVisible: false,
      detailLoading: false,
      detail: null,
      rejectVisible: false,
      rejectForm: { row: null, remark: '' },
      rejectRules: { remark: [{ required: true, message: '请填写驳回原因', trigger: 'blur' }] },
      submitting: false
    }
  },
  created() {
    this.load()
  },
  methods: {
    load() {
      this.loading = true
      listRegistrationReviews(this.query).then(res => {
        const data = res.data || {}
        this.rows = data.records || []
        this.total = Number(data.total) || 0
      }).finally(() => {
        this.loading = false
      })
    },
    search() {
      this.query.pageNum = 1
      this.load()
    },
    reset() {
      this.query = { pageNum: 1, pageSize: 10, auditStatus: 'PENDING', phone: '', realName: '' }
      this.load()
    },
    statusType(status) {
      if (status === 'PENDING') return 'warning'
      if (status === 'APPROVED' || status === 'AUTO_VERIFIED') return 'success'
      if (status === 'REJECTED') return 'danger'
      return 'info'
    },
    openDetail(id) {
      this.detailVisible = true
      this.detailLoading = true
      this.detail = null
      getRegistrationReview(id).then(res => {
        this.detail = res.data || null
      }).finally(() => {
        this.detailLoading = false
      })
    },
    approve(row) {
      this.$confirm(`确认通过「${row.realName}」的实名审核？通过后该用户可正常登录使用。`, '审核通过', { type: 'warning' }).then(() => {
        this.submitting = true
        approveRegistrationReview(row.id).then(() => {
          this.$modal.msgSuccess('已通过')
          this.detailVisible = false
          this.load()
        }).finally(() => {
          this.submitting = false
        })
      }).catch(() => {})
    },
    openReject(row) {
      this.rejectForm = { row, remark: '' }
      this.rejectVisible = true
      this.$nextTick(() => {
        if (this.$refs.rejectForm) this.$refs.rejectForm.clearValidate()
      })
    },
    submitReject() {
      this.$refs.rejectForm.validate(valid => {
        if (!valid) return
        this.submitting = true
        rejectRegistrationReview(this.rejectForm.row.id, this.rejectForm.remark).then(() => {
          this.$modal.msgSuccess('已驳回')
          this.rejectVisible = false
          this.detailVisible = false
          this.load()
        }).finally(() => {
          this.submitting = false
        })
      })
    }
  }
}
</script>

<style scoped>
.process-alert { margin-bottom: 12px; }
.query-form { margin-bottom: 12px; }
.primary-text { font-weight: 500; color: #303133; }
.secondary-text { font-size: 12px; color: #909399; }
.empty-state { padding: 24px 0; color: #909399; text-align: center; }
.drawer-title { margin: 16px 0 8px; font-weight: 500; color: #303133; }
.cert-images { display: flex; gap: 12px; flex-wrap: wrap; }
.cert-image { width: 220px; height: 140px; border-radius: 6px; border: 1px solid #ebeef5; background: #f5f7fa; }
.reject-button { color: #f56c6c; }
</style>
