<template>
  <div class="app-container">
    <el-row :gutter="12" class="workbench-row">
      <el-col v-for="item in workbenchCards" :key="item.key" :xs="12" :sm="8" :md="4">
        <button type="button" class="workbench-card" :class="item.level" @click="applyWorkbenchFilter(item)">
          <span>{{ item.label }}</span><strong>{{ item.value }}</strong>
        </button>
      </el-col>
    </el-row>
    <div class="page-head">
      <div>
        <div class="page-title">金融业务管理</div>
        <div class="page-subtitle">管理贷款档案、资料核验、审批放款和月供台账</div>
      </div>
      <el-button v-if="queryParams.paymentType !== 'full'" v-hasPermi="['dist:finance:add']" type="primary" size="small" icon="el-icon-plus" @click="handleAdd">建立金融档案</el-button>
    </div>

    <el-form ref="queryForm" :model="queryParams" :inline="true" size="small" class="filter-form">
      <el-form-item label="订单号"><el-input v-model.trim="queryParams.orderNo" clearable placeholder="订单号" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="贷款机构"><el-input v-model.trim="queryParams.institutionName" clearable placeholder="贷款机构" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="办理状态">
        <el-select v-model="queryParams.status" clearable placeholder="全部" style="width: 150px">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="付款方式">
        <el-radio-group v-model="queryParams.paymentType" size="small" @change="handleQuery">
          <el-radio-button label="loan">贷款</el-radio-button>
          <el-radio-button label="full">全款</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="caseList" border>
      <el-table-column label="订单号" prop="orderNo" width="170" show-overflow-tooltip />
      <el-table-column label="客户" prop="customerName" width="110" show-overflow-tooltip />
      <el-table-column label="付款方式" width="90" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.paymentType === 'loan' ? 'warning' : 'success'">{{ scope.row.paymentType === 'loan' ? '贷款' : '全款' }}</el-tag></template></el-table-column>
      <el-table-column label="车型版本" prop="variantName" min-width="150" show-overflow-tooltip />
      <el-table-column label="保险公司 / 保险产品" min-width="190" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.insurerName || '-' }} / {{ scope.row.insuranceProductName || '-' }}</template></el-table-column>
      <el-table-column label="审批金额" width="130" align="right"><template slot-scope="scope">{{ money(scope.row.approvedAmountCents) }}</template></el-table-column>
      <el-table-column label="月供 / 期数" width="150" align="right"><template slot-scope="scope">{{ money(scope.row.monthlyPaymentCents) }} / {{ scope.row.totalPeriods }}期</template></el-table-column>
      <el-table-column label="状态" width="140" align="center"><template slot-scope="scope"><el-tag size="small" :type="statusMeta(scope.row.status).type">{{ statusMeta(scope.row.status).label }}</el-tag></template></el-table-column>
      <el-table-column label="预计放款日" prop="expectedFundingDate" width="120" />
      <el-table-column label="操作" width="90" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" @click="openDetail(scope.row)">办理</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-dialog title="建立金融档案" :visible.sync="addOpen" width="760px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="112px">
        <el-form-item label="贷款订单" prop="orderId">
          <el-select v-model="form.orderId" filterable placeholder="选择尚未建档的贷款订单" style="width: 100%" @change="fillOrderDefaults">
            <el-option v-for="item in loanOrderOptions" :key="item.orderId" :label="orderOptionLabel(item)" :value="item.orderId" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="贷款机构" prop="institutionName"><el-input v-model.trim="form.institutionName" /></el-form-item></el-col><el-col :span="12"><el-form-item label="金融产品" prop="productName"><el-input v-model.trim="form.productName" /></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="审批金额(元)" prop="approvedAmountYuan"><el-input-number v-model="form.approvedAmountYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="12"><el-form-item label="年利率(%)" prop="annualRate"><el-input-number v-model="form.annualRate" :min="0" :max="100" :precision="4" controls-position="right" style="width:100%" /></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="8"><el-form-item label="还款期数" prop="totalPeriods"><el-input-number v-model="form.totalPeriods" :min="12" :max="120" :step="12" :precision="0" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="月供(元)" prop="monthlyPaymentYuan"><el-input-number v-model="form.monthlyPaymentYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="首期还款日" prop="firstRepaymentDate"><el-date-picker v-model="form.firstRepaymentDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item></el-col></el-row>
        <el-form-item label="资料类型"><el-input v-model.trim="form.materialType" maxlength="32" placeholder="如：身份证明、收入证明、征信授权书" /></el-form-item>
        <el-form-item label="按揭资料"><el-upload :show-file-list="false" :http-request="uploadMaterial" action="#"><el-button size="small" icon="el-icon-upload2">上传私有资料</el-button></el-upload><div v-if="form.uploadedMaterials.length" class="upload-list"><div v-for="item in form.uploadedMaterials" :key="item.objectKey"><i class="el-icon-document" /> {{ item.fileName }} <el-button type="text" size="mini" @click="removeUploadedMaterial(item)">移除</el-button></div></div></el-form-item>
        <el-form-item label="备注"><el-input v-model.trim="form.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitForm">保存档案</el-button><el-button @click="addOpen = false">取消</el-button></div>
    </el-dialog>

    <el-drawer :visible.sync="detailOpen" size="760px" :with-header="false" append-to-body>
      <div v-if="detail" class="drawer-content">
        <div class="drawer-head"><div><div class="drawer-title">{{ detail.orderNo }}</div><div class="drawer-subtitle">{{ detail.customerName || '-' }} · {{ detail.variantName || '-' }}</div></div><el-tag :type="statusMeta(detail.status).type">{{ statusMeta(detail.status).label }}</el-tag></div>
        <el-descriptions :column="2" border size="small"><el-descriptions-item label="贷款机构">{{ detail.institutionName }}</el-descriptions-item><el-descriptions-item label="金融产品">{{ detail.productName }}</el-descriptions-item><el-descriptions-item label="审批金额">{{ money(detail.approvedAmountCents) }}</el-descriptions-item><el-descriptions-item label="月供">{{ money(detail.monthlyPaymentCents) }} / {{ detail.totalPeriods }}期</el-descriptions-item><el-descriptions-item label="首期还款日">{{ detail.firstRepaymentDate }}</el-descriptions-item><el-descriptions-item label="预计放款日">{{ detail.expectedFundingDate || '-' }}</el-descriptions-item></el-descriptions>

        <section v-if="detail.paymentType === 'loan'">
          <div class="section-title">办理流转</div>
          <el-form ref="transitionFormRef" :model="transitionForm" :rules="transitionRules" inline size="small" class="transition-form">
            <el-form-item label="下一状态" prop="targetStatus">
              <el-select v-model="transitionForm.targetStatus" placeholder="请选择" style="width:180px" @change="handleTransitionStatusChange">
                <el-option v-for="item in nextStatuses(detail.status)" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funding_in_progress'" label="预计放款日" prop="expectedFundingDate">
              <el-date-picker v-model="transitionForm.expectedFundingDate" type="date" value-format="yyyy-MM-dd" placeholder="请选择" style="width:160px" />
            </el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funded'" label="实际放款金额" prop="fundedAmountYuan">
              <el-input-number v-model="transitionForm.fundedAmountYuan" :min="0.01" :precision="2" controls-position="right" style="width:160px" />
              <div class="funded-amount-hint">审批金额：<strong>{{ money(detail.approvedAmountCents) }}</strong>，实际放款金额须与审批金额一致</div>
            </el-form-item>
            <el-form-item label="处理说明" prop="remark">
              <el-input v-model.trim="transitionForm.remark" placeholder="处理说明或驳回原因" maxlength="500" show-word-limit style="width:260px" />
            </el-form-item>
            <el-form-item>
<el-button v-hasPermi="['dist:finance:audit']" type="primary" @click="submitTransition">提交</el-button>
            </el-form-item>
          </el-form>
        </section>

        <section>
          <div class="section-title">资料核验</div>
          <el-table :data="detail.materials || []" size="small" border class="finance-material-table">
            <el-table-column type="index" label="序号" width="56" align="center" />
            <el-table-column label="资料类型" min-width="150">
              <template slot-scope="scope">{{ materialTypeLabel(scope.row.materialType) }}</template>
            </el-table-column>
            <el-table-column prop="fileName" label="文件名称" min-width="220" show-overflow-tooltip />
            <el-table-column label="状态" width="90" align="center">
              <template slot-scope="scope"><el-tag size="mini" :type="materialType(scope.row.reviewStatus)">{{ materialStatus(scope.row.reviewStatus) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作" width="310" align="center">
              <template slot-scope="scope">
                <div class="finance-material-actions">
                  <el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-view" @click="viewMaterial(scope.row)">查看</el-button>
                  <el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-download" @click="downloadMaterial(scope.row)">下载</el-button>
                  <el-button v-if="scope.row.reviewStatus === 'pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" icon="el-icon-check" @click="reviewMaterial(scope.row, 'approved')">通过</el-button>
                  <el-button v-if="scope.row.reviewStatus === 'pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" icon="el-icon-close" @click="reviewMaterial(scope.row, 'rejected')">驳回</el-button>
                  <el-upload v-if="scope.row.reviewStatus === 'rejected'" v-hasPermi="['dist:finance:edit']" :show-file-list="false" :http-request="option => supplementMaterial(scope.row, option)" action="#" class="finance-material-supplement">
                    <el-button type="text" size="mini" icon="el-icon-upload2">重新上传</el-button>
                  </el-upload>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </section>

        <section v-if="detail.paymentType === 'loan'"><div class="section-title">月供台账</div><el-table :data="detail.repaymentRecords || []" size="small" max-height="260" border><el-table-column prop="periodNo" label="期次" width="60" /><el-table-column prop="dueDate" label="应还日" width="105" /><el-table-column label="应还金额" width="110" align="right"><template slot-scope="scope">{{ money(scope.row.dueAmountCents) }}</template></el-table-column><el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.status === 'paid' ? 'success' : 'warning'">{{ scope.row.status === 'paid' ? '已还' : '待还' }}</el-tag></template></el-table-column><el-table-column label="操作" width="90"><template slot-scope="scope"><el-button v-if="scope.row.status !== 'paid'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" @click="registerRepayment(scope.row)">登记还款</el-button></template></el-table-column></el-table></section>

        <section><div class="section-title">审批与放款记录</div><el-timeline><el-timeline-item v-for="item in detail.approvalRecords || []" :key="item.id" :timestamp="item.createTime">{{ statusMeta(item.fromStatus).label }} → {{ statusMeta(item.toStatus).label }}<span v-if="item.actionRemark">：{{ item.actionRemark }}</span><span class="operator">{{ item.operatorName }}</span></el-timeline-item></el-timeline></section>
      </div>
    </el-drawer>
    <el-dialog :title="materialPreview.fileName || '资料预览'" :visible.sync="materialPreview.visible" width="900px" append-to-body @closed="resetMaterialPreview">
      <div class="material-preview">
        <el-image v-if="materialPreview.type === 'image'" :src="materialPreview.url" fit="contain" class="material-preview__image" />
        <iframe v-else-if="materialPreview.type === 'pdf'" :src="materialPreview.url" class="material-preview__pdf" frameborder="0" />
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { getFinanceCase, getFinanceCaseOverview, getFinanceMaterialDownloadPresign, getFinanceMaterialPresign, listFinanceCases, listFinanceLoanOrderOptions, registerFinanceRepayment, reviewFinanceMaterial, saveFinanceCase, supplementFinanceMaterial, transitionFinanceCase, uploadFinanceMaterial } from '@/api/dist/financeCase'
import { requiredSelect, requiredString, conditionalRequiredRule, lengthRule, amountRule, futureDateRule } from '@/utils/dist-form-rules'

const STATUSES = [
  ['draft', '待建档', 'info'], ['material_review', '资料核验', 'warning'], ['approval_in_progress', '审批中', 'warning'], ['approved', '审批通过', 'success'], ['rejected', '审批驳回', 'danger'], ['funding_in_progress', '放款处理中', 'warning'], ['funded', '已放款', 'success'], ['repaying', '还款中', 'primary'], ['settled', '已结清', 'success']
]

const MATERIAL_TYPE_LABELS = {
  credit_report: '个人征信报告',
  id_card_front: '身份证正面',
  id_card_back: '身份证反面',
  driver_license_front: '驾驶证正面',
  driver_license_back: '驾驶证反面',
  bank_card: '本人银行卡',
  bank_statement: '银行卡流水',
  property_certificate: '房产证/不动产权证',
  social_security_certificate: '社保缴纳凭证'
}

export default {
  name: 'DistFinanceCase',
  data() {
    return {
      loading: false,
      addOpen: false,
      detailOpen: false,
      detail: null,
      materialPreview: { visible: false, url: '', fileName: '', type: '' },
      overview: {},
      caseList: [],
      total: 0,
      loanOrderOptions: [],
      queryParams: { pageNum: 1, pageSize: 10, orderNo: this.$route.query.orderNo || undefined, institutionName: undefined, status: undefined, paymentType: 'loan' },
      form: this.emptyForm(),
      transitionForm: this.emptyTransition(),
      statusOptions: STATUSES.map(item => ({ value: item[0], label: item[1] })),
      // 主表单校验：建档必填字段
      // - orderId/institutionName/productName：必填 + 长度上限
      // - approvedAmountYuan/monthlyPaymentYuan：金额校验（≥0）
      // - annualRate：年利率，金额校验（允许 0，常见 0 利率金融方案）
      // - totalPeriods：整数 ≥1
      // - firstRepaymentDate：必选日期
      rules: {
        orderId: requiredSelect('贷款订单'),
        institutionName: [...requiredString('贷款机构', 64)],
        productName: [...requiredString('金融产品', 64)],
        approvedAmountYuan: amountRule('审批金额', { min: 0.01, allowZero: false }),
        annualRate: amountRule('年利率', { min: 0, allowZero: true }),
        totalPeriods: [
          { required: true, message: '请输入还款期数', trigger: 'change' },
          {
            validator: (rule, value, callback) => {
              if (value === undefined || value === null || value === '') return callback()
              const num = Number(value)
              if (!Number.isInteger(num) || num < 1) {
                return callback(new Error('还款期数必须为 ≥1 的整数'))
              }
              callback()
            },
            trigger: 'change'
          }
        ],
        monthlyPaymentYuan: amountRule('月供', { min: 0, allowZero: true }),
        firstRepaymentDate: [{ required: true, message: '请选择首期还款日', trigger: 'change' }]
      },
      // 办理流转表单校验：
      // - targetStatus：必选（决定后续字段是否必填）
      // - expectedFundingDate：仅当 targetStatus === 'funding_in_progress' 时必填，且必须晚于当前
      // - fundedAmountYuan：仅当 targetStatus === 'funded' 时必填，金额 > 0
      // - remark：条件必填（驳回时必填，参考 transitionFinanceCase 后端语义），最长 500
      transitionRules: {
        targetStatus: requiredSelect('下一状态'),
        expectedFundingDate: [
          ...conditionalRequiredRule('预计放款日', () => this.transitionForm.targetStatus === 'funding_in_progress'),
          {
            validator: (rule, value, callback) => {
              if (!value) return callback()
              if (new Date(value).getTime() <= Date.now()) {
                return callback(new Error('预计放款日必须晚于当前日期'))
              }
              callback()
            },
            trigger: 'change'
          }
        ],
        fundedAmountYuan: [
          ...conditionalRequiredRule('实际放款金额', () => this.transitionForm.targetStatus === 'funded'),
          ...amountRule('实际放款金额', { required: false, min: 0.01, allowZero: false })
        ],
        remark: [
          ...conditionalRequiredRule('处理说明', () => this.transitionForm.targetStatus === 'rejected'
            || (this.transitionForm.targetStatus === 'approved'
              && (!this.detail || !this.detail.bankProviderCode || this.detail.bankProviderCode === 'manual'))),
          ...lengthRule('处理说明', 500)
        ]
      }
    }
  },
  computed: {
    workbenchCards() {
      return [
        { key: 'all', label: '我的金融案件', value: this.overview.totalCaseCount || 0, level: 'normal' },
        { key: 'material_review', label: '待资料核验', value: this.overview.materialReviewCount || 0, level: 'warning' },
        { key: 'approval_in_progress', label: '待审批', value: this.overview.approvalPendingCount || 0, level: 'warning' },
        { key: 'funding_in_progress', label: '待放款', value: this.overview.fundingPendingCount || 0, level: 'warning' },
        { key: 'risk', label: '风险案件', value: this.overview.riskCaseCount || 0, level: 'danger' },
        { key: 'overdue', label: '逾期月供', value: this.overview.overdueRepaymentCaseCount || 0, level: 'danger' }
      ]
    }
  },
  created() { this.getList(); this.getOverview() },
  activated() { this.syncOrderNoFromRoute() },
  watch: {
    '$route.query.orderNo'() {
      if (this.$route.path === '/dist-finance-case') this.syncOrderNoFromRoute()
    }
  },
  methods: {
    emptyForm() { return { orderId: undefined, institutionName: '', productName: '', approvedAmountYuan: undefined, annualRate: 0, totalPeriods: 36, monthlyPaymentYuan: undefined, firstRepaymentDate: '', materialType: '', uploadedMaterials: [], remark: '' } },
    emptyTransition() { return { targetStatus: '', expectedFundingDate: '', fundedAmountYuan: undefined, remark: '' } },
    getList() { this.loading = true; listFinanceCases(this.queryParams).then(res => { const page = res.data || {}; this.caseList = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) },
    getOverview() { getFinanceCaseOverview().then(res => { this.overview = res.data || {} }) },
    syncOrderNoFromRoute() {
      const orderNo = this.$route.query.orderNo || undefined
      if (this.queryParams.orderNo === orderNo) return
      this.queryParams.orderNo = orderNo
      this.queryParams.pageNum = 1
      this.getList()
    },
    applyWorkbenchFilter(item) {
      if (item.key === 'all') this.queryParams.status = undefined
      else if (item.key === 'risk' || item.key === 'overdue') {
        this.$modal.msgInfo(item.key === 'risk' ? '风险案件包含资料驳回、审批驳回和逾期月供，请在案件详情中核查处理记录。' : '逾期月供已纳入风险案件，请在案件详情的月供台账中登记银行回单。')
        return
      } else this.queryParams.status = item.key
      this.handleQuery()
    },
    handleQuery() { this.queryParams.pageNum = 1; this.getList() },
    resetQuery() { this.resetForm('queryForm'); this.queryParams = { pageNum: 1, pageSize: 10, orderNo: undefined, institutionName: undefined, status: undefined, paymentType: 'loan' }; this.getList() },
    handleAdd() { this.form = this.emptyForm(); listFinanceLoanOrderOptions().then(res => { this.loanOrderOptions = res.data || []; this.addOpen = true; this.$nextTick(() => this.resetForm('formRef')) }) },
    fillOrderDefaults(orderId) { const order = this.loanOrderOptions.find(item => item.orderId === orderId); if (order) { this.form.approvedAmountYuan = Number((Number(order.loanAmountCents || 0) / 100).toFixed(2)); this.form.monthlyPaymentYuan = Number((Number(order.monthlyPaymentCents || 0) / 100).toFixed(2)) } },
    submitForm() { this.$refs.formRef.validate(valid => { if (!valid) return; if (!this.form.uploadedMaterials.length) { this.$modal.msgError('请至少上传一份按揭资料'); return } const data = { orderId: this.form.orderId, institutionName: this.form.institutionName, productName: this.form.productName, approvedAmountCents: Math.round(Number(this.form.approvedAmountYuan) * 100), annualRate: this.form.annualRate, totalPeriods: this.form.totalPeriods, monthlyPaymentCents: Math.round(Number(this.form.monthlyPaymentYuan) * 100), firstRepaymentDate: this.form.firstRepaymentDate, materials: this.form.uploadedMaterials, remark: this.form.remark }; saveFinanceCase(data).then(() => { this.$modal.msgSuccess('金融档案已建立，下一步请进行资料核验'); this.addOpen = false; this.getList() }) }) },
    openDetail(row) {
      getFinanceCase(row.id).then(res => {
        this.detail = res.data
        this.transitionForm = this.emptyTransition()
        this.detailOpen = true
        this.$nextTick(() => {
          if (this.$refs.transitionFormRef) this.$refs.transitionFormRef.clearValidate()
        })
      })
    },
    handleTransitionStatusChange(targetStatus) {
      if (targetStatus === 'approval_in_progress') {
        const issue = this.approvalMaterialIssue()
        if (issue) {
          this.$modal.msgWarning(issue)
          this.transitionForm.targetStatus = ''
          return
        }
      }
      if (targetStatus !== 'funded' || !this.detail) return
      const approvedAmountCents = Number(this.detail.approvedAmountCents || 0)
      this.transitionForm.fundedAmountYuan = approvedAmountCents > 0
        ? Number((approvedAmountCents / 100).toFixed(2))
        : undefined
    },
    refreshDetail() { if (this.detail) this.openDetail(this.detail) },
    submitTransition() {
      this.$refs.transitionFormRef.validate(valid => {
        if (!valid) return
        const data = {
          financeCaseId: this.detail.id,
          targetStatus: this.transitionForm.targetStatus,
          expectedFundingDate: this.transitionForm.expectedFundingDate || undefined,
          fundedAmountCents: this.transitionForm.fundedAmountYuan === undefined ? undefined : Math.round(Number(this.transitionForm.fundedAmountYuan) * 100),
          remark: this.transitionForm.remark
        }
        transitionFinanceCase(data).then(() => {
          this.$modal.msgSuccess('状态已更新')
          this.transitionForm = this.emptyTransition()
          this.$nextTick(() => {
            if (this.$refs.transitionFormRef) this.$refs.transitionFormRef.clearValidate()
          })
          this.refreshDetail()
          this.getList()
        })
      })
    },
    reviewMaterial(row, status) { const reject = status === 'rejected'; const done = remark => reviewFinanceMaterial({ materialId: row.id, reviewStatus: status, reviewRemark: remark || '' }).then(() => { this.$modal.msgSuccess('资料核验已保存'); this.refreshDetail() }); if (reject) { this.$prompt('请输入驳回原因', '驳回资料', { inputPattern: /\S+/, inputErrorMessage: '驳回原因不能为空' }).then(({ value }) => done(value)).catch(() => {}) } else done('资料核验通过') },
    supplementMaterial(row, option) {
      if (!this.detail || !this.detail.id || !this.detail.orderId) {
        const error = new Error('金融档案信息不完整')
        this.$modal.msgError(error.message)
        option.onError(error)
        return
      }
      uploadFinanceMaterial(this.detail.orderId, option.file).then(response => {
        const uploaded = response.data || {}
        if (!uploaded.objectKey) throw new Error('未获取到上传文件标识')
        return supplementFinanceMaterial({
          financeCaseId: this.detail.id,
          materialType: row.materialType,
          fileName: uploaded.originalFilename || option.file.name,
          objectKey: uploaded.objectKey
        })
      }).then(() => {
        option.onSuccess()
        this.$modal.msgSuccess('补件已提交，等待重新核验')
        this.refreshDetail()
      }).catch(error => option.onError(error))
    },
    registerRepayment(row) { this.$prompt('请按银行回单填写本期还款后的剩余本金（元）', `登记第 ${row.periodNo} 期还款`, { inputPattern: /^\d+(\.\d{1,2})?$/, inputErrorMessage: '请输入非负金额，最多两位小数' }).then(({ value }) => registerFinanceRepayment({ repaymentRecordId: row.id, discountCents: 0, remainingPrincipalCents: Math.round(Number(value) * 100), remark: '金融部登记还款' })).then(() => { this.$modal.msgSuccess('还款已登记'); this.refreshDetail(); this.getList() }).catch(() => {}) },
    uploadMaterial(option) { if (!this.form.orderId) { this.$modal.msgError('请先选择购车订单'); option.onError(new Error('missing order')); return } if (!this.form.materialType) { this.$modal.msgError('请先填写资料类型'); option.onError(new Error('missing material type')); return } uploadFinanceMaterial(this.form.orderId, option.file).then(res => { const data = res.data || {}; this.form.uploadedMaterials.push({ materialType: this.form.materialType, fileName: data.originalFilename || option.file.name, objectKey: data.objectKey }); option.onSuccess(data) }).catch(error => option.onError(error)) },
    removeUploadedMaterial(item) { this.form.uploadedMaterials = this.form.uploadedMaterials.filter(value => value.objectKey !== item.objectKey) },
    viewMaterial(row) {
      const type = this.materialPreviewType(row)
      if (!type) {
        this.$modal.msgWarning('当前资料仅支持图片和 PDF 在线预览')
        return
      }
      getFinanceMaterialPresign(row.financeCaseId || this.detail.id, row.objectKey).then(res => {
        this.materialPreview = { visible: true, url: res.data || '', fileName: row.fileName || '', type }
      })
    },
    downloadMaterial(row) {
      getFinanceMaterialDownloadPresign(row.id).then(res => {
        const url = res.data || ''
        if (!url) {
          this.$modal.msgError('未获取到资料下载地址')
          return
        }
        const link = document.createElement('a')
        link.href = url
        link.download = row.fileName || '金融资料'
        link.style.display = 'none'
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
      })
    },
    materialPreviewType(row) {
      const source = String((row && (row.objectKey || row.fileName)) || '').toLowerCase().split('?')[0]
      if (/\.(jpg|jpeg|png|webp)$/.test(source)) return 'image'
      return /\.pdf$/.test(source) ? 'pdf' : ''
    },
    materialTypeLabel(type) { return MATERIAL_TYPE_LABELS[type] || type || '其他资料' },
    resetMaterialPreview() { this.materialPreview = { visible: false, url: '', fileName: '', type: '' } },
    orderOptionLabel(item) { return `${item.orderNo} · ${item.customerName || '-'} · ${item.variantName || '-'}` },
    money(cents) { return `${(Number(cents || 0) / 100).toFixed(2)} 元` },
    statusMeta(status) { const item = STATUSES.find(value => value[0] === status); return item ? { label: item[1], type: item[2] } : { label: status || '-', type: 'info' } },
    nextStatuses(status) { const map = { draft: ['material_review'], material_review: ['approval_in_progress', 'rejected'], approval_in_progress: ['approved', 'rejected'], approved: ['funding_in_progress'], funding_in_progress: ['funded'], funded: ['repaying'], repaying: ['settled'] }; return (map[status] || []).map(value => ({ value, label: this.statusMeta(value).label })) },
    approvalMaterialIssue() {
      if (!this.detail || !Array.isArray(this.detail.materials)) return '资料明细尚未加载完成，请刷新后重试'
      const required = ['credit_report', 'id_card_front', 'id_card_back', 'driver_license_front', 'driver_license_back', 'bank_card', 'bank_statement']
      const current = {}
      this.detail.materials.forEach(item => {
        if (!item.materialType) return
        if (!current[item.materialType] || Number(item.id || 0) > Number(current[item.materialType].id || 0)) current[item.materialType] = item
      })
      const missing = required.filter(type => !current[type])
      if (missing.length) return `缺少必交资料：${missing.map(type => this.materialTypeLabel(type)).join('、')}`
      const pending = required.filter(type => current[type].reviewStatus === 'pending')
      if (pending.length) return `以下资料尚待核验：${pending.map(type => this.materialTypeLabel(type)).join('、')}`
      const rejected = required.filter(type => current[type].reviewStatus === 'rejected')
      if (rejected.length) return `以下资料已驳回，请补件后重新核验：${rejected.map(type => this.materialTypeLabel(type)).join('、')}`
      return required.some(type => current[type].reviewStatus !== 'approved') ? '必交资料核验状态异常，请刷新后重试' : ''
    },
    materialStatus(status) { return { pending: '待核验', approved: '已通过', rejected: '已驳回' }[status] || status },
    materialType(status) { return { pending: 'warning', approved: 'success', rejected: 'danger' }[status] || 'info' }
  }
}
</script>

<style scoped>
.workbench-row { margin-bottom: 16px; }
.workbench-card { display: flex; width: 100%; min-height: 78px; padding: 14px; border: 1px solid #dcdfe6; border-radius: 4px; background: #fff; color: #606266; cursor: pointer; text-align: left; flex-direction: column; justify-content: space-between; }
.workbench-card:hover { border-color: #409eff; }
.workbench-card strong { color: #303133; font-size: 24px; line-height: 28px; }
.workbench-card.warning strong { color: #e6a23c; }
.workbench-card.danger strong { color: #f56c6c; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 20px; }
.page-title { color: #303133; font-size: 20px; font-weight: 600; }
.page-subtitle { margin-top: 8px; color: #909399; font-size: 13px; }
.filter-form { margin-bottom: 16px; padding: 16px 16px 4px; background: #f8fafc; }
.drawer-content { padding: 22px; }
.drawer-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 20px; }
.drawer-title { color: #303133; font-size: 18px; font-weight: 600; }
.drawer-subtitle { margin-top: 6px; color: #909399; font-size: 13px; }
section { margin-top: 24px; }
.section-title { margin-bottom: 12px; color: #303133; font-size: 15px; font-weight: 600; }
.action-row { display: flex; gap: 8px; align-items: center; }
.action-row .el-input { flex: 1; }
.operator { margin-left: 8px; color: #909399; }
.upload-list { margin-top: 8px; color: #606266; line-height: 24px; }
.finance-material-actions { display: flex; align-items: center; justify-content: center; gap: 8px; white-space: nowrap; }
.finance-material-supplement { display: inline-flex; }
.finance-material-actions ::v-deep .el-button { margin-left: 0; }
.funded-amount-hint { margin-top: 6px; color: #909399; font-size: 12px; line-height: 18px; white-space: nowrap; }
.funded-amount-hint strong { color: #303133; font-weight: 600; }
.material-preview { display: flex; min-height: 520px; align-items: center; justify-content: center; background: #f5f7fa; }
.material-preview__image { max-width: 100%; max-height: 70vh; }
.material-preview__pdf { width: 100%; height: 70vh; border: 0; }
@media (max-width: 768px) { .page-head { display: block; } .page-head .el-button { margin-top: 12px; } .action-row { display: block; } .action-row > * { width: 100%; margin: 0 0 8px; } }
</style>
