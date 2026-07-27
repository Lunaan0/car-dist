<template>
  <div class="app-container">
    <div class="page-head">
      <div><h2>服务技师管理</h2><p>审核上门维保与道路救援技师申请，并控制审核通过人员的接单资格。</p></div>
      <div class="count"><strong>{{ total }}</strong><span>份申请</span></div>
    </div>

    <el-form :model="query" inline size="small" class="query-form">
      <el-form-item label="关键字"><el-input v-model="query.keyword" clearable placeholder="姓名或手机号" @keyup.enter.native="search" /></el-form-item>
      <el-form-item label="审核状态"><el-select v-model="query.auditStatus" clearable placeholder="全部"><el-option label="待审核" value="PENDING" /><el-option label="已通过" value="APPROVED" /><el-option label="已驳回" value="REJECTED" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="search">查询</el-button><el-button icon="el-icon-refresh" @click="reset">重置</el-button></el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="records" border>
      <el-table-column label="技师" min-width="150"><template slot-scope="{ row }"><div>{{ row.name }}</div><small>{{ row.phone }}</small></template></el-table-column>
      <el-table-column label="账号" width="110" align="center"><template slot-scope="{ row }"><el-tag :type="row.userId ? 'success' : 'warning'" size="mini">{{ row.userId ? '已关联' : '待关联' }}</el-tag></template></el-table-column>
      <el-table-column label="申请服务" min-width="160"><template slot-scope="{ row }"><el-tag v-for="type in types(row.serviceTypes)" :key="type" size="mini" class="type-tag">{{ typeText(type) }}</el-tag></template></el-table-column>
      <el-table-column label="服务区域" prop="serviceArea" min-width="180" show-overflow-tooltip />
      <el-table-column label="从业年限" width="110" align="center"><template slot-scope="{ row }">{{ row.workYears || 0 }} 年</template></el-table-column>
      <el-table-column label="审核状态" width="105" align="center"><template slot-scope="{ row }"><el-tag :type="auditTag(row.auditStatus)" size="mini">{{ auditText(row.auditStatus) }}</el-tag></template></el-table-column>
      <el-table-column label="接单状态" width="105" align="center"><template slot-scope="{ row }"><el-tag :type="statusTag(row.serviceStatus)" size="mini">{{ statusText(row.serviceStatus) }}</el-tag></template></el-table-column>
      <el-table-column label="申请时间" width="170" align="center"><template slot-scope="{ row }">{{ parseTime(row.createTime) }}</template></el-table-column>
      <el-table-column label="操作" width="210" fixed="right" align="center"><template slot-scope="{ row }">
        <el-button type="text" size="mini" @click="showDetail(row)">详情</el-button>
        <el-button v-if="row.auditStatus === 'PENDING' && row.userId" v-hasPermi="['dist:service-technician:audit']" type="text" size="mini" @click="openAudit(row)">审核</el-button>
        <el-button v-if="row.auditStatus === 'APPROVED'" v-hasPermi="['dist:service-technician:status']" type="text" size="mini" @click="changeStatus(row)">{{ row.serviceStatus === 'AVAILABLE' ? '暂停接单' : '恢复接单' }}</el-button>
      </template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="getList" />

    <el-dialog title="审核技师申请" :visible.sync="auditOpen" width="560px" append-to-body @closed="resetAuditForm">
      <el-form ref="auditFormRef" :model="auditForm" :rules="auditRules" label-width="100px" class="audit-form">
        <el-form-item label="技师姓名">
          <span class="readonly-text">{{ auditForm.technicianName || '-' }}</span>
        </el-form-item>
        <el-form-item label="申请服务" class="readonly-line">
          <span class="readonly-text">{{ types(auditForm.serviceTypes).map(typeText).join('、') || '-' }}</span>
        </el-form-item>
        <el-form-item label="审核结果" prop="auditStatus">
          <el-radio-group v-model="auditForm.auditStatus">
            <el-radio label="APPROVED">通过并允许接单</el-radio>
            <el-radio label="REJECTED">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="审核意见" prop="auditRemark">
          <el-input
            v-model="auditForm.auditRemark"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            :placeholder="auditRemarkPlaceholder"
          />
          <div v-if="auditForm.auditStatus === 'REJECTED'" class="field-hint field-hint--danger">驳回时必须填写审核意见，便于申请人补充材料后重新提交</div>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button type="primary" :loading="auditLoading" @click="submitAudit">确认审核</el-button>
        <el-button @click="auditOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-drawer title="技师申请详情" :visible.sync="detailOpen" size="520px" append-to-body><div v-if="detail" class="detail">
      <el-descriptions :column="1" border><el-descriptions-item label="姓名">{{ detail.name }}</el-descriptions-item><el-descriptions-item label="手机号">{{ detail.phone }}</el-descriptions-item><el-descriptions-item label="账号关联">{{ detail.userId ? '已关联 App 账号' : '历史档案待使用同手机号注册 App 账号' }}</el-descriptions-item><el-descriptions-item label="申请服务">{{ types(detail.serviceTypes).map(typeText).join('、') }}</el-descriptions-item><el-descriptions-item label="服务区域">{{ detail.serviceArea }}</el-descriptions-item><el-descriptions-item label="从业年限">{{ detail.workYears || 0 }} 年</el-descriptions-item><el-descriptions-item label="历史服务次数">{{ detail.serviceCount || 0 }}</el-descriptions-item><el-descriptions-item label="审核状态">{{ auditText(detail.auditStatus) }}</el-descriptions-item><el-descriptions-item label="审核意见">{{ detail.auditRemark || '-' }}</el-descriptions-item><el-descriptions-item label="技能说明">{{ detail.skillSummary || '-' }}</el-descriptions-item><el-descriptions-item label="资质材料">
        <div v-if="certificates.length" class="cert-list">
          <div v-for="(cert, idx) in certificates" :key="idx" class="cert-item">
            <i class="el-icon-document cert-icon" />
            <a v-if="typeof cert === 'string' && /^https?:\/\//.test(cert)" :href="cert" target="_blank" rel="noopener" class="cert-link">{{ cert }}</a>
            <span v-else class="cert-text">{{ typeof cert === 'string' ? cert : JSON.stringify(cert) }}</span>
          </div>
        </div>
        <span v-else class="readonly-text">未提交</span>
      </el-descriptions-item></el-descriptions>
    </div></el-drawer>
  </div>
</template>

<script>
import { auditServiceTechnician, getServiceTechnician, listServiceTechnician, updateServiceTechnicianStatus } from '@/api/dist/serviceTechnician'
import { requiredSelect, conditionalRequiredRule, lengthRule } from '@/utils/dist-form-rules'

export default {
  name: 'DistServiceTechnician',
  data() {
    return {
      loading: false,
      total: 0,
      records: [],
      auditOpen: false,
      auditLoading: false,
      detailOpen: false,
      detail: null,
      query: { pageNum: 1, pageSize: 10, keyword: undefined, auditStatus: undefined },
      auditForm: {},
      // 审核表单校验规则：
      // - auditStatus：必填（必须明确通过或驳回）
      // - auditRemark：驳回时必填（条件必填），最长 500 字符
      //   通过时为非必填，但仍校验长度上限
      auditRules: {
        auditStatus: requiredSelect('审核结果'),
        auditRemark: [
          ...conditionalRequiredRule('审核意见', () => this.auditForm.auditStatus === 'REJECTED'),
          ...lengthRule('审核意见', 500)
        ]
      }
    }
  },
  computed: {
    auditRemarkPlaceholder() {
      return this.auditForm.auditStatus === 'REJECTED'
        ? '请填写驳回原因，便于申请人补充材料后重新提交'
        : '可填写补充说明（如：试用期 30 天、限接单区域等）'
    },
    // 详情面板资质材料解析：兼容字符串数组、JSON 字符串数组、对象数组
    certificates() {
      if (!this.detail) return []
      const raw = this.detail.certificateUrls
      if (!raw) return []
      if (Array.isArray(raw)) return raw
      if (typeof raw === 'string') {
        try {
          const parsed = JSON.parse(raw)
          return Array.isArray(parsed) ? parsed : [raw]
        } catch (e) {
          // 非 JSON 字符串，按逗号/换行切分后展示
          return raw.split(/[,，\n]/).map(item => item.trim()).filter(Boolean)
        }
      }
      return [raw]
    }
  },
  created() { this.getList() },
  methods: {
    getList() { this.loading = true; listServiceTechnician(this.query).then(res => { const page = res.data || {}; this.records = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) },
    search() { this.query.pageNum = 1; this.getList() },
    reset() { this.query = { pageNum: 1, pageSize: 10, keyword: undefined, auditStatus: undefined }; this.getList() },
    showDetail(row) { getServiceTechnician(row.id).then(res => { this.detail = res.data; this.detailOpen = true }) },
    openAudit(row) {
      // 打开审核弹窗时回填技师信息，并重置审核意见与校验状态
      this.auditForm = {
        technicianId: row.id,
        technicianName: row.name,
        serviceTypes: row.serviceTypes,
        auditStatus: 'APPROVED',
        auditRemark: ''
      }
      this.auditOpen = true
      this.$nextTick(() => {
        if (this.$refs.auditFormRef) this.$refs.auditFormRef.clearValidate()
      })
    },
    resetAuditForm() {
      // 弹窗完全关闭后清理校验残留，避免下次打开仍显示红色错误
      if (this.$refs.auditFormRef) this.$refs.auditFormRef.resetFields()
      this.auditForm = {}
    },
    submitAudit() {
      this.$refs.auditFormRef.validate(valid => {
        if (!valid) return
        this.auditLoading = true
        auditServiceTechnician(this.auditForm).then(() => {
          this.$modal.msgSuccess('审核完成')
          this.auditOpen = false
          this.getList()
        }).finally(() => { this.auditLoading = false })
      })
    },
    changeStatus(row) { const next = row.serviceStatus === 'AVAILABLE' ? 'RESTING' : 'AVAILABLE'; const action = next === 'AVAILABLE' ? '恢复接单' : '暂停接单'; this.$modal.confirm('确认' + action + '“' + row.name + '”吗？').then(() => updateServiceTechnicianStatus({ technicianId: row.id, serviceStatus: next })).then(() => { this.$modal.msgSuccess(action + '成功'); this.getList() }).catch(() => {}) },
    types(value) { return value ? value.split(',') : [] },
    typeText(value) { return value === 'MAINTENANCE' ? '上门维保' : value === 'RESCUE' ? '道路救援' : value },
    auditText(value) { return { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }[value] || value },
    statusText(value) { return { AVAILABLE: '可接单', RESTING: '暂停接单', DISABLED: '已停用' }[value] || value },
    auditTag(value) { return value === 'APPROVED' ? 'success' : value === 'REJECTED' ? 'danger' : 'warning' },
    statusTag(value) { return value === 'AVAILABLE' ? 'success' : value === 'RESTING' ? 'info' : 'danger' }
  }
}
</script>

<style scoped>
.page-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 16px; }
.page-head h2 { margin: 0; font-size: 20px; font-weight: 600; }
.page-head p { margin: 7px 0 0; color: #606266; }
.count { display: flex; align-items: baseline; gap: 6px; color: #909399; }
.count strong { font-size: 28px; color: #303133; }
.query-form { padding: 14px 16px 2px; margin-bottom: 16px; background: #f8fafc; border: 1px solid #ebeef5; }
.type-tag + .type-tag { margin-left: 6px; }
small { color: #909399; }
.detail { padding: 0 18px 24px; }
pre { margin: 0; white-space: pre-wrap; word-break: break-all; font-family: inherit; }

/* 审核弹窗 */
.audit-form .el-radio { margin-right: 24px; }
.readonly-text { color: #303133; font-weight: 500; }
.readonly-line >>> .el-form-item__content { line-height: 1.6; }
.field-hint { margin-top: 6px; font-size: 12px; color: #909399; line-height: 1.5; }
.field-hint--danger { color: #f56c6c; }

/* 资质材料列表 */
.cert-list { display: flex; flex-direction: column; gap: 6px; }
.cert-item { display: flex; align-items: center; gap: 6px; padding: 6px 10px; background: #f8fafc; border: 1px solid #ebeef5; border-radius: 4px; font-size: 13px; }
.cert-icon { color: #409eff; flex-shrink: 0; }
.cert-link { color: #409eff; text-decoration: none; word-break: break-all; }
.cert-link:hover { text-decoration: underline; }
.cert-text { color: #606266; word-break: break-all; }
</style>
