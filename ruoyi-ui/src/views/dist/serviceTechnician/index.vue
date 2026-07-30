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
      <el-table-column label="操作" width="250" fixed="right" align="center"><template slot-scope="{ row }">
        <el-button type="text" size="mini" @click="showDetail(row)">详情</el-button>
        <el-button v-hasPermi="['dist:service-technician:edit']" type="text" size="mini" @click="openProfileEdit(row)">编辑资料</el-button>
        <el-button v-if="row.userId && hasPendingSkills(row)" v-hasPermi="['dist:service-technician:audit']" type="text" size="mini" @click="showSkillAudit(row)">审核技能</el-button>
      </template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="getList" />

    <el-dialog title="审核技师技能" :visible.sync="auditOpen" width="560px" append-to-body @closed="resetAuditForm">
      <el-form ref="auditFormRef" :model="auditForm" :rules="auditRules" label-width="100px" class="audit-form">
        <el-form-item label="技师姓名">
          <span class="readonly-text">{{ auditForm.technicianName || '-' }}</span>
        </el-form-item>
        <el-form-item label="申请技能" class="readonly-line">
          <span class="readonly-text">{{ auditForm.skillName || '-' }}</span>
        </el-form-item>
        <el-form-item label="审核结果" prop="auditStatus">
          <el-radio-group v-model="auditForm.auditStatus">
            <el-radio label="APPROVED">通过该技能</el-radio>
            <el-radio label="REJECTED">驳回该技能</el-radio>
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

    <el-dialog title="编辑技师资料" :visible.sync="profileEditOpen" width="600px" append-to-body @closed="resetProfileEditForm">
      <el-form ref="profileEditFormRef" :model="profileEditForm" :rules="profileEditRules" label-width="92px">
        <el-form-item label="服务区域" prop="serviceArea">
          <el-input v-model="profileEditForm.serviceArea" maxlength="255" show-word-limit placeholder="例如：江西省南昌市" />
        </el-form-item>
        <el-form-item label="从业年限" prop="workYears">
          <el-input-number v-model="profileEditForm.workYears" :min="0" :max="80" :precision="0" controls-position="right" />
          <span class="form-suffix">年</span>
        </el-form-item>
        <el-divider content-position="left">技能接单状态</el-divider>
        <div v-loading="profileSkillLoading" class="profile-skill-list">
          <div v-for="skill in profileEditSkills" :key="skill.id" class="profile-skill-row">
            <div class="profile-skill-main">
              <span class="profile-skill-name">{{ skill.skillName || skill.skillCode }}</span>
              <el-tag size="mini" :type="auditTag(skill.auditStatus)">{{ auditText(skill.auditStatus) }}</el-tag>
              <el-tag v-if="skill.auditStatus === 'APPROVED'" size="mini" :type="statusTag(skill.serviceStatus)">{{ statusText(skill.serviceStatus) }}</el-tag>
            </div>
            <el-button
              v-if="skill.auditStatus === 'APPROVED'"
              type="text"
              size="mini"
              :loading="skillStatusLoading[skill.id] === true"
              @click="toggleProfileSkillStatus(skill)"
            >{{ skill.serviceStatus === 'AVAILABLE' ? '暂停此技能' : '恢复此技能' }}</el-button>
            <span v-else class="profile-skill-disabled">审核通过后可调整</span>
          </div>
          <el-empty v-if="!profileSkillLoading && !profileEditSkills.length" :image-size="48" description="暂未提交技能" />
        </div>
      </el-form>
      <div slot="footer">
        <el-button type="primary" :loading="profileEditLoading" @click="submitProfileEdit">保存</el-button>
        <el-button @click="profileEditOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-drawer :title="drawerTitle" :visible.sync="detailOpen" size="720px" append-to-body @closed="resetDrawer">
      <div v-if="detail" class="detail">
        <section class="profile-overview">
          <el-avatar :size="52" :src="detail.avatar" class="profile-avatar">{{ (detail.name || '技').slice(0, 1) }}</el-avatar>
          <div class="profile-main">
            <div class="profile-title"><strong>{{ detail.name || '-' }}</strong><span>{{ detail.phone || '-' }}</span></div>
            <div class="profile-tags">
              <el-tag size="mini" :type="auditTag(detail.auditStatus)">{{ auditText(detail.auditStatus) }}</el-tag>
              <el-tag size="mini" :type="statusTag(detail.serviceStatus)">{{ statusText(detail.serviceStatus) }}</el-tag>
              <el-tag size="mini" :type="detail.userId ? 'success' : 'warning'">{{ detail.userId ? '已关联 App 账号' : '历史档案待关联' }}</el-tag>
              <el-tag v-if="drawerMode === 'audit'" size="mini" type="warning">待审核 {{ pendingSkills.length }} 项</el-tag>
            </div>
          </div>
          <div class="profile-stats">
            <div><strong>{{ detail.serviceCount || 0 }}</strong><span>累计服务</span></div>
            <div><strong>{{ detail.rating || '0.0' }}</strong><span>服务评分</span></div>
          </div>
        </section>

        <section v-if="drawerMode === 'detail'" class="detail-section">
          <div class="section-heading"><span>基础档案</span><small>审核通过后新增技能不会修改技能说明</small></div>
          <div class="detail-grid">
            <div class="detail-field"><span>服务域</span><strong>{{ types(detail.serviceTypes).map(typeText).join('、') || '-' }}</strong></div>
            <div class="detail-field"><span>从业年限</span><strong>{{ detail.workYears || 0 }} 年</strong></div>
            <div class="detail-field detail-field--wide"><span>服务区域</span><strong>{{ detail.serviceArea || '-' }}</strong></div>
            <div class="detail-field detail-field--wide"><span>技能说明</span><strong class="detail-long-text">{{ detail.skillSummary || '-' }}</strong></div>
            <div v-if="detail.auditRemark" class="detail-field detail-field--wide"><span>整体审核意见</span><strong class="detail-long-text">{{ detail.auditRemark }}</strong></div>
          </div>
        </section>

        <section class="detail-section skill-section" :class="{ 'skill-section--audit': drawerMode === 'audit' }">
          <div class="section-heading"><span>{{ drawerMode === 'audit' ? '待审核技能' : '技能申请' }}</span><small>{{ displaySkills.length }} 项</small></div>
          <div v-if="displaySkills.length" class="skill-list">
            <article v-for="skill in displaySkills" :key="skill.id || skill.skillCode" class="skill-card" :class="{ 'skill-card--pending': drawerMode === 'audit' }">
              <div class="skill-card-head">
                <div class="skill-card-title">
                  <strong>{{ skill.skillName || skill.skillCode }}</strong>
                  <el-tag size="mini" :type="auditTag(skill.auditStatus)">{{ auditText(skill.auditStatus) }}</el-tag>
                </div>
                <el-button v-if="drawerMode === 'audit' && detail.userId && skill.auditStatus === 'PENDING'" v-hasPermi="['dist:service-technician:audit']" type="primary" plain size="mini" @click="openSkillAudit(skill)">开始审核</el-button>
              </div>
              <p v-if="skill.auditRemark" class="skill-audit-remark">{{ skill.auditRemark }}</p>
              <div v-if="materialItems(skill.certificateUrls).length" class="material-list">
                <div v-for="material in materialItems(skill.certificateUrls)" :key="material.objectKey" class="material-row">
                  <el-image v-if="material.isImage" class="material-image" :src="material.url" :preview-src-list="[material.url]" fit="cover" />
                  <i v-else class="el-icon-document material-icon" />
                  <span class="material-name" :title="material.name">{{ material.name }}</span>
                  <el-button type="text" size="mini" @click="openMaterial(material)">{{ material.isImage ? '预览' : '查看文件' }}</el-button>
                </div>
              </div>
              <span v-else class="empty-material">未提交证明材料</span>
            </article>
          </div>
          <el-empty v-else :image-size="56" :description="drawerMode === 'audit' ? '暂无待审核技能' : '暂未提交技能申请'" />
        </section>

        <section v-if="drawerMode === 'detail' && certificates.length" class="detail-section legacy-material-section">
          <div class="section-heading"><span>历史档案材料</span><small>仅供核验</small></div>
          <div class="material-list">
            <div v-for="material in certificates" :key="material.objectKey" class="material-row">
              <el-image v-if="material.isImage" class="material-image" :src="material.url" :preview-src-list="[material.url]" fit="cover" />
              <i v-else class="el-icon-document material-icon" />
              <span class="material-name" :title="material.name">{{ material.name }}</span>
              <el-button type="text" size="mini" @click="openMaterial(material)">{{ material.isImage ? '预览' : '查看文件' }}</el-button>
            </div>
          </div>
        </section>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { auditServiceTechnician, getServiceTechnician, listServiceTechnician, updateServiceTechnicianProfile, updateServiceTechnicianSkillStatus } from '@/api/dist/serviceTechnician'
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
      profileEditOpen: false,
      profileEditLoading: false,
      profileSkillLoading: false,
      skillStatusLoading: {},
      detailOpen: false,
      drawerMode: 'detail',
      detail: null,
      query: { pageNum: 1, pageSize: 10, keyword: undefined, auditStatus: undefined },
      auditForm: {},
      profileEditForm: { technicianId: undefined, serviceArea: '', workYears: undefined },
      profileEditSkills: [],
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
      },
      profileEditRules: {
        serviceArea: [
          { required: true, message: '服务区域不能为空', trigger: 'blur' },
          { max: 255, message: '服务区域不能超过255个字符', trigger: 'blur' }
        ],
        workYears: [
          { required: true, message: '从业年限不能为空', trigger: 'change' },
          { type: 'number', min: 0, max: 80, message: '从业年限须为0到80之间的整数', trigger: 'change' }
        ]
      }
    }
  },
  computed: {
    auditRemarkPlaceholder() {
      return this.auditForm.auditStatus === 'REJECTED'
        ? '请填写该技能的驳回原因，便于技师补充材料后重新提交'
        : '可填写该技能的补充审核说明'
    },
    drawerTitle() {
      return this.drawerMode === 'audit' ? '审核技师技能' : '技师详情'
    },
    pendingSkills() {
      return ((this.detail && this.detail.skills) || []).filter(skill => skill.auditStatus === 'PENDING')
    },
    displaySkills() {
      return this.drawerMode === 'audit' ? this.pendingSkills : ((this.detail && this.detail.skills) || [])
    },
    // 新数据保存 objectKey，旧数据可能是完整 URL；两种格式均在前端转换为当前环境下的可访问材料。
    certificates() {
      if (!this.detail) return []
      return this.materialItems(this.detail.certificateUrls)
    }
  },
  created() { this.getList() },
  methods: {
    getList() { this.loading = true; listServiceTechnician(this.query).then(res => { const page = res.data || {}; this.records = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) },
    search() { this.query.pageNum = 1; this.getList() },
    reset() { this.query = { pageNum: 1, pageSize: 10, keyword: undefined, auditStatus: undefined }; this.getList() },
    showDetail(row) { this.openDrawer(row, 'detail') },
    showSkillAudit(row) { this.openDrawer(row, 'audit') },
    openDrawer(row, mode) {
      getServiceTechnician(row.id).then(res => {
        this.detail = res.data
        this.drawerMode = mode
        this.detailOpen = true
      })
    },
    refreshDrawer() {
      if (this.detail) this.openDrawer(this.detail, this.drawerMode)
    },
    resetDrawer() {
      this.detail = null
      this.drawerMode = 'detail'
    },
    openProfileEdit(row) {
      this.profileEditOpen = true
      this.profileSkillLoading = true
      // 编辑弹窗始终读取详情接口，确保操作的是当前已审核技能，而不是列表页中的过期状态。
      getServiceTechnician(row.id).then(res => {
        const technician = res.data || {}
        this.profileEditForm = {
          technicianId: technician.id,
          serviceArea: technician.serviceArea || '',
          workYears: technician.workYears == null ? undefined : Number(technician.workYears)
        }
        this.profileEditSkills = technician.skills || []
        this.$nextTick(() => {
          if (this.$refs.profileEditFormRef) this.$refs.profileEditFormRef.clearValidate()
        })
      }).finally(() => {
        this.profileSkillLoading = false
      })
    },
    resetProfileEditForm() {
      if (this.$refs.profileEditFormRef) this.$refs.profileEditFormRef.resetFields()
      this.profileEditForm = { technicianId: undefined, serviceArea: '', workYears: undefined }
      this.profileEditSkills = []
      this.skillStatusLoading = {}
    },
    toggleProfileSkillStatus(skill) {
      const next = skill.serviceStatus === 'AVAILABLE' ? 'RESTING' : 'AVAILABLE'
      const action = next === 'AVAILABLE' ? '恢复' : '暂停'
      this.$modal.confirm(`确认${action}“${skill.skillName || skill.skillCode}”技能吗？`).then(() => {
        this.$set(this.skillStatusLoading, skill.id, true)
        return updateServiceTechnicianSkillStatus({
          technicianId: this.profileEditForm.technicianId,
          skillId: skill.id,
          serviceStatus: next
        })
      }).then(() => {
        skill.serviceStatus = next
        this.$modal.msgSuccess(`${action}技能成功`)
        this.getList()
        if (this.detail && this.detail.id === this.profileEditForm.technicianId) this.refreshDrawer()
      }).catch(() => {}).finally(() => {
        this.$set(this.skillStatusLoading, skill.id, false)
      })
    },
    submitProfileEdit() {
      this.$refs.profileEditFormRef.validate(valid => {
        if (!valid) return
        this.profileEditLoading = true
        const payload = {
          technicianId: this.profileEditForm.technicianId,
          serviceArea: this.profileEditForm.serviceArea.trim(),
          workYears: this.profileEditForm.workYears
        }
        updateServiceTechnicianProfile(payload).then(() => {
          this.$modal.msgSuccess('技师资料已更新')
          this.profileEditOpen = false
          this.getList()
          if (this.detail && this.detail.id === payload.technicianId) this.refreshDrawer()
        }).finally(() => { this.profileEditLoading = false })
      })
    },
    openSkillAudit(skill) {
      if (!this.detail || !skill || skill.auditStatus !== 'PENDING') return
      // 每次弹窗只携带当前技能的 ID，服务端会拒绝未指定或批量技能审核的请求。
      this.auditForm = {
        technicianId: this.detail.id,
        technicianName: this.detail.name,
        skillId: skill.id,
        skillName: skill.skillName || skill.skillCode,
        auditStatus: 'APPROVED',
        auditRemark: ''
      }
      this.auditOpen = true
      this.$nextTick(() => {
        if (this.$refs.auditFormRef) this.$refs.auditFormRef.clearValidate()
      })
    },
    hasPendingSkills(row) { return (row.skills || []).some(skill => skill.auditStatus === 'PENDING') },
    splitCertificates(raw) {
      if (!raw) return []
      if (Array.isArray(raw)) return raw
      if (typeof raw === 'string') {
        try {
          const parsed = JSON.parse(raw)
          return Array.isArray(parsed) ? parsed : [raw]
        } catch (e) {
          return raw.split(/[,，\n]/).map(item => item.trim()).filter(Boolean)
        }
      }
      return [String(raw)]
    },
    materialItems(raw) {
      return this.splitCertificates(raw).map((item, index) => this.normalizeMaterial(item, index)).filter(Boolean)
    },
    normalizeMaterial(item, index) {
      const source = item && typeof item === 'object' ? item : { objectKey: item }
      const objectKey = this.extractObjectKey(source.objectKey || source.accessUrl || source.url)
      if (!objectKey) return null
      const name = source.originalFilename || source.fileName || this.fileName(objectKey) || `证明材料 ${index + 1}`
      return {
        objectKey,
        name,
        isImage: source.isImage === true || /\.(jpg|jpeg|png|gif|webp|bmp)$/i.test(name),
        url: this.publicObjectUrl(objectKey)
      }
    },
    extractObjectKey(value) {
      const source = String(value || '').trim()
      if (!source) return ''
      const marker = '/app/storage/public/'
      const markerIndex = source.indexOf(marker)
      if (markerIndex >= 0) return decodeURIComponent(source.slice(markerIndex + marker.length).split(/[?#]/)[0])
      if (/^https?:\/\//i.test(source)) {
        try {
          const pathname = new URL(source).pathname
          const folderIndex = pathname.indexOf('/technician-certificate/')
          return folderIndex >= 0 ? decodeURIComponent(pathname.slice(folderIndex + 1)) : ''
        } catch (e) {
          return ''
        }
      }
      return /^technician-certificate\//.test(source) ? source.split(/[?#]/)[0] : ''
    },
    publicObjectUrl(objectKey) {
      const encodedKey = objectKey.split('/').filter(Boolean).map(encodeURIComponent).join('/')
      return `${process.env.VUE_APP_BASE_API}/app/storage/public/${encodedKey}`
    },
    fileName(objectKey) {
      const segments = objectKey.split('/')
      return segments[segments.length - 1]
    },
    openMaterial(material) {
      window.open(material.url, '_blank', 'noopener')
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
          this.refreshDrawer()
        }).finally(() => { this.auditLoading = false })
      })
    },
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
.detail { padding: 0 24px 28px; color: #303133; }
pre { margin: 0; white-space: pre-wrap; word-break: break-all; font-family: inherit; }

/* 审核弹窗 */
.audit-form .el-radio { margin-right: 24px; }
.readonly-text { color: #303133; font-weight: 500; }
.readonly-line >>> .el-form-item__content { line-height: 1.6; }
.field-hint { margin-top: 6px; font-size: 12px; color: #909399; line-height: 1.5; }
.field-hint--danger { color: #f56c6c; }
.form-suffix { margin-left: 8px; color: #909399; }
.profile-skill-list { margin: -4px 0 8px; border-top: 1px solid #ebeef5; }
.profile-skill-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; min-height: 46px; border-bottom: 1px solid #ebeef5; }
.profile-skill-main { display: flex; align-items: center; min-width: 0; gap: 7px; }
.profile-skill-name { overflow: hidden; color: #303133; font-size: 13px; text-overflow: ellipsis; white-space: nowrap; }
.profile-skill-disabled { color: #909399; font-size: 12px; }

.profile-overview { display: flex; align-items: center; gap: 14px; padding: 18px 0; border-bottom: 1px solid #e4e7ed; }
.profile-avatar { flex: none; background: #409eff; color: #fff; font-size: 20px; font-weight: 600; }
.profile-main { min-width: 0; flex: 1; }
.profile-title { display: flex; align-items: baseline; gap: 12px; min-width: 0; }
.profile-title strong { color: #1f2937; font-size: 18px; }
.profile-title span { color: #909399; font-size: 13px; }
.profile-tags { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 9px; }
.profile-stats { display: flex; gap: 20px; flex: none; }
.profile-stats > div { display: flex; flex-direction: column; align-items: flex-end; }
.profile-stats strong { color: #303133; font-size: 18px; line-height: 1.3; }
.profile-stats span { margin-top: 3px; color: #909399; font-size: 12px; }
.detail-section { padding: 20px 0; border-bottom: 1px solid #ebeef5; }
.detail-section:last-child { border-bottom: 0; }
.skill-section--audit { margin: 0 -24px; padding: 20px 24px 28px; background: #f8fbff; border-top: 1px solid #d9ecff; border-bottom: 0; }
.skill-section--audit .section-heading { margin-bottom: 16px; }
.section-heading { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.section-heading span { color: #303133; font-size: 15px; font-weight: 600; }
.section-heading small { color: #909399; font-size: 12px; }
.detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); border-top: 1px solid #ebeef5; border-left: 1px solid #ebeef5; }
.detail-field { display: grid; grid-template-columns: 86px minmax(0, 1fr); min-height: 42px; border-right: 1px solid #ebeef5; border-bottom: 1px solid #ebeef5; }
.detail-field > span { display: flex; align-items: center; padding: 8px 10px; color: #606266; background: #fafafa; font-size: 13px; }
.detail-field > strong { display: flex; align-items: center; min-width: 0; padding: 8px 12px; color: #303133; font-size: 13px; font-weight: 400; word-break: break-word; }
.detail-field--wide { grid-column: 1 / -1; }
.detail-long-text { align-items: flex-start !important; line-height: 1.55; }
.skill-list { display: flex; flex-direction: column; gap: 10px; }
.skill-card { padding: 14px; border: 1px solid #dfe4ec; border-radius: 6px; background: #fff; }
.skill-card--pending { border-color: #b3d8ff; box-shadow: 0 2px 8px rgba(64, 158, 255, 0.08); }
.skill-card-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.skill-card-title { display: flex; align-items: center; gap: 8px; min-width: 0; }
.skill-card-title strong { overflow: hidden; color: #303133; font-size: 14px; text-overflow: ellipsis; white-space: nowrap; }
.skill-audit-remark { margin: 10px 0 0; color: #606266; font-size: 13px; line-height: 1.5; }
.material-list { display: flex; flex-direction: column; gap: 6px; margin-top: 12px; }
.material-row { min-height: 44px; display: flex; align-items: center; gap: 9px; padding: 6px 8px; border: 1px solid #ebeef5; background: #fafcff; font-size: 13px; }
.material-image { width: 34px; height: 34px; flex: none; border-radius: 3px; overflow: hidden; }
.material-icon { color: #409eff; font-size: 20px; flex: none; }
.material-name { flex: 1; min-width: 0; overflow: hidden; color: #303133; text-overflow: ellipsis; white-space: nowrap; }
.empty-material { display: block; margin-top: 10px; color: #909399; font-size: 13px; }
.legacy-material-section { border-bottom: 0; }
@media screen and (max-width: 760px) {
  .detail { padding: 0 16px 22px; }
  .skill-section--audit { margin: 0 -16px; padding-right: 16px; padding-left: 16px; }
  .profile-overview { align-items: flex-start; }
  .profile-stats { display: none; }
  .detail-grid { grid-template-columns: 1fr; }
  .detail-field--wide { grid-column: auto; }
  .detail-field { grid-template-columns: 82px minmax(0, 1fr); }
}
</style>
