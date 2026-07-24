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

    <el-dialog title="审核技师申请" :visible.sync="auditOpen" width="520px" append-to-body>
      <el-form :model="auditForm" label-width="90px"><el-form-item label="审核结果"><el-radio-group v-model="auditForm.auditStatus"><el-radio label="APPROVED">通过并允许接单</el-radio><el-radio label="REJECTED">驳回</el-radio></el-radio-group></el-form-item><el-form-item label="审核意见"><el-input v-model="auditForm.auditRemark" type="textarea" :rows="4" maxlength="500" show-word-limit /></el-form-item></el-form>
      <div slot="footer"><el-button type="primary" @click="submitAudit">确认审核</el-button><el-button @click="auditOpen = false">取消</el-button></div>
    </el-dialog>

    <el-drawer title="技师申请详情" :visible.sync="detailOpen" size="520px" append-to-body><div v-if="detail" class="detail">
      <el-descriptions :column="1" border><el-descriptions-item label="姓名">{{ detail.name }}</el-descriptions-item><el-descriptions-item label="手机号">{{ detail.phone }}</el-descriptions-item><el-descriptions-item label="账号关联">{{ detail.userId ? '已关联 App 账号' : '历史档案待使用同手机号注册 App 账号' }}</el-descriptions-item><el-descriptions-item label="申请服务">{{ types(detail.serviceTypes).map(typeText).join('、') }}</el-descriptions-item><el-descriptions-item label="服务区域">{{ detail.serviceArea }}</el-descriptions-item><el-descriptions-item label="从业年限">{{ detail.workYears || 0 }} 年</el-descriptions-item><el-descriptions-item label="历史服务次数">{{ detail.serviceCount || 0 }}</el-descriptions-item><el-descriptions-item label="审核状态">{{ auditText(detail.auditStatus) }}</el-descriptions-item><el-descriptions-item label="审核意见">{{ detail.auditRemark || '-' }}</el-descriptions-item><el-descriptions-item label="技能说明">{{ detail.skillSummary }}</el-descriptions-item><el-descriptions-item label="资质材料"><pre>{{ detail.certificateUrls || '未提交' }}</pre></el-descriptions-item></el-descriptions>
    </div></el-drawer>
  </div>
</template>

<script>
import { auditServiceTechnician, getServiceTechnician, listServiceTechnician, updateServiceTechnicianStatus } from '@/api/dist/serviceTechnician'

export default {
  name: 'DistServiceTechnician',
  data() { return { loading: false, total: 0, records: [], auditOpen: false, detailOpen: false, detail: null, query: { pageNum: 1, pageSize: 10, keyword: undefined, auditStatus: undefined }, auditForm: {} } },
  created() { this.getList() },
  methods: {
    getList() { this.loading = true; listServiceTechnician(this.query).then(res => { const page = res.data || {}; this.records = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) },
    search() { this.query.pageNum = 1; this.getList() },
    reset() { this.query = { pageNum: 1, pageSize: 10, keyword: undefined, auditStatus: undefined }; this.getList() },
    showDetail(row) { getServiceTechnician(row.id).then(res => { this.detail = res.data; this.detailOpen = true }) },
    openAudit(row) { this.auditForm = { technicianId: row.id, auditStatus: 'APPROVED', auditRemark: '' }; this.auditOpen = true },
    submitAudit() { auditServiceTechnician(this.auditForm).then(() => { this.$modal.msgSuccess('审核完成'); this.auditOpen = false; this.getList() }) },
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
</style>
